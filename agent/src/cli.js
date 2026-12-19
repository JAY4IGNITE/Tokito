#!/usr/bin/env node
// tokito-agent verify-audit | seed | pair | history | check-file <path>
const crypto = require("crypto");
const { load } = require("./config");
const { Store } = require("./store");
const { hashPassword } = require("./crypto");
const fs = require("fs");

const [cmd] = process.argv.slice(2);
const config = load();
const store = new Store(config.dataDir);

(async () => {
  if (cmd === "verify-audit") {
    const r = store.auditLog.verify();
    console.log(r.ok ? `audit log OK, ${r.count} entries, chain intact` : `audit log TAMPERED at entry ${r.brokenAt}`);
    process.exit(r.ok ? 0 : 1);
  }
  if (cmd === "seed") { // one user per role for the demo; passwords are random and shown once
    const out = [];
    for (const [name, role, group] of [["owner1", "device_owner", "owner1"], ["family1", "family_member", "owner1"], ["admin1", "admin", "admin1"]]) {
      if (store.state.users[name]) { out.push(`${name} (${role}) already exists`); continue; }
      const pw = crypto.randomBytes(9).toString("base64url");
      store.state.users[name] = { role, group, hash: await hashPassword(pw) };
      out.push(`${name.padEnd(8)} ${role.padEnd(14)} password: ${pw}`);
    }
    store.save();
    console.log(out.join("\n"));
    return;
  }
  if (cmd === "history") {
    for (const h of store.history(Number(process.argv[3]) || 30).reverse()) console.log([new Date(h.ts).toISOString(), h.direction.padEnd(3), h.status.padEnd(8), `${h.action} ${h.kind} ${h.value}`.trim().padEnd(40), `${h.latency_ms}ms`.padStart(7), h.peer_name, h.reason].join("  "));
    return;
  }
  if (cmd === "check-file") { // hash a file and look it up in the synced signatures
    const hash = crypto.createHash("sha256").update(fs.readFileSync(process.argv[3])).digest("hex");
    const hit = store.isSignature(hash);
    console.log(`${hit ? "MATCH: known threat signature" : "no match"}  sha256=${hash}`);
    process.exit(hit ? 1 : 0);
  }
  if (cmd === "pair") { // asks the running agent for a one-time QR; the account must be a device owner
    const base = `http://127.0.0.1:${config.port}`, h = { "Content-Type": "application/json" };
    const login = await (await fetch(base + "/api/login", { method: "POST", headers: h, body: JSON.stringify({ username: process.env.TOKITO_USER, password: process.env.TOKITO_PASSWORD }) })).json();
    if (!login.access_token) { console.error("login failed: set TOKITO_USER and TOKITO_PASSWORD"); process.exit(1); }
    const r = await fetch(base + "/api/pair/start", { method: "POST", headers: { ...h, Authorization: "Bearer " + login.access_token }, body: "{}" });
    if (r.status !== 201) { console.error(r.status === 403 ? "only a device owner may pair devices" : "could not start pairing"); process.exit(1); }
    const p = await r.json();
    const { fingerprint, expires_at, ...qr } = p;
    require("qrcode-terminal").generate(JSON.stringify({ ...qr, expires_at }), { small: true });
    console.log(`Scan within 120 s. Fingerprint to compare on the phone: ${fingerprint}`);
    return;
  }
  console.error("usage: node src/cli.js verify-audit | seed | pair | history [n] | check-file <path>");
  process.exit(2);
})();
