const fs = require("fs");
const { load } = require("./config");
const { Store } = require("./store");
const { createServer } = require("./server");
const { hashPassword } = require("./crypto");
const { applyBlocklist } = require("./blocker");

(async () => {
  const config = load();
  if (!config.jwtSecret || config.jwtSecret.length < 16) { console.error("Set JWT_SECRET in agent/.env (copy .env.example)."); process.exit(1); }
  const store = new Store(config.dataDir);
  if (!Object.keys(store.state.users).length) {
    if (!config.adminPassword || config.adminPassword.length < 8) { console.error("Set ADMIN_PASSWORD in agent/.env to create the first admin."); process.exit(1); }
    store.state.users[config.adminUser] = { role: "admin", hash: await hashPassword(config.adminPassword) };
    store.save();
    console.log(`Created admin "${config.adminUser}".`);
  }
  try { applyBlocklist(config.hostsFile, store.domains()); } catch (e) { console.warn(`Cannot write ${config.hostsFile} (${e.code}). Run as administrator/root, or set HOSTS_FILE.`); }

  const server = createServer({ store, config });
  server.listen(config.port, "0.0.0.0", () => {
    const ips = require("./net").lanAddresses();
    const pairing = JSON.stringify({ v: 1, name: config.deviceName, hosts: ips, port: config.port, pairId: store.pairId, key: store.state.key });
    fs.writeFileSync(require("path").join(config.dataDir, "pairing.json"), pairing, { mode: 0o600 });
    console.log(`Tokito agent listening on :${config.port}`);
    if (fs.existsSync("/.dockerenv") && !process.env.PUBLIC_HOSTS) console.warn("Running in a container: the address above is the container's, which a phone cannot reach. Set PUBLIC_HOSTS=<this computer's Wi-Fi address> in agent/.env and start again.");
    console.log(`Phone must be on the same Wi-Fi as this computer. Reachable at: ${ips.join(", ") || "(no network found)"} port ${config.port}`);
    if (process.platform === "win32") console.log("If the phone cannot connect, allow the port once (as administrator): scripts\\allow-firewall.ps1");
    console.log("\nScan this with Tokito > Settings > Device sync > Pair:\n");
    require("qrcode-terminal").generate(pairing, { small: true });
    try {
      const { Bonjour } = require("bonjour-service");
      new Bonjour().publish({ name: `Tokito ${config.deviceName}`, type: "tokito", port: config.port, txt: { id: store.pairId } });
      console.log("Announced on the local network as _tokito._tcp");
    } catch (e) { console.warn("mDNS unavailable, pair with the QR code instead:", e.message); }
  });
})();
