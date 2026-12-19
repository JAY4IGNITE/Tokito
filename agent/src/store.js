const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const { AuditLog } = require("./audit");

/** JSON-file state: pairing key, blocklist, sync history, users, hashed threat log. Message contents are never stored. */
class Store {
  constructor(dir) {
    this.dir = dir;
    fs.mkdirSync(dir, { recursive: true });
    this.file = path.join(dir, "state.json");
    this.auditLog = new AuditLog(dir);
    this.state = fs.existsSync(this.file)
      ? JSON.parse(fs.readFileSync(this.file, "utf8"))
      : { pairId: crypto.randomBytes(6).toString("hex"), key: crypto.randomBytes(32).toString("base64"), blocklist: {}, history: [], users: {}, refresh: {}, threats: [] };
    this.state.refresh ||= {}; this.state.threats ||= [];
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

  audit(e) { return this.auditLog.record(e); }
}
module.exports = { Store };
