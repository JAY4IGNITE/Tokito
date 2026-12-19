#!/usr/bin/env node
// R3-3 acceptance: times phone -> laptop enforcement and fails (exit 1) if it takes more than 10 s.
//   real phone:  TOKITO_USER=.. TOKITO_PASSWORD=.. node scripts/accept.js example-scam.test.com   (then block it on the phone)
//   no phone:    ... node scripts/accept.js example-scam.test.com --simulate                       (a software phone pairs and pushes)
// Real-phone latency is enforced_at (laptop clock) minus created_at (phone clock): keep both on the same network time.
const dns = require("dns").promises;
const { load } = require("../src/config");
const LIMIT = Number(process.env.ACCEPT_LIMIT_MS) || 10_000; // the requirement: enforced within 10 s
const WAIT = Number(process.env.ACCEPT_WAIT_MS) || 120_000; // how long to wait for the phone
const [domain, flag] = process.argv.slice(2);
if (!domain) { console.error("usage: accept.js <domain> [--simulate]"); process.exit(2); }
const config = load(), base = config.agentUrl;
const api = async (p, token, body) => (await fetch(base + p, { method: body ? "POST" : "GET", headers: { "Content-Type": "application/json", ...(token ? { Authorization: "Bearer " + token } : {}) }, body: body && JSON.stringify(body) })).json();

(async () => {
  const { access_token: token } = await api("/api/login", null, { username: process.env.TOKITO_USER, password: process.env.TOKITO_PASSWORD });
  if (!token) { console.error("login failed: set TOKITO_USER and TOKITO_PASSWORD (a device owner)"); process.exit(2); }
  const started = Date.now();
  if (flag === "--simulate") {
    const { Phone } = require("../test/phone");
    await require("../src/sodium").ready;
    const phone = new Phone("Simulated phone");
    if ((await phone.pair(base, token)).status !== 201) { console.error("pairing failed"); process.exit(2); }
    await phone.send([phone.item("domain", domain)]);
  } else console.log(`Waiting for a sync of ${domain}. Block it on the phone now...`);

  let row;
  while (!row && Date.now() - started < WAIT) {
    row = (await api("/api/history", token)).history.find((h) => h.value === domain && h.direction === "in" && h.action === "add" && h.ts >= started - 1000);
    if (!row) await new Promise((r) => setTimeout(r, 250));
  }
  if (!row) { console.error("FAIL: the laptop never received it"); process.exit(1); }
  if (row.status !== "applied") { console.error(`FAIL: ${row.status}: ${row.reason}`); process.exit(1); }
  const total = row.enforced_at - row.created_at, onLaptop = row.latency_ms;
  let blocked, how;
  if (config.realHosts) { // the real hosts file: ask the OS resolver, which is what a browser or ping uses
    const addr = await dns.lookup(domain).then((r) => r.address, () => "no answer");
    blocked = addr === "0.0.0.0"; how = `OS resolver says ${domain} -> ${addr}`;
  } else { // a scratch HOSTS_FILE is invisible to the OS, so DNS cannot prove anything: check the file instead
    blocked = require("fs").readFileSync(config.hostsFile, "utf8").includes(`0.0.0.0 ${domain}`); how = `scratch hosts file ${blocked ? "has" : "lacks"} the entry (DNS not tested)`;
  }
  console.log(`phone -> enforced: ${total} ms   (laptop receive -> enforced: ${onLaptop} ms)   ${how}`);
  const ok = total <= LIMIT && blocked;
  console.log(ok ? "PASS" : `FAIL: ${blocked ? "too slow" : "not blocked"}`);
  process.exit(ok ? 0 : 1);
})();
