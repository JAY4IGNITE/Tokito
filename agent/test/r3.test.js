const test = require("node:test");
const assert = require("node:assert");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const { start } = require("./helpers");
const { Phone } = require("./phone");
const { sealEnvelope } = require("../src/sodium");

async function paired(opts) {
  const s = await start(opts);
  const owner = await s.login("alice");
  const phone = new Phone("Pixel");
  const p = await phone.pair(s.base, owner);
  assert.strictEqual(p.status, 201, "pairing");
  return { s, owner, phone, p };
}
const hosts = (s) => fs.readFileSync(s.hosts, "utf8");
const lastHistory = (s) => s.store.history(1)[0];

// R3-1 -------------------------------------------------------------------------------------------------
test("R3-1 pairing: only a device owner starts it, the secret is one-time and expires, a wrong proof gets nothing", async () => {
  const s = await start();
  try {
    const [owner, family, admin] = await Promise.all(["alice", "bob", "root1"].map(s.login));
    for (const t of [family, admin, undefined]) assert.ok([401, 403].includes((await new Phone().pair(s.base, t)).status));
    const phone = new Phone("Pixel");
    const ok = await phone.pair(s.base, owner);
    assert.strictEqual(ok.status, 201);
    assert.match(ok.body.fingerprint, /^[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$/);
    assert.strictEqual(ok.body.fingerprint, ok.expectFingerprint, "laptop fingerprint matches what the QR flow shows");
    assert.strictEqual(ok.body.peer_fingerprint, ok.myFingerprint, "phone fingerprint matches on both screens");
    // the same secret again: spent
    const again = new Phone("Other"); again.me = require("../src/sodium").newIdentity();
    const res = await fetch(s.base + "/pair", { method: "POST", body: JSON.stringify({ device_id: again.me.device_id, name: "x", ed25519_pubkey: again.me.ed_pk, x25519_pubkey: again.me.x_pk, proof: require("../src/sodium").proof(ok.secret, "pair", again.me.device_id, again.me.ed_pk, again.me.x_pk, phone.laptop.id) }) });
    assert.strictEqual(res.status, 403, "one-time secret");
    // a wrong proof does not burn a live secret, and an expired one is dead
    const p2 = new Phone("Third"); const start2 = await fetch(s.base + "/api/pair/start", { method: "POST", headers: { Authorization: "Bearer " + owner }, body: "{}" });
    const q = await start2.json();
    const bad = (proofHex) => fetch(s.base + "/pair", { method: "POST", body: JSON.stringify({ device_id: p2.me.device_id, name: "t", ed25519_pubkey: p2.me.ed_pk, x25519_pubkey: p2.me.x_pk, proof: proofHex }) });
    assert.strictEqual((await bad("0".repeat(64))).status, 403);
    const good = require("../src/sodium").proof(q.secret, "pair", p2.me.device_id, p2.me.ed_pk, p2.me.x_pk, q.device_id);
    s.store.pairing.exp = Date.now() - 1;
    assert.strictEqual((await bad(good)).status, 403, "expired after 120 s");
    const audit = (await s.call("GET", "/api/audit?action=device.pair", { token: await s.login("root1") })).body.entries;
    assert.ok(audit.some((e) => e.outcome === "success") && audit.some((e) => e.outcome === "denied"));
  } finally { await s.close(); }
});

// R3-2 -------------------------------------------------------------------------------------------------
test("R3-2 on the wire there is only ciphertext, and tampered, replayed, stale and unknown-peer messages are refused and logged", async () => {
  const { s, phone } = await paired();
  try {
    // capture exactly what crosses the network
    const env = phone.envelope([phone.item("domain", "secret-scam-site.com")]);
    const wireOut = JSON.stringify(env);
    const raw = await fetch(s.base + "/sync", { method: "POST", body: wireOut });
    const wireIn = await raw.text();
    assert.strictEqual(raw.status, 200);
    for (const wire of [wireOut, wireIn]) assert.ok(!/secret-scam|scam-site|domain/.test(wire), "no plaintext on the wire");
    assert.deepStrictEqual(Object.keys(env).sort(), ["ciphertext", "nonce", "sender_id", "seq", "sig", "ts", "v"]);

    const refused = async (e, why) => {
      const r = await phone.post(e);
      assert.strictEqual(r.status, 400, why);
      assert.deepStrictEqual(r.body, { error: "bad request", request_id: r.body.request_id }, "no hint about why");
      assert.strictEqual(lastHistory(s).status, "rejected");
      assert.ok(lastHistory(s).reason.length > 0);
      return lastHistory(s).reason;
    };
    const flip = (b64) => { const b = Buffer.from(b64, "base64"); b[0] ^= 1; return b.toString("base64"); };
    const good = () => phone.envelope([phone.item("domain", "other-site.com")]);
    let e = good(); e.ciphertext = flip(e.ciphertext);
    assert.strictEqual(await refused(e, "tampered ciphertext"), "bad signature");
    e = good(); e.ts += 1;
    assert.strictEqual(await refused(e, "tampered header"), "bad signature");
    e = good(); e.seq += 5;
    assert.strictEqual(await refused(e, "tampered seq"), "bad signature");
    // a validly signed envelope whose ciphertext was swapped for another key's: signature ok, decryption fails
    e = sealEnvelope({ me: phone.me, tx: new Uint8Array(32).fill(7), seq: ++phone.seq, obj: { cursor: 0, items: [] } });
    assert.strictEqual(await refused(e, "wrong session key"), "tampered message");
    e = sealEnvelope({ me: phone.me, tx: phone.keys.tx, seq: ++phone.seq, obj: { cursor: 0, items: [] }, ts: Date.now() - 120_000 });
    assert.strictEqual(await refused(e, "stale"), "stale timestamp");
    // replay the very first (accepted) envelope
    assert.strictEqual((await fetch(s.base + "/sync", { method: "POST", body: wireOut })).status, 400);
    assert.strictEqual(lastHistory(s).reason, "replayed message");
    // a phone that was never paired
    const stranger = new Phone("Stranger"); stranger.keys = phone.keys; stranger.laptop = phone.laptop; stranger.base = s.base;
    assert.strictEqual(await refused(stranger.envelope([]), "unknown peer"), "unknown peer");
    // all of it is in the audit log, none of it applied
    const audit = (await s.call("GET", "/api/audit?action=sync.reject", { token: await s.login("root1") })).body.entries;
    assert.ok(audit.length >= 7);
    assert.deepStrictEqual(s.store.domains(), ["secret-scam-site.com"]);
    // and the key material never reaches the audit log or a response
    assert.ok(!fs.readFileSync(path.join(s.config.dataDir, "audit.log"), "utf8").includes(s.store.me.x_sk));
  } finally { await s.close(); }
});

// R3-3 -------------------------------------------------------------------------------------------------
test("R3-3 a block from the phone lands in the hosts file well inside 10 s, with a backup and the latency recorded", async () => {
  const { s, phone } = await paired();
  try {
    fs.writeFileSync(s.hosts, "127.0.0.1 localhost\n# my own note\n");
    const t0 = Date.now();
    const r = await phone.send([phone.item("domain", "https://Example-Scam.test.com/login")]);
    const took = Date.now() - t0;
    assert.strictEqual(r.status, 200);
    assert.ok(took < 10_000);
    const text = hosts(s);
    assert.ok(text.includes("# TOKITO BEGIN") && text.includes("0.0.0.0 example-scam.test.com") && text.includes("0.0.0.0 www.example-scam.test.com") && text.includes("# TOKITO END"));
    assert.ok(text.includes("# my own note"), "everything outside the block is untouched");
    assert.ok(fs.existsSync(path.join(s.config.dataDir, "hosts.bak")));
    const h = lastHistory(s);
    assert.deepStrictEqual([h.direction, h.status, h.kind, h.action, h.value, h.peer_name], ["in", "applied", "domain", "add", "example-scam.test.com", "Pixel"]);
    assert.ok(h.enforced_at >= h.received_at && h.latency_ms === h.enforced_at - h.received_at && h.latency_ms < 10_000);
    // remove clears it again
    await phone.send([phone.item("domain", "example-scam.test.com", "remove")]);
    assert.ok(!hosts(s).includes("example-scam") && hosts(s).includes("# my own note"));
  } finally { await s.close(); }
});

test("R3-3 when the hosts file cannot be written the sync says failed, clearly, and the agent stays up", async () => {
  const { s, phone } = await paired();
  try {
    s.config.hostsFile = path.join(s.config.dataDir, "no-such-dir", "hosts");
    const r = await phone.send([phone.item("domain", "nope.example.com")]);
    assert.strictEqual(r.status, 200);
    assert.strictEqual(r.reply.results[0].status, "failed");
    assert.match(lastHistory(s).reason, /cannot write/);
    assert.strictEqual((await s.call("GET", "/health")).status, 200);
  } finally { await s.close(); }
});

// R3-4 + protocol --------------------------------------------------------------------------------------
test("R3-4 sync merge: last-writer-wins by (lamport, device), idempotent, deltas by cursor, two-way, with history rows", async () => {
  const { s, phone, owner } = await paired();
  try {
    const add = phone.item("domain", "flip.example.com", "add", { lamport: 10 });
    assert.strictEqual((await phone.send([add])).reply.results[0].status, "applied");
    assert.strictEqual((await phone.send([add])).reply.results[0].reason, "duplicate", "same item twice is a no-op");
    const old = phone.item("domain", "flip.example.com", "remove", { lamport: 5 });
    const r = (await phone.send([old])).reply.results[0];
    assert.deepStrictEqual([r.status, r.reason], ["rejected", "older than the current entry"]);
    assert.deepStrictEqual(s.store.domains(), ["flip.example.com"]);
    assert.strictEqual((await phone.send([phone.item("domain", "flip.example.com", "remove", { lamport: 11 })])).reply.results[0].status, "applied");
    assert.deepStrictEqual(s.store.domains(), []);
    // tie on lamport: the larger origin_device wins, whichever arrives first
    const hi = phone.item("domain", "tie.example.com", "add", { lamport: 50, origin_device: "f".repeat(16) });
    const lo = phone.item("domain", "tie.example.com", "remove", { lamport: 50, origin_device: "0".repeat(16) });
    await phone.send([hi]); assert.strictEqual((await phone.send([lo])).reply.results[0].status, "rejected");
    assert.deepStrictEqual(s.store.domains(), ["tie.example.com"]);

    // laptop -> phone: a block made on the laptop arrives as a delta, once
    await s.call("POST", "/api/blocklist", { token: owner, body: { domain: "from-laptop.com" } });
    const a = await phone.send([], 0);
    assert.ok(a.reply.items.some((i) => i.value === "from-laptop.com" && i.origin_device === s.store.me.device_id));
    assert.ok(!a.reply.items.some((i) => i.origin_device === phone.me.device_id), "the phone's own items are not echoed back");
    assert.strictEqual((await phone.send([], phone.cursor)).reply.items.length, 0, "nothing new after the cursor");
    assert.ok(s.store.history(50).some((h) => h.direction === "out" && h.value === "from-laptop.com"));
    // lamport moved past everything it has seen
    assert.ok(s.store.state.lamport >= 50);
  } finally { await s.close(); }
});

test("sync validates every item: IPs, wildcards, junk and bad signature hashes are rejected, and the rest still applies", async () => {
  const { s, phone } = await paired();
  try {
    const r = (await phone.send([
      phone.item("domain", "1.2.3.4"), phone.item("domain", "*.evil.com"), phone.item("domain", "not a domain"), phone.item("signature", "xyz"),
      { id: "nope" }, phone.item("domain", "bücher-scam.de"), phone.item("signature", "A".repeat(64))
    ])).reply.results;
    assert.deepStrictEqual(r.map((x) => x.status), ["rejected", "rejected", "rejected", "rejected", "rejected", "applied", "applied"]);
    assert.deepStrictEqual(s.store.domains(), ["xn--bcher-scam-9db.de"], "punycode");
    assert.ok(s.store.isSignature("a".repeat(64)));
    assert.strictEqual((await phone.send(new Array(201).fill({}))).status, 400, "oversized batch");
  } finally { await s.close(); }
});

test("a synced signature is matched by the laptop's own scan, and unpairing cuts the phone off", async () => {
  const { s, phone, owner } = await paired();
  try {
    const hash = crypto.createHash("sha256").update("pretend malware bytes").digest("hex");
    await phone.send([phone.item("signature", hash)]);
    const hit = await s.call("POST", "/api/scan", { token: owner, body: { text: `file sha256 ${hash} attached` } });
    assert.strictEqual(hit.body.verdict, "malicious");
    const [family, other] = [await s.login("bob"), await s.login("carol")];
    const id = phone.me.device_id;
    assert.strictEqual((await s.call("DELETE", `/api/peers/${id}`, { token: family })).status, 403);
    assert.strictEqual((await s.call("DELETE", `/api/peers/${id}`, { token: other })).status, 404, "another owner's device");
    assert.strictEqual((await s.call("GET", "/api/peers", { token: owner })).body.peers.length, 1);
    assert.strictEqual((await s.call("DELETE", `/api/peers/${id}`, { token: owner })).status, 200);
    assert.strictEqual((await phone.send([phone.item("domain", "late.example.com")])).status, 400);
    assert.deepStrictEqual(s.store.domains(), []);
    // re-pair works
    assert.strictEqual((await phone.pair(s.base, owner)).status, 201);
    assert.strictEqual((await phone.send([phone.item("domain", "late.example.com")])).status, 200);
  } finally { await s.close(); }
});
