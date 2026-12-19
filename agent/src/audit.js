const fs = require("fs");
const path = require("path");
const crypto = require("crypto");

const sha256 = (s) => crypto.createHash("sha256").update(s).digest("hex");
const FIELDS = ["id", "ts", "actor_id", "actor_role", "action", "resource_type", "resource_id", "outcome", "ip", "request_id", "prev_hash"];
const digest = (e) => sha256(JSON.stringify(FIELDS.map((k) => e[k])));

/** Append-only audit log. Each line hashes the one before, so editing or deleting a line is detectable. */
class AuditLog {
  constructor(dir) {
    this.file = path.join(dir, "audit.log");
    const all = this.all();
    this.last = all[all.length - 1] || { id: 0, entry_hash: "0".repeat(64) };
  }
  all() {
    if (!fs.existsSync(this.file)) return [];
    return fs.readFileSync(this.file, "utf8").split("\n").filter(Boolean).map((l) => JSON.parse(l));
  }
  /** resource_id is stored as a short hash: a domain or username never appears in the log. */
  record({ actor = "?", role = "?", action, type = "", resource = "", outcome, ip = "", rid = "" }) {
    const e = {
      id: this.last.id + 1, ts: new Date().toISOString(), actor_id: actor, actor_role: role, action,
      resource_type: type, resource_id: resource ? sha256(String(resource)).slice(0, 16) : "", outcome, ip, request_id: rid, prev_hash: this.last.entry_hash
    };
    e.entry_hash = digest(e);
    fs.appendFileSync(this.file, JSON.stringify(e) + "\n");
    this.last = e;
    return e;
  }
  /** Newest first. Filters: actor, action, outcome; `before` is an id cursor. */
  query({ limit = 50, before, actor, action, outcome } = {}) {
    let rows = this.all().reverse();
    if (before) rows = rows.filter((e) => e.id < before);
    if (actor) rows = rows.filter((e) => e.actor_id === actor);
    if (action) rows = rows.filter((e) => e.action === action);
    if (outcome) rows = rows.filter((e) => e.outcome === outcome);
    const page = rows.slice(0, limit);
    return { entries: page, next_before: rows.length > limit ? page[page.length - 1].id : null };
  }
  /** `{ok:true, count}` or `{ok:false, brokenAt}` for the first line that doesn't match its hash or its predecessor. */
  verify() {
    let prev = "0".repeat(64), n = 0;
    for (const l of fs.existsSync(this.file) ? fs.readFileSync(this.file, "utf8").split("\n").filter(Boolean) : []) {
      let e; try { e = JSON.parse(l); } catch { return { ok: false, brokenAt: n + 1 }; }
      if (e.id !== n + 1 || e.prev_hash !== prev || e.entry_hash !== digest(e)) return { ok: false, brokenAt: e.id ?? n + 1 };
      prev = e.entry_hash; n++;
    }
    return { ok: true, count: n };
  }
}
module.exports = { AuditLog };
