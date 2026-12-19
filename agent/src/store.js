const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const { AuditLog } = require("./audit");
const { newIdentity, fingerprint } = require("./sodium");

const LOG_MAX = 5000, HISTORY_MAX = 500;
/** (lamport, origin_device) decides who wins; the same item twice compares equal. */
const cmp = (a, b) => a.lamport - b.lamport || (a.origin_device < b.origin_device ? -1 : a.origin_device > b.origin_device ? 1 : 0);

/** JSON-file state (mode 0600): identity keys, trusted peers, threat items, sync history, users. Message contents are never stored. */
class Store {
  constructor(dir) {
    this.dir = dir;
    fs.mkdirSync(dir, { recursive: true });
    this.file = path.join(dir, "state.json");
    this.auditLog = new AuditLog(dir);
    this.pairing = null; // in memory only: { secret, exp, owner, group }
    this.state = fs.existsSync(this.file) ? JSON.parse(fs.readFileSync(this.file, "utf8")) : {};
    Object.assign(this.state, { users: {}, refresh: {}, threats: [], peers: {}, items: {}, log: [], head: 0, lamport: 0, history: [], ...this.state });
    if (!this.state.identity) this.state.identity = newIdentity();
    this.ids = new Set(this.state.log.map((i) => i.id));
    this.save();
  }
  save() { fs.writeFileSync(this.file, JSON.stringify(this.state, null, 2), { mode: 0o600 }); }
  get me() { return this.state.identity; }
  get fingerprint() { return fingerprint(this.me.ed_pk, this.me.x_pk); }

  // --- threat items ------------------------------------------------------------------------------
  domains() { return Object.values(this.state.items).filter((i) => i.kind === "domain" && i.action === "add").map((i) => i.value).sort(); }
  isBlocked(domain) { const i = this.state.items[`domain:${domain}`]; return !!i && i.action === "add"; }
  isSignature(hash) { const i = this.state.items[`signature:${hash}`]; return !!i && i.action === "add"; }

  /** A new item made on this laptop (REST call or CLI). */
  newItem({ kind, value, action, source = "laptop", severity = "high" }) {
    this.state.lamport += 1;
    return { id: crypto.randomUUID(), kind, value, action, severity, source, created_at: Date.now(), lamport: this.state.lamport, origin_device: this.me.device_id };
  }

  /** Idempotent last-writer-wins merge. `{status:"applied"|"rejected", reason, changed}`. */
  merge(item) {
    if (this.ids.has(item.id)) return { status: "applied", reason: "duplicate", changed: false };
    this.state.lamport = Math.max(this.state.lamport, item.lamport);
    const key = `${item.kind}:${item.value}`, cur = this.state.items[key];
    if (cur && cmp(item, cur) <= 0) return { status: "rejected", reason: "older than the current entry", changed: false };
    const wasOn = !!cur && cur.action === "add";
    this.state.items[key] = item;
    this.state.log.push({ idx: ++this.state.head, ...item }); this.ids.add(item.id);
    if (this.state.log.length > LOG_MAX) this.ids.delete(this.state.log.shift().id);
    return { status: "applied", reason: "", changed: wasOn !== (item.action === "add") };
  }
  /** Items the peer has not seen: log entries after its cursor that did not originate on that peer. */
  since(cursor, peerId, limit = 200) {
    return this.state.log.filter((e) => e.idx > cursor && e.origin_device !== peerId).slice(0, limit).map(({ idx, ...item }) => item);
  }

  // --- history -----------------------------------------------------------------------------------
  /** id, ts, direction(in|out), peer_name, kind, value, action, status(applied|rejected|failed), latency_ms, reason (+ created/received/enforced timestamps). */
  addHistory(row) {
    this.state.history.push({ id: crypto.randomBytes(4).toString("hex"), ts: Date.now(), ...row });
    if (this.state.history.length > HISTORY_MAX) this.state.history.shift();
  }
  history(limit = 100) { return this.state.history.slice(-limit).reverse(); }

  audit(e) { return this.auditLog.record(e); }
}
module.exports = { Store, cmp };
