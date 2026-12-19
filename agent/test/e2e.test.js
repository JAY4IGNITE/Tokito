const test = require("node:test");
const assert = require("node:assert");
const { spawn } = require("node:child_process");
const fs = require("fs");
const os = require("os");
const path = require("path");
const crypto = require("crypto");
const { seal, open } = require("../src/crypto");
const rand = () => crypto.randomBytes(16).toString("hex");

// The real agent process, the real pairing file, and a phone that talks the same protocol the app does.
test("end to end: start the agent, pair from its code, block a domain from the phone, see it blocked on the laptop", async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "tokito-e2e-"));
  const hosts = path.join(dir, "hosts");
  fs.writeFileSync(hosts, "127.0.0.1 localhost\n");
  const jwt = rand() + rand(), pepper = rand() + rand(), adminPass = rand();
  const port = 20000 + Math.floor(Math.random() * 20000);
  const agent = spawn(process.execPath, [path.join(__dirname, "..", "src", "index.js")], {
    env: { ...process.env, PORT: String(port), JWT_SECRET: jwt, HMAC_PEPPER: pepper, ADMIN_USER: "admin", ADMIN_PASSWORD: adminPass, HOSTS_FILE: hosts, DATA_DIR: dir },
    stdio: ["ignore", "pipe", "pipe"]
  });
  try {
    await new Promise((res, rej) => {
      const t = setTimeout(() => rej(new Error("agent did not start")), 15000);
      agent.stdout.on("data", (d) => { if (String(d).includes("listening")) { clearTimeout(t); res(); } });
      agent.on("exit", (c) => rej(new Error("agent exited " + c)));
    });
    const pairing = JSON.parse(fs.readFileSync(path.join(dir, "pairing.json"), "utf8"));
    assert.strictEqual(pairing.port, port);
    const key = Buffer.from(pairing.key, "base64");
    const base = `http://127.0.0.1:${port}`;

    const t0 = Date.now();
    const res = await fetch(base + "/sync", { method: "POST", body: JSON.stringify({ pairId: pairing.pairId, data: seal(key, { ts: Date.now(), nonce: "e2e-1", block: ["fake-bank-login.com"] }, pairing.pairId) }) });
    assert.strictEqual(res.status, 200);
    const reply = open(key, (await res.json()).data, pairing.pairId);
    assert.deepStrictEqual(reply.blocklist, ["fake-bank-login.com"]);
    assert.ok(fs.readFileSync(hosts, "utf8").includes("0.0.0.0 fake-bank-login.com"));
    assert.ok(Date.now() - t0 < 10_000);

    // The laptop owner signs in and sees the same domain and the sync history.
    const login = await (await fetch(base + "/api/login", { method: "POST", body: JSON.stringify({ username: "admin", password: adminPass }) })).json();
    const list = await (await fetch(base + "/api/blocklist", { headers: { Authorization: "Bearer " + login.access_token } })).json();
    assert.deepStrictEqual(list.domains, ["fake-bank-login.com"]);
    const audit = await (await fetch(base + "/api/audit", { headers: { Authorization: "Bearer " + login.access_token } })).json();
    assert.ok(audit.entries.some((a) => a.action === "sync.accept" && a.outcome === "success"));
  } finally { agent.kill(); }
});
