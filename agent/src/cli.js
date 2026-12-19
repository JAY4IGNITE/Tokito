#!/usr/bin/env node
// tokito-agent verify-audit | seed
const crypto = require("crypto");
const { load } = require("./config");
const { Store } = require("./store");
const { hashPassword } = require("./crypto");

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
  console.error("usage: node src/cli.js verify-audit | seed");
  process.exit(2);
})();
