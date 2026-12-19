const fs = require("fs");
const { load, missing } = require("./config");
const log = require("./log");
const { Store } = require("./store");
const { createServer } = require("./server");
const { hashPassword } = require("./crypto");
const { applyBlocklist } = require("./blocker");

(async () => {
  const config = load();
  const bad = missing(config);
  if (bad.length) { console.error(`Missing or too short (need 32+ characters) in agent/.env: ${bad.join(", ")}. Copy .env.example.`); process.exit(1); }
  // A crash must leave a line in the log, never a stack trace on the wire and never a silent hang.
  process.on("uncaughtException", (e) => { log.error("uncaught exception", { error: e.message }); process.exit(1); });
  process.on("unhandledRejection", (e) => log.error("unhandled rejection", { error: e && e.message }));
  const store = new Store(config.dataDir);
  if (!Object.keys(store.state.users).length) {
    if (!config.adminPassword || config.adminPassword.length < 8) { console.error("Set ADMIN_PASSWORD in agent/.env to create the first admin."); process.exit(1); }
    store.state.users[config.adminUser] = { role: "admin", group: config.adminUser, hash: await hashPassword(config.adminPassword) };
    store.save();
    console.log(`Created admin "${config.adminUser}".`);
  }
  try { applyBlocklist(config.hostsFile, store.domains()); } catch (e) { log.warn(`Cannot write ${config.hostsFile} (${e.code}). Run as administrator/root, or set HOSTS_FILE.`); }

  const server = createServer({ store, config });
  server.listen(config.port, "0.0.0.0", () => {
    const ips = Object.values(require("os").networkInterfaces()).flat().filter((i) => i.family === "IPv4" && !i.internal).map((i) => i.address);
    const pairing = JSON.stringify({ v: 1, name: config.deviceName, hosts: ips, port: config.port, pairId: store.pairId, key: store.state.key });
    fs.writeFileSync(require("path").join(config.dataDir, "pairing.json"), pairing, { mode: 0o600 });
    console.log(`Tokito agent listening on :${config.port}`);
    console.log("\nScan this with Tokito > Settings > Device sync > Pair:\n");
    require("qrcode-terminal").generate(pairing, { small: true });
    try {
      const { Bonjour } = require("bonjour-service");
      new Bonjour().publish({ name: `Tokito ${config.deviceName}`, type: "tokito", port: config.port, txt: { id: store.pairId } });
      console.log("Announced on the local network as _tokito._tcp");
    } catch (e) { console.warn("mDNS unavailable, pair with the QR code instead:", e.message); }
  });
})();
