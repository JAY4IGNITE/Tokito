const fs = require("fs");
const path = require("path");
const { load, missing } = require("./config");
const log = require("./log");
const { ready } = require("./sodium");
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
  await ready;
  const store = new Store(config.dataDir);
  if (!Object.keys(store.state.users).length) {
    if (config.adminPassword.length < 8 || config.ownerPassword.length < 8) { console.error("Set ADMIN_PASSWORD and OWNER_PASSWORD (8+ characters) in agent/.env to create the first users."); process.exit(1); }
    store.state.users[config.adminUser] = { role: "admin", group: config.adminUser, hash: await hashPassword(config.adminPassword) };
    store.state.users[config.ownerUser] = { role: "device_owner", group: config.ownerUser, hash: await hashPassword(config.ownerPassword) };
    store.save();
    console.log(`Created admin "${config.adminUser}" and device owner "${config.ownerUser}".`);
  }
  try { applyBlocklist(config.hostsFile, store.domains(), path.join(config.dataDir, "hosts.bak")); } catch (e) { log.warn(`${e.message}. Blocking will not work until the agent runs with those rights, or HOSTS_FILE points somewhere writable.`); }

  const server = createServer({ store, config });
  let bonjour = null;
  const shutdown = (sig) => {
    log.warn("shutting down", { signal: sig });
    try { bonjour && bonjour.destroy(); } catch {}
    server.close(() => process.exit(0));
    setTimeout(() => process.exit(0), 5000).unref();
  };
  process.on("SIGTERM", () => shutdown("SIGTERM"));
  process.on("SIGINT", () => shutdown("SIGINT"));
  server.listen(config.port, config.host, () => {
    console.log(`Tokito agent listening on :${config.port}`);
    if (fs.existsSync("/.dockerenv") && !process.env.PUBLIC_HOSTS) console.warn("Running in a container: the address inside Docker is unreachable from a phone. Set PUBLIC_HOSTS=<laptop Wi-Fi IP> in agent/.env.");
    if (process.platform === "win32") console.log("If the phone cannot connect, allow the port once (as administrator): scripts\\allow-firewall.ps1");
    console.log(`This laptop's fingerprint: ${store.fingerprint}  (compare it with the phone's screen)`);
    console.log("To pair a phone, run:  npm run pair   (needs TOKITO_USER and TOKITO_PASSWORD of a device owner)");
    try {
      const { Bonjour } = require("bonjour-service");
      bonjour = new Bonjour();
      bonjour.publish({ name: `Tokito ${config.deviceName}`, type: "tokito", port: config.port, txt: { id: store.me.device_id, fp: store.fingerprint } });
      console.log("Announced on the local network as _tokito._tcp");
    } catch (e) { log.warn("mDNS unavailable, the QR code still carries the address", { error: e.message }); }
  });
})();
