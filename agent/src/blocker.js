const fs = require("fs");
const { execFile } = require("child_process");

const BEGIN = "# TOKITO-BEGIN (managed by the Tokito agent, do not edit)";
const END = "# TOKITO-END";

/** Writes the blocklist into the hosts file between markers, leaving the rest of the file alone. */
function applyBlocklist(hostsFile, domains) {
  let text = "";
  try { text = fs.readFileSync(hostsFile, "utf8"); } catch { /* a missing file is created below */ }
  const eol = text.includes("\r\n") ? "\r\n" : "\n";
  const start = text.indexOf(BEGIN);
  const stop = text.indexOf(END);
  if (start !== -1 && stop > start) text = text.slice(0, start) + text.slice(stop + END.length).replace(/^\r?\n/, "");
  text = text.replace(/\s+$/, "");
  if (domains.length) {
    const lines = domains.flatMap((d) => [`0.0.0.0 ${d}`, `0.0.0.0 www.${d}`]);
    text += `${eol}${BEGIN}${eol}${lines.join(eol)}${eol}${END}`;
  }
  fs.writeFileSync(hostsFile, text + eol);
}

/** Tells the system resolver to forget what it cached, so a newly blocked domain stops opening at once. Best effort. */
function flushDns() {
  const cmd = process.platform === "win32" ? ["ipconfig", ["/flushdns"]]
    : process.platform === "darwin" ? ["dscacheutil", ["-flushcache"]]
    : ["resolvectl", ["flush-caches"]];
  execFile(cmd[0], cmd[1], { timeout: 5000 }, () => {});
}

module.exports = { applyBlocklist, flushDns, BEGIN, END };
