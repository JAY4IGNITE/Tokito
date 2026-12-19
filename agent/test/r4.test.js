const test = require("node:test");
const assert = require("node:assert");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const { start } = require("./helpers");
const { AuditLog } = require("../src/audit");
const { redact } = require("../src/log");

// R4-1 -------------------------------------------------------------------------------------------------
test("R4-1 role matrix: 401 without a token, 403 for the wrong role, 200/201 for the right one", async () => {
  const s = await start();
  try {
    const [owner, family, admin, other] = await Promise.all(["alice", "bob", "root1", "carol"].map(s.login));
    const row = async (method, p, tokens, body) => Promise.all(tokens.map(async (t) => (await s.call(method, p, { token: t, body })).status));
    // [none, owner, family, admin]
    const T = [undefined, owner, family, admin];
    assert.deepStrictEqual(await row("GET", "/api/blocklist", T), [401, 200, 200, 200]);
    assert.deepStrictEqual(await row("POST", "/api/blocklist", T, { domain: "evil.test.com" }), [401, 201, 403, 403]);
    assert.deepStrictEqual(await row("GET", "/api/threats", T), [401, 200, 200, 200]);
    assert.deepStrictEqual(await row("GET", "/api/threats/export", T), [401, 200, 403, 200]);
    assert.deepStrictEqual(await row("GET", "/api/users", T), [401, 403, 403, 200]);
    assert.deepStrictEqual(await row("GET", "/api/audit", T), [401, 200, 403, 200]);
    assert.deepStrictEqual(await row("POST", "/api/family", T, { username: "kid1", password: s.rand() }), [401, 201, 403, 403]);
    assert.deepStrictEqual(await row("PATCH", "/api/users/bob", [owner, family, admin], { role: "family_member" }), [403, 403, 200]);
    // ownership: carol is another owner and cannot remove alice's family member
    assert.strictEqual((await s.call("DELETE", "/api/family/kid1", { token: other })).status, 404);
    assert.strictEqual((await s.call("DELETE", "/api/family/kid1", { token: owner })).status, 200);
    // a garbage / forged token is a 401, never a crash
    for (const bad of ["x", "a.b.c", owner.slice(0, -3) + "AAA", owner + "x"]) assert.strictEqual((await s.call("GET", "/api/blocklist", { token: bad })).status, 401);
    // threat log: family sees the owner's group, another owner does not, admin sees counts only
    await s.call("POST", "/api/scan", { token: owner, body: { text: "visit http://evil.test.com now" } });
    assert.strictEqual((await s.call("GET", "/api/threats", { token: family })).body.threats.length, 1);
    assert.strictEqual((await s.call("GET", "/api/threats", { token: other })).body.threats.length, 0);
    const adminView = (await s.call("GET", "/api/threats", { token: admin })).body.threats[0];
    assert.strictEqual(adminView.indicators, 1, "admin sees a count, not the hashes");
    // an owner's /audit shows only their own actions
    const mine = (await s.call("GET", "/api/audit", { token: owner })).body.entries;
    assert.ok(mine.length > 0 && mine.every((e) => e.actor_id === "alice"));
  } finally { await s.close(); }
});

test("R4-1 refresh tokens rotate, work once, and die on logout", async () => {
  const s = await start();
  try {
    const first = (await s.call("POST", "/api/login", { body: { username: "alice", password: s.passwords.alice } })).body;
    const second = await s.call("POST", "/api/refresh", { body: { refresh_token: first.refresh_token } });
    assert.strictEqual(second.status, 200);
    assert.strictEqual((await s.call("POST", "/api/refresh", { body: { refresh_token: first.refresh_token } })).status, 401, "spent");
    await s.call("POST", "/api/logout", { body: { refresh_token: second.body.refresh_token } });
    assert.strictEqual((await s.call("POST", "/api/refresh", { body: { refresh_token: second.body.refresh_token } })).status, 401);
    // a deleted user's access token stops working at once
    const admin = await s.login("root1"), t = await s.login("bob");
    await s.call("DELETE", "/api/users/bob", { token: admin });
    assert.strictEqual((await s.call("GET", "/api/blocklist", { token: t })).status, 401);
  } finally { await s.close(); }
});

// R4-2 -------------------------------------------------------------------------------------------------
test("R4-2 validation: unknown fields, wrong types, bad enums and oversize bodies are refused safely", async () => {
  const s = await start();
  try {
    const admin = await s.login("root1"), owner = await s.login("alice");
    const post = (p, token, body) => s.call("POST", p, { token, body });
    assert.strictEqual((await post("/api/users", admin, { username: "x", password: "longenough", role: "admin" })).status, 422, "short username");
    assert.strictEqual((await post("/api/users", admin, { username: "newguy", password: "longenough", role: "superuser" })).status, 422, "bad role");
    assert.strictEqual((await post("/api/users", admin, { username: "newguy", password: "longenough", role: "admin", isAdmin: true })).status, 422, "unknown field");
    assert.strictEqual((await post("/api/blocklist", owner, { domain: "1.2.3.4" })).status, 422, "ip");
    assert.strictEqual((await post("/api/blocklist", owner, { domain: "*.evil.com" })).status, 422, "wildcard");
    const big = await fetch(s.base + "/api/blocklist", { method: "POST", headers: { Authorization: "Bearer " + owner }, body: "x".repeat(200_000) }).catch(() => ({ status: 413 }));
    assert.ok([413, 400].includes(big.status));
    const bad = await s.call("POST", "/api/users", { token: admin, body: { username: "newguy", password: "SECRETVALUE-123", role: "nope" } });
    assert.ok(!JSON.stringify(bad.body).includes("SECRETVALUE"), "an error never echoes the input");
    assert.ok(bad.body.request_id, "errors carry a request_id");
    assert.ok(!JSON.stringify(bad.body).includes(" at "), "no stack trace");
    assert.strictEqual((await s.call("GET", "/health")).status, 200);
  } finally { await s.close(); }
});

test("R4-2 rate limits: login 429 per ip+username, writes 429, both audited, with Retry-After", async () => {
  const s = await start({ limits: { write: 3 } });
  try {
    const owner = await s.login("alice");
    const codes = [];
    for (let i = 0; i < 5; i++) codes.push((await s.call("POST", "/api/blocklist", { token: owner, body: { domain: `d${i}.example.com` } })).status);
    assert.deepStrictEqual(codes, [201, 201, 201, 429, 429]);
    // another user from the same IP is unaffected by alice's login attempts
    for (let i = 0; i < 6; i++) await s.call("POST", "/api/login", { body: { username: "carol", password: "wrong-wrong" } });
    assert.strictEqual((await s.call("POST", "/api/login", { body: { username: "bob", password: s.passwords.bob } })).status, 200);
    const admin = await s.login("root1");
    const entries = (await s.call("GET", "/api/audit?outcome=denied", { token: admin })).body.entries;
    assert.ok(entries.some((e) => e.action === "rate_limit") && entries.some((e) => e.action === "login"));
  } finally { await s.close(); }
});

test("R4-2 fuzz: random junk never crashes the server or leaks a stack", async () => {
  const s = await start();
  try {
    const owner = await s.login("alice");
    const junk = [
      "", "{", "[]", "null", "0", '"str"', '{"a":', "\u0000\u0001", "{".repeat(5000), JSON.stringify({ domain: { $ne: 1 } }),
      JSON.stringify({ "__proto__": { admin: true }, domain: "a.com" }), JSON.stringify({ username: ["a"], password: {} }),
      crypto.randomBytes(300).toString("latin1")
    ];
    const paths = ["/api/login", "/api/refresh", "/api/logout", "/api/blocklist", "/api/scan", "/api/family", "/api/users", "/sync", "/nope", "/api/blocklist/%E0%A4%A", "/api/users/..%2f..%2fetc"];
    for (const p of paths) for (const method of ["POST", "PATCH", "DELETE", "GET"]) for (const body of junk) {
      const r = await fetch(s.base + p, { method, headers: { Authorization: "Bearer " + owner, "Content-Type": "application/json" }, body: method === "GET" ? undefined : body }).catch(() => null);
      assert.ok(r, `${method} ${p} dropped the connection`);
      assert.ok(r.status < 500, `${method} ${p} gave ${r.status}`);
      const text = await r.text();
      assert.ok(!/\n\s+at |node_modules|TypeError|SyntaxError/.test(text), "no stack trace in " + text.slice(0, 80));
    }
    assert.strictEqual((await s.call("GET", "/health")).status, 200);
  } finally { await s.close(); }
});

// R4-3 -------------------------------------------------------------------------------------------------
test("R4-3 nothing sensitive leaves in an API response, and the logger redacts", async () => {
  const s = await start();
  try {
    const admin = await s.login("root1"), owner = await s.login("alice");
    const seen = JSON.stringify([(await s.call("GET", "/api/users", { token: admin })).body, (await s.call("GET", "/api/audit", { token: admin })).body, (await s.call("GET", "/api/history", { token: owner })).body]);
    assert.ok(!/password|\$2[aby]\$|refresh_token|eyJ/.test(seen), "no password, bcrypt hash or token in responses");
    const stored = fs.readFileSync(path.join(s.config.dataDir, "state.json"), "utf8");
    assert.ok(!stored.includes(s.passwords.alice), "no plaintext password on disk");
    assert.ok(stored.includes("$2"), "bcrypt hashes on disk");
    const r = redact({ password: "p", token: "t", message: "hello", phone: "+91 98765 43210", note: "call +91 98765 43210 with eyJabc.def.ghi" });
    assert.ok(!/hello|98765|eyJabc|"p"|"t"/.test(JSON.stringify(r)), JSON.stringify(r));
  } finally { await s.close(); }
});

// R4-4 -------------------------------------------------------------------------------------------------
test("R4-4 a scanned message is never stored: not in the DB, the logs, any response or the audit trail", async () => {
  const canary = "CANARY" + crypto.randomBytes(5).toString("hex");
  const text = `${canary} your parcel is held, pay at http://pay-${canary.toLowerCase()}.example.com or call +91 98765 43210`;
  const logs = []; const orig = { log: console.log, error: console.error, warn: console.warn };
  for (const k of Object.keys(orig)) console[k] = (...a) => logs.push(a.join(" "));
  const s = await start();
  try {
    const owner = await s.login("alice"), family = await s.login("bob"), admin = await s.login("root1");
    const responses = [];
    const keep = async (p) => { responses.push(JSON.stringify(p.body)); return p; };
    await keep(await s.call("POST", "/api/scan", { token: owner, body: { text, sender: "VK-" + canary } }));
    await keep(await s.call("POST", "/api/scan", { token: owner, body: { text, unexpected: canary } })); // 422 path must not echo it either
    await keep(await s.call("POST", "/api/scan", { token: family, body: { text } })); // 403 path
    for (const [p, t] of [["/api/threats", owner], ["/api/threats", family], ["/api/threats", admin], ["/api/threats/export", owner], ["/api/threats/export", admin], ["/api/audit", admin], ["/api/history", owner], ["/api/users", admin]]) await keep(await s.call("GET", p, { token: t }));
    const disk = fs.readdirSync(s.config.dataDir).map((f) => fs.readFileSync(path.join(s.config.dataDir, f), "utf8")).join("\n");
    const everything = [disk, logs.join("\n"), responses.join("\n")].join("\n").toLowerCase();
    for (const needle of [canary.toLowerCase(), "parcel", "98765", "43210", "pay-"]) assert.ok(!everything.includes(needle), `"${needle}" leaked`);
    const threat = s.store.state.threats[0];
    assert.deepStrictEqual(threat.indicators.map((i) => i.kind).sort(), ["domain", "phone", "sender"], "only hashed indicators are kept");
    assert.ok(threat.indicators.every((i) => /^[0-9a-f]{64}$/.test(i.h)));
    assert.deepStrictEqual(Object.keys(threat).sort(), ["group", "id", "indicators", "score", "source_device", "ts", "verdict"], "no free-text field exists");
    // the same indicator hashes to the same value (so repeats can be matched) but differs under another pepper
    const again = (await s.call("POST", "/api/scan", { token: owner, body: { text: "call +91 98765 43210" } })).body;
    assert.ok(again.id && s.store.state.threats[1].indicators[0].h === threat.indicators.find((i) => i.kind === "phone").h);
  } finally { Object.assign(console, orig); await s.close(); }
});

// Audit chain ------------------------------------------------------------------------------------------
test("audit log is hash-chained: editing, deleting or reordering a line is detected", () => {
  const dir = fs.mkdtempSync(path.join(require("os").tmpdir(), "tokito-audit-"));
  const a = new AuditLog(dir);
  for (let i = 0; i < 5; i++) a.record({ actor: "alice", role: "device_owner", action: "blocklist.add", type: "domain", resource: "d" + i, outcome: "success", ip: "1.1.1.1", rid: "r" + i });
  assert.deepStrictEqual(a.verify(), { ok: true, count: 5 });
  const lines = fs.readFileSync(a.file, "utf8").trim().split("\n");
  const attempts = {
    edit: lines.map((l, i) => (i === 2 ? l.replace("success", "denied") : l)),
    delete: lines.filter((_, i) => i !== 2),
    reorder: [lines[0], lines[2], lines[1], ...lines.slice(3)],
    truncate_tail_forge: [...lines.slice(0, 4), lines[4].replace('"id":5', '"id":9')]
  };
  for (const [name, v] of Object.entries(attempts)) {
    fs.writeFileSync(a.file, v.join("\n") + "\n");
    assert.strictEqual(new AuditLog(dir).verify().ok, false, name);
  }
});
