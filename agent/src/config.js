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

function load(overrides = {}) {
  loadEnvFile(path.join(__dirname, "..", ".env"));
  const env = { ...process.env, ...overrides };
  const defaultHosts = process.platform === "win32"
    ? "C:\\Windows\\System32\\drivers\\etc\\hosts"
    : "/etc/hosts";
  return {
    port: Number(env.PORT || 8443),
    jwtSecret: env.JWT_SECRET || "",
    adminUser: env.ADMIN_USER || "admin",
    adminPassword: env.ADMIN_PASSWORD || "",
    hostsFile: env.HOSTS_FILE || defaultHosts,
    dataDir: path.resolve(env.DATA_DIR || path.join(__dirname, "..", "data")),
    deviceName: env.DEVICE_NAME || os.hostname()
  };
}

module.exports = { load };
