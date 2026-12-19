const test = require("node:test");
const assert = require("node:assert");
const fs = require("fs");
const os = require("os");
const path = require("path");
const crypto = require("crypto");
const { hashPassword, verifyPassword, signToken, verifyToken } = require("../src/crypto");
const { cleanDomain } = require("../src/validate");
const { RateLimiter } = require("../src/ratelimit");
const { applyBlocklist, BEGIN } = require("../src/blocker");

test("passwords are hashed, not stored", async () => {
  const pw = crypto.randomBytes(12).toString("hex");
  const h = await hashPassword(pw);
  assert.ok(!h.includes(pw));
  assert.ok(h.startsWith("$2") && h.split("$")[2] === "12", "bcrypt, cost 12");
  assert.ok(await verifyPassword(pw, h));
  assert.ok(!(await verifyPassword(pw + "x", h)));
});

test("tokens verify, expire and reject forgeries", () => {
  const t = signToken("s", { sub: "a", role: "owner" }, 60);
  assert.strictEqual(verifyToken("s", t).role, "owner");
  assert.strictEqual(verifyToken("other", t), null);
  assert.strictEqual(verifyToken("s", signToken("s", { sub: "a" }, -5)), null);
  assert.strictEqual(verifyToken("s", "garbage"), null);
});

test("cleanDomain accepts domains and urls, refuses everything else", () => {
  assert.strictEqual(cleanDomain("https://www.Evil-Bank.com/login?x=1"), "evil-bank.com");
  assert.strictEqual(cleanDomain("a.b.example.in"), "a.b.example.in");
  for (const bad of ["", "localhost", "1.2.3.4", "no spaces.com", "-x.com", "x", "a..com", 5, null, "0.0.0.0 evil.com"]) assert.strictEqual(cleanDomain(bad), null, String(bad));
});

test("rate limiter allows the limit then waits, then recovers", () => {
  let t = 0; const rl = new RateLimiter(2, 1000, () => t);
  assert.strictEqual(rl.check("k"), 0); assert.strictEqual(rl.check("k"), 0);
  assert.ok(rl.check("k") > 0);
  assert.strictEqual(rl.check("other"), 0);
  t = 1500; assert.strictEqual(rl.check("k"), 0);
});

test("hosts blocking keeps other lines and is replaceable", () => {
  const f = path.join(fs.mkdtempSync(path.join(os.tmpdir(), "h-")), "hosts");
  fs.writeFileSync(f, "127.0.0.1 localhost\r\n10.0.0.5 nas\r\n");
  applyBlocklist(f, ["evil.com", "scam.in"]);
  let t = fs.readFileSync(f, "utf8");
  assert.ok(t.includes("0.0.0.0 evil.com") && t.includes("0.0.0.0 www.scam.in") && t.includes("10.0.0.5 nas") && t.includes(BEGIN));
  applyBlocklist(f, ["scam.in"]);
  t = fs.readFileSync(f, "utf8");
  assert.ok(!t.includes("evil.com") && t.includes("scam.in"));
  applyBlocklist(f, []);
  t = fs.readFileSync(f, "utf8");
  assert.ok(!t.includes("TOKITO") && t.includes("localhost"));
});
