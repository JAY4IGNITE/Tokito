const fs = require("fs");
const path = require("path");
const os = require("os");

function loadEnvFile(file) {
  if (!fs.existsSync(file)) return;
  for (const line of fs.readFileSync(file, "utf8").split(/\r?\n/)) {
    const m = /^\s*([A-Z0-9_]+)\s*=\s*(.*)\s*$/.exec(line);
    if (m && !line.trim().startsWith("#") && process.env[m[1]] === undefined) process.env[m[1]] = m[2];
  }
}

const REQUIRED = ["JWT_SECRET", "HMAC_PEPPER"];

function load(overrides = {}) {
  loadEnvFile(path.join(__dirname, "..", ".env"));
  const env = { ...process.env, ...overrides };
  const num = (k, d) => (Number.isFinite(Number(env[k])) && Number(env[k]) > 0 ? Number(env[k]) : d);
  return {
    port: Number(env.PORT || 8443),
    jwtSecret: env.JWT_SECRET || "",
    pepper: env.HMAC_PEPPER || "",
    adminUser: env.ADMIN_USER || "admin",
    adminPassword: env.ADMIN_PASSWORD || "",
    ownerUser: env.OWNER_USER || "owner",
    ownerPassword: env.OWNER_PASSWORD || "",
    hostsFile: env.HOSTS_FILE || (process.platform === "win32" ? "C:\\Windows\\System32\\drivers\\etc\\hosts" : "/etc/hosts"),
    realHosts: !env.HOSTS_FILE, // only the real hosts file is worth a DNS flush
    dataDir: path.resolve(env.DATA_DIR || path.join(__dirname, "..", "data")),
    deviceName: env.DEVICE_NAME || os.hostname(),
    // Requests per minute. Lower them in .env to see a 429 quickly in a demo.
    limits: { login: num("RATE_LOGIN", 5), write: num("RATE_WRITE", 30), read: num("RATE_READ", 120), sync: num("RATE_SYNC", 120) }
  };
}

/** Names of required settings that are missing or too short to be a real secret. */
function missing(config) {
  return REQUIRED.filter((k) => (k === "JWT_SECRET" ? config.jwtSecret : config.pepper).length < 32);
}

module.exports = { load, missing, REQUIRED };
