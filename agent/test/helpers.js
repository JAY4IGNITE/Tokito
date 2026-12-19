const fs = require("fs");
const os = require("os");
const path = require("path");
const { Store } = require("../src/store");
const { createServer } = require("../src/server");
const crypto = require("crypto");
const { hashPassword } = require("../src/crypto");

// Throwaway credentials, different every run, so no password literal lives in the repo.
const rand = () => crypto.randomBytes(12).toString("hex");
const passwords = {};

async function start(opts = {}) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "tokito-agent-"));
  const hosts = path.join(dir, "hosts");
  fs.writeFileSync(hosts, "127.0.0.1 localhost\n");
  const config = { jwtSecret: rand() + rand(), hostsFile: hosts, dataDir: dir, noFlush: true };
  const store = new Store(dir);
  for (const [name, role] of [["alice", "owner"], ["bob", "family"], ["root1", "admin"]]) {
    passwords[name] = rand();
    store.state.users[name] = { role, hash: await hashPassword(passwords[name]) };
  }
  store.save();
  const clock = { t: Date.now() };
  const server = createServer({ store, config, now: opts.fakeClock ? () => clock.t : Date.now });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const base = `http://127.0.0.1:${server.address().port}`;
  const call = async (method, p, { body, token } = {}) => {
    const res = await fetch(base + p, { method, headers: { "Content-Type": "application/json", ...(token ? { Authorization: "Bearer " + token } : {}) }, body: body === undefined ? undefined : JSON.stringify(body) });
    return { status: res.status, body: await res.json().catch(() => ({})), headers: res.headers };
  };
  const login = async (u) => (await call("POST", "/api/login", { body: { username: u, password: passwords[u] } })).body.token;
  return { store, hosts, call, login, clock, base, rand, close: () => new Promise((r) => server.close(r)) };
}
module.exports = { start };
