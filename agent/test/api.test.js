const test = require("node:test");
const assert = require("node:assert");
const { start } = require("./helpers");

test("roles: owner writes, family is read-only (403), admin reads the audit log, nobody anonymous", async () => {
  const s = await start();
  try {
    assert.strictEqual((await s.call("GET", "/api/blocklist")).status, 401);
    const owner = await s.login("alice"), family = await s.login("bob"), admin = await s.login("root1");
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: owner, body: { domain: "evil.com" } })).status, 201);
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: admin, body: { domain: "y.com" } })).status, 403, "admin may not block");
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: family, body: { domain: "x.com" } })).status, 403);
    assert.deepStrictEqual((await s.call("GET", "/api/blocklist", { token: family })).body.domains, ["evil.com"]);
    assert.strictEqual((await s.call("GET", "/api/audit", { token: family })).status, 403);
    const audit = (await s.call("GET", "/api/audit", { token: admin })).body.entries;
    assert.ok(audit.some((a) => a.action === "blocklist.add" && a.outcome === "success"));
    assert.ok(audit.some((a) => a.action === "blocklist:write" && a.outcome === "denied"));
    assert.ok(!JSON.stringify(audit).includes("evil.com"), "audit holds a hash, not the domain");
    assert.strictEqual((await s.call("POST", "/api/users", { token: owner, body: { username: "kid1", password: s.rand(), role: "family_member" } })).status, 403);
    assert.strictEqual((await s.call("POST", "/api/users", { token: admin, body: { username: "kid1", password: s.rand(), role: "family_member" } })).status, 201);
    assert.strictEqual((await s.call("DELETE", "/api/blocklist/evil.com", { token: owner })).status, 200);
  } finally { await s.close(); }
});

test("login is rate limited to 5 a minute (429 + Retry-After) and validates input", async () => {
  const s = await start();
  try {
    assert.strictEqual((await s.call("POST", "/api/login", { body: { username: "x", password: 5 } })).status, 422);
    const codes = [];
    for (let i = 0; i < 6; i++) codes.push((await s.call("POST", "/api/login", { body: { username: "alice", password: s.rand() } })).status);
    assert.deepStrictEqual(codes.slice(0, 5), [401, 401, 401, 401, 401]);
    assert.strictEqual(codes[5], 429);
    const last = await s.call("POST", "/api/login", { body: { username: "alice", password: s.rand() } });
    assert.strictEqual(last.status, 429);
    assert.ok(Number(last.headers.get("retry-after")) >= 1);
  } finally { await s.close(); }
});

test("bad input never crashes the server", async () => {
  const s = await start();
  try {
    const t = await s.login("alice");
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: t, body: { domain: "not a domain" } })).status, 422);
    assert.strictEqual((await s.call("POST", "/api/blocklist", { token: t, body: { domain: 7 } })).status, 422);
    const raw = await fetch(s.base + "/api/blocklist", { method: "POST", headers: { Authorization: "Bearer " + t }, body: "{not json" });
    assert.strictEqual(raw.status, 400);
    assert.strictEqual((await s.call("GET", "/nope")).status, 404);
    assert.strictEqual((await s.call("GET", "/health")).status, 200);
  } finally { await s.close(); }
});
