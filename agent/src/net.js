const os = require("os");

// Adapters that never lead to a phone: container bridges, WSL, VM host-only networks, tunnels.
const VIRTUAL = /(vethernet|wsl|docker|virtualbox|vmware|vmnet|hyper-v|br-|veth|utun|tailscale|zerotier|loopback|bluetooth|tun|tap)/i;
const PRIVATE = /^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/;

/**
 * The laptop's addresses a phone on the same Wi-Fi could use, best first: real adapters before virtual ones,
 * private ranges before anything else. PUBLIC_HOSTS (comma separated) replaces the guess, which is what you
 * need in a container, where the agent only sees the container's own network.
 */
function lanAddresses(interfaces = os.networkInterfaces(), override = process.env.PUBLIC_HOSTS) {
  if (override && override.trim()) return override.split(",").map((s) => s.trim()).filter(Boolean);
  const found = [];
  for (const [name, list] of Object.entries(interfaces)) {
    for (const i of list || []) {
      if (i.family !== "IPv4" || i.internal || i.address.startsWith("169.254.")) continue;
      found.push({ address: i.address, virtual: VIRTUAL.test(name), private: PRIVATE.test(i.address) });
    }
  }
  const rank = (x) => (x.virtual ? 2 : 0) + (x.private ? 0 : 1);
  return found.sort((a, b) => rank(a) - rank(b)).map((x) => x.address);
}

module.exports = { lanAddresses };
