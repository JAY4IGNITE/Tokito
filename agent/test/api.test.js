const test = require("node:test");
const assert = require("node:assert");
const fs = require("fs");
const { seal, open } = require("../src/crypto");
const { start } = require("./helpers");

const syncBody = (s, msg) => ({ pairId: s.store.pairId, data: seal(s.store.key, { ts: Date.now(), nonce: Math.random().toString(36), ...msg }, s.store.pairId) });

test("roles: owner writes, family is read-only (403), admin reads the audit log, nobody anonymous", async () => {
  const s = await start();
  try {
    assert.strictEqual((await s.call("GET", "/api/blocklist")).status, 401);
    const owner = await s.login("alice"), family = await s.login("bob"), admin = await s.login("root1");
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: owner, body: { domain: "evil.com" } })).status, 201);
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: family, body: { domain: "x.com" } })).status, 403);
    assert.deepStrictEqual((await s.call("GET", "/api/blocklist", { token: family })).body.domains, ["evil.com"]);
    assert.strictEqual((await s.call("GET", "/api/audit", { token: owner })).status, 403);
    const audit = (await s.call("GET", "/api/audit", { token: admin })).body.audit;
    assert.ok(audit.some((a) => a.action === "blocklist.add" && a.outcome === "ok"));
    assert.ok(audit.some((a) => a.action === "blocklist.add" && a.outcome === "forbidden"));
    assert.ok(!JSON.stringify(audit).includes("evil.com"), "audit holds a hash, not the domain");
    assert.strictEqual((await s.call("POST", "/api/users", { token: owner, body: { username: "kid1", password: s.rand(), role: "family" } })).status, 403);
    assert.strictEqual((await s.call("POST", "/api/users", { token: admin, body: { username: "kid1", password: s.rand(), role: "family" } })).status, 201);
    assert.strictEqual((await s.call("DELETE", "/api/blocklist/evil.com", { token: owner })).status, 200);
  } finally { await s.close(); }
});

test("login is rate limited to 5 a minute (429 + Retry-After) and validates input", async () => {
  const s = await start();
  try {
    assert.strictEqual((await s.call("POST", "/api/login", { body: { username: "x", password: 5 } })).status, 400);
    const codes = [];
    for (let i = 0; i < 6; i++) codes.push((await s.call("POST", "/api/login", { body: { username: "alice", password: s.rand() } })).status);
    assert.deepStrictEqual(codes.slice(0, 4), [401, 401, 401, 401]);
    const last = await s.call("POST", "/api/login", { body: { username: "alice", password: s.rand() } });
    assert.strictEqual(last.status, 429);
    assert.ok(Number(last.headers.get("retry-after")) >= 1);
  } finally { await s.close(); }
});

test("bad input never crashes the server", async () => {
  const s = await start();
  try {
    const t = await s.login("alice");
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: t, body: { domain: "not a domain" } })).status, 400);
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: t, body: { domain: 7 } })).status, 400);
    const raw = await fetch(s.base + "/api/blocklist", { method: "POST", headers: { Authorization: "Bearer " + t }, body: "{not json" });
    assert.strictEqual(raw.status, 400);
    assert.strictEqual((await s.call("GET", "/nope")).status, 404);
    assert.strictEqual((await s.call("GET", "/health")).status, 200);
  } finally { await s.close(); }
});

test("sites the phone flagged show on the dashboard as site and level only", async () => {
  const s = await start();
  try {
    const ts = Date.now();
    const seen = [{ ts, domain: "https://Evil-Bank.com/login?otp=123456", level: "danger" }, { ts, domain: "x.com", level: "bogus" }, { ts: "no", domain: "y.com", level: "caution" }];
    assert.strictEqual((await s.call("POST", "/sync", { body: syncBody(s, { seen }) })).status, 200);
    await s.call("POST", "/sync", { body: syncBody(s, { seen }) });
    const r = await s.call("GET", "/api/seen", { token: await s.login("bob") });
    assert.deepStrictEqual(r.body.seen.map((x) => [x.domain, x.level]), [["evil-bank.com", "danger"]]);
    assert.ok(!JSON.stringify(r.body).includes("otp"), "no link path or query is kept");
    assert.strictEqual((await s.call("GET", "/api/seen")).status, 401);
  } finally { await s.close(); }
});

test("phone sync is encrypted, blocks the domain in the hosts file at once, and shows in history", async () => {
  const s = await start();
  try {
    const t0 = Date.now();
    const res = await s.call("POST", "/sync", { body: syncBody(s, { block: ["https://Phish-Bank.com/login"] }) });
    assert.strictEqual(res.status, 200);
    assert.ok(!JSON.stringify(res.body).includes("phish"), "response is ciphertext");
    assert.ok(res.headers.get("content-length"), "the phone reads a plain Content-Length body, not chunked");
    const reply = open(s.store.key, res.body.data, s.store.pairId);
    assert.deepStrictEqual(reply.blocklist, ["phish-bank.com"]);
    assert.strictEqual(reply.history[0].action, "block");
    assert.ok(fs.readFileSync(s.hosts, "utf8").includes("0.0.0.0 phish-bank.com"));
    assert.ok(Date.now() - t0 < 10_000, "blocked within 10 s of sync");
    const unblock = await s.call("POST", "/sync", { body: syncBody(s, { unblock: ["phish-bank.com"] }) });
    assert.deepStrictEqual(open(s.store.key, unblock.body.data, s.store.pairId).blocklist, []);
    assert.ok(!fs.readFileSync(s.hosts, "utf8").includes("phish-bank"));
    const page = await fetch(s.base + "/");
    const html = await page.text();
    assert.ok(!html.includes("phish-bank.com"), "the dashboard page itself holds no data");
    assert.ok(/script-src 'nonce-/.test(page.headers.get("content-security-policy")), "scripts only run with the page nonce");
    assert.strictEqual((await s.call("GET", "/api/history")).status, 401, "history needs a sign-in");
  } finally { await s.close(); }
});

test("sync refuses a wrong key, a replay, a stale timestamp and a wrong pair id", async () => {
  const s = await start();
  try {
    const ok = syncBody(s, { block: ["a.com"] });
    assert.strictEqual((await s.call("POST", "/sync", { body: ok })).status, 200);
    assert.strictEqual((await s.call("POST", "/sync", { body: ok })).status, 400, "replay");
    const stale = { pairId: s.store.pairId, data: seal(s.store.key, { ts: Date.now() - 900_000, nonce: "n1", block: ["b.com"] }, s.store.pairId) };
    assert.strictEqual((await s.call("POST", "/sync", { body: stale })).status, 400);
    const wrongKey = { pairId: s.store.pairId, data: seal(Buffer.alloc(32, 1), { ts: Date.now(), nonce: "n2" }, s.store.pairId) };
    assert.strictEqual((await s.call("POST", "/sync", { body: wrongKey })).status, 400);
    assert.strictEqual((await s.call("POST", "/sync", { body: { ...syncBody(s, {}), pairId: "zzzz" } })).status, 400);
    assert.deepStrictEqual(s.store.domains(), ["a.com"]);
  } finally { await s.close(); }
});

test("sync is rate limited (429) and the server stays up", async () => {
  const s = await start();
  try {
    let last = 0;
    for (let i = 0; i < 125; i++) last = (await s.call("POST", "/sync", { body: syncBody(s, {}) })).status;
    assert.strictEqual(last, 429);
    assert.strictEqual((await s.call("GET", "/health")).status, 200);
  } finally { await s.close(); }
});
