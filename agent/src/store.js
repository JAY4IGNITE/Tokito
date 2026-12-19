const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const { sha256 } = require("./crypto");

/** JSON-file state: pairing key, blocklist, sync history, users. Message contents are never stored. */
class Store {
  constructor(dir) {
    this.dir = dir;
    fs.mkdirSync(dir, { recursive: true });
    this.file = path.join(dir, "state.json");
    this.auditFile = path.join(dir, "audit.log");
    this.state = fs.existsSync(this.file)
      ? JSON.parse(fs.readFileSync(this.file, "utf8"))
      : { pairId: crypto.randomBytes(6).toString("hex"), key: crypto.randomBytes(32).toString("base64"), blocklist: {}, history: [], users: {} };
    this.save();
  }
  save() { fs.writeFileSync(this.file, JSON.stringify(this.state, null, 2), { mode: 0o600 }); }
  get key() { return Buffer.from(this.state.key, "base64"); }
  get pairId() { return this.state.pairId; }
  domains() { return Object.keys(this.state.blocklist).sort(); }

  block(domain, source) {
    const added = !this.state.blocklist[domain];
    this.state.blocklist[domain] = { since: Date.now(), source };
    if (added) this.log("block", domain, source);
    this.save();
    return added;
  }
  unblock(domain, source) {
    const had = !!this.state.blocklist[domain];
    delete this.state.blocklist[domain];
    if (had) this.log("unblock", domain, source);
    this.save();
    return had;
  }
  log(action, domain, source) {
    this.state.history.push({ ts: Date.now(), action, domain, source });
    if (this.state.history.length > 500) this.state.history.shift();
  }
  history(limit = 100) { return this.state.history.slice(-limit).reverse(); }

  /** Dangerous or suspicious sites the phone met: the site name and level only, never a full link or message. */
  noteSeen(domain, level, ts) {
    const seen = (this.state.seen ||= []);
    if (seen.some((x) => x.domain === domain && x.level === level && x.ts === ts)) return;
    seen.push({ ts, domain, level });
    if (seen.length > 200) seen.shift();
    this.save();
  }
  seen(limit = 100) { return (this.state.seen || []).slice(-limit).reverse(); }

  /** Audit entries carry a hash of the target, never the target or any message text. */
  audit(actor, role, action, outcome, target = "") {
    const entry = { ts: new Date().toISOString(), actor, role, action, outcome, target: target ? sha256(target).slice(0, 16) : "" };
    fs.appendFileSync(this.auditFile, JSON.stringify(entry) + "\n");
    return entry;
  }
  readAudit(limit = 100) {
    if (!fs.existsSync(this.auditFile)) return [];
    return fs.readFileSync(this.auditFile, "utf8").trim().split("\n").filter(Boolean).slice(-limit).reverse().map((l) => JSON.parse(l));
  }
}
module.exports = { Store };
