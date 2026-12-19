const fs = require("fs");
const path = require("path");
const { execFile } = require("child_process");

const BEGIN = "# TOKITO BEGIN (managed by the Tokito agent, do not edit)";
const END = "# TOKITO END";

/** Writes the blocklist into the managed block of the hosts file and leaves every other line alone.
 *  Atomic (temp file + rename) and the previous file is copied to `backup` first. Throws a plain-English error when not allowed. */
function applyBlocklist(hostsFile, domains, backup) {
  let text = "";
  try { text = fs.readFileSync(hostsFile, "utf8"); } catch (e) { if (e.code !== "ENOENT") throw denied(hostsFile, e); }
  const eol = text.includes("\r\n") ? "\r\n" : "\n";
  const start = text.indexOf(BEGIN), stop = text.indexOf(END);
  if (start !== -1 && stop > start) text = text.slice(0, start) + text.slice(stop + END.length).replace(/^\r?\n/, "");
  text = text.replace(/\s+$/, "");
  if (domains.length) text += `${eol}${BEGIN}${eol}${domains.flatMap((d) => [`0.0.0.0 ${d}`, `0.0.0.0 www.${d}`]).join(eol)}${eol}${END}`;
  try {
    if (backup && fs.existsSync(hostsFile)) fs.copyFileSync(hostsFile, backup);
    const tmp = path.join(path.dirname(hostsFile), `.tokito-${process.pid}.tmp`);
    fs.writeFileSync(tmp, text + eol);
    try { fs.renameSync(tmp, hostsFile); } catch (e) { fs.rmSync(tmp, { force: true }); throw e; }
  } catch (e) { throw denied(hostsFile, e); }
}
const denied = (f, e) => Object.assign(new Error(["EACCES", "EPERM", "EROFS"].includes(e.code) ? `cannot write ${f}: run the agent as administrator/root` : `cannot write ${f}: ${e.code || e.message}`), { code: e.code });

const FLUSH = {
  win32: ["ipconfig", ["/flushdns"]],
  darwin: ["sh", ["-c", "dscacheutil -flushcache; killall -HUP mDNSResponder"]],
  linux: ["resolvectl", ["flush-caches"]]
};
/** Best effort: a missing resolvectl (no systemd-resolved) is not a failure of the block itself. */
const flushDns = () => new Promise((res) => { const f = FLUSH[process.platform]; if (!f) return res(false); execFile(f[0], f[1], { timeout: 4000 }, (err) => res(!err)); });

module.exports = { applyBlocklist, flushDns, BEGIN, END };
