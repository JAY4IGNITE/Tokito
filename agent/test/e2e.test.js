const test = require("node:test");
const assert = require("node:assert");
const { spawn, execFileSync } = require("node:child_process");
const fs = require("fs");
const os = require("os");
const path = require("path");
const crypto = require("crypto");
const { Phone } = require("./phone");
const { ready } = require("../src/sodium");
const rand = () => crypto.randomBytes(16).toString("hex");

// The real agent process, the real CLI, and a phone that speaks the same protocol the app does.
test("end to end: start the agent, pair, block a domain from the phone, see it enforced and in `history`", async () => {
  await ready;
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "tokito-e2e-"));
  const hosts = path.join(dir, "hosts");
  fs.writeFileSync(hosts, "127.0.0.1 localhost\n");
  const ownerPass = rand(), port = 20000 + Math.floor(Math.random() * 20000);
  const env = { ...process.env, PORT: String(port), JWT_SECRET: rand() + rand(), HMAC_PEPPER: rand() + rand(), ADMIN_USER: "admin", ADMIN_PASSWORD: rand(), OWNER_USER: "owner", OWNER_PASSWORD: ownerPass, HOSTS_FILE: hosts, DATA_DIR: dir };
  const agent = spawn(process.execPath, [path.join(__dirname, "..", "src", "index.js")], { env, stdio: ["ignore", "pipe", "pipe"] });
  try {
    await new Promise((res, rej) => {
      const t = setTimeout(() => rej(new Error("agent did not start")), 15000);
      agent.stdout.on("data", (d) => { if (String(d).includes("listening")) { clearTimeout(t); res(); } });
      agent.on("exit", (c) => rej(new Error("agent exited " + c)));
    });
    const base = `http://127.0.0.1:${port}`;
    const login = await (await fetch(base + "/api/login", { method: "POST", body: JSON.stringify({ username: "owner", password: ownerPass }) })).json();
    const phone = new Phone("Pixel");
    assert.strictEqual((await phone.pair(base, login.access_token)).status, 201);

    const t0 = Date.now();
    const r = await phone.send([phone.item("domain", "fake-bank-login.com")]);
    assert.strictEqual(r.reply.results[0].status, "applied");
    assert.ok(fs.readFileSync(hosts, "utf8").includes("0.0.0.0 fake-bank-login.com"));
    assert.ok(Date.now() - t0 < 10_000);

    const out = execFileSync(process.execPath, [path.join(__dirname, "..", "src", "cli.js"), "history"], { env }).toString();
    assert.match(out, /applied\s+add domain fake-bank-login\.com/);
    assert.match(execFileSync(process.execPath, [path.join(__dirname, "..", "src", "cli.js"), "verify-audit"], { env }).toString(), /chain intact/);
    const list = await (await fetch(base + "/api/blocklist", { headers: { Authorization: "Bearer " + login.access_token } })).json();
    assert.deepStrictEqual(list.domains, ["fake-bank-login.com"]);
  } finally { agent.kill(); }
});
