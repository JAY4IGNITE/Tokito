const test = require("node:test");
const assert = require("node:assert");
const { start } = require("./helpers");
const { Phone } = require("./phone");

test("dashboard serves strict nonce CSP HTML and no-store headers without secrets", async () => {
  const s = await start();
  try {
    const res = await fetch(s.base + "/");
    assert.strictEqual(res.status, 200);
    const csp = res.headers.get("content-security-policy") || "";
    assert.match(csp, /script-src 'nonce-[A-Za-z0-9+/=]+'/);
    assert.match(csp, /style-src 'nonce-[A-Za-z0-9+/=]+'/);
    assert.strictEqual(res.headers.get("cache-control"), "no-store");
    assert.strictEqual(res.headers.get("x-content-type-options"), "nosniff");
    assert.strictEqual(res.headers.get("x-frame-options"), "DENY");
    assert.strictEqual(res.headers.get("referrer-policy"), "no-referrer");
    const html = await res.text();
    assert.ok(!html.includes("{{NONCE}}"), "nonce placeholder replaced");
    assert.ok(!html.includes("{{BOOT_JSON}}"), "boot placeholder replaced");
    assert.ok(!/\sstyle="/.test(html), "no inline style attribute under strict CSP");
    assert.ok(!/\$2[aby]\$|eyJ[A-Za-z0-9_-]{10,}/.test(html), "no bcrypt hash or JWT in dashboard HTML");
    const bootMatch = html.match(/const BOOT = (\{.*\});/);
    assert.ok(bootMatch, "boot JSON embedded");
    const boot = JSON.parse(bootMatch[1]);
    assert.deepStrictEqual(Object.keys(boot).sort(), ["domains", "fingerprint", "peers"]);
  } finally {
    await s.close();
  }
});

test("pairing QR endpoint enforces RBAC, one-time consumption, expiry, and owner isolation", async () => {
  const s = await start({ fakeClock: true });
  try {
    const owner = await s.login("alice");
    const family = await s.login("bob");
    const otherOwner = await s.login("carol");
    const admin = await s.login("root1");

    assert.strictEqual((await s.call("GET", "/api/pair/qr")).status, 401);
    assert.strictEqual((await s.call("GET", "/api/pair/qr", { token: admin })).status, 403);
    assert.strictEqual((await s.call("GET", "/api/pair/qr", { token: family })).status, 403);
    assert.strictEqual((await s.call("GET", "/api/pair/qr", { token: owner })).status, 404);

    const startRes = await s.call("POST", "/api/pair/start", { token: owner, body: {} });
    assert.strictEqual(startRes.status, 201);

    const qrRes = await s.call("GET", "/api/pair/qr", { token: owner });
    assert.strictEqual(qrRes.status, 200);
    assert.strictEqual(qrRes.headers.get("cache-control"), "no-store");
    assert.ok(qrRes.body.size >= 21, "QR matrix has realistic size");
    assert.strictEqual(qrRes.body.rows.length, qrRes.body.size);
    assert.ok(qrRes.body.rows.every((r) => r.length === qrRes.body.size && /^[01]+$/.test(r)));
    assert.strictEqual((await s.call("GET", "/api/pair/qr", { token: otherOwner })).status, 404, "other owner cannot view QR");

    // Once paired with that exact QR payload, secret & QR are wiped from memory immediately
    const q = startRes.body;
    const { proof } = require("../src/sodium");
    const phone = new Phone("Pixel");
    const paired = await s.call("POST", "/pair", {
      body: {
        device_id: phone.me.device_id,
        name: phone.name,
        ed25519_pubkey: phone.me.ed_pk,
        x25519_pubkey: phone.me.x_pk,
        proof: proof(q.secret, "pair", phone.me.device_id, phone.me.ed_pk, phone.me.x_pk, q.device_id)
      }
    });
    assert.strictEqual(paired.status, 201);
    assert.strictEqual((await s.call("GET", "/api/pair/qr", { token: owner })).status, 404, "QR gone after pairing");

    // Expired pairing session returns 404
    assert.strictEqual((await s.call("POST", "/api/pair/start", { token: owner, body: {} })).status, 201);
    s.clock.t += 121_000;
    assert.strictEqual((await s.call("GET", "/api/pair/qr", { token: owner })).status, 404, "QR gone after TTL expiry");
  } finally {
    await s.close();
  }
});
