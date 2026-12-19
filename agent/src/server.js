const fs = require("fs");
const http = require("http");
const path = require("path");
const { open, seal, hashPassword, verifyPassword, signToken, verifyToken } = require("./crypto");
const { RateLimiter } = require("./ratelimit");
const { cleanDomain, ROLES, USERNAME } = require("./validate");
const { applyBlocklist, flushDns } = require("./blocker");

// What each role may do. A missing permission is a 403.
const PERMS = {
  "blocklist:read": ["owner", "family", "admin"],
  "history:read": ["owner", "family", "admin"],
  "blocklist:write": ["owner", "admin"],
  "audit:read": ["admin"],
  "users:manage": ["admin"]
};

function createServer({ store, config, now = Date.now }) {
  const loginLimit = new RateLimiter(5, 60_000, now);
  const apiLimit = new RateLimiter(60, 60_000, now);
  const syncLimit = new RateLimiter(120, 60_000, now);
  const seen = new Map(); // nonce -> ts, to refuse a replayed sync request

  const reapply = () => { try { applyBlocklist(config.hostsFile, store.domains()); if (!config.noFlush) flushDns(); return true; } catch (e) { console.error("hosts update failed:", e.code || e.message); return false; } };

  const send = (res, code, body, headers = {}) => {
    const data = typeof body === "string" ? body : JSON.stringify(body);
    res.writeHead(code, { "Content-Type": typeof body === "string" ? "text/html; charset=utf-8" : "application/json", "Content-Length": Buffer.byteLength(data), "X-Content-Type-Options": "nosniff", ...headers });
    res.end(data);
  };

  const readBody = (req) => new Promise((resolve, reject) => {
    let size = 0; const chunks = [];
    req.on("data", (c) => { size += c.length; if (size > 64 * 1024) { reject(Object.assign(new Error("too large"), { status: 413 })); req.destroy(); } else chunks.push(c); });
    req.on("end", () => resolve(Buffer.concat(chunks).toString("utf8")));
    req.on("error", reject);
  });

  const json = async (req) => {
    const raw = await readBody(req);
    try { const v = JSON.parse(raw || "{}"); if (v && typeof v === "object") return v; } catch { /* falls through */ }
    throw Object.assign(new Error("invalid json"), { status: 400 });
  };

  function authorize(req, perm) {
    const h = req.headers.authorization || "";
    const claims = h.startsWith("Bearer ") ? verifyToken(config.jwtSecret, h.slice(7)) : null;
    if (!claims) return { status: 401 };
    if (!PERMS[perm].includes(claims.role)) return { status: 403, claims };
    return { claims };
  }

  async function syncHandler(req, res) {
    const body = await json(req);
    if (body.pairId !== store.pairId || typeof body.data !== "string") return send(res, 400, { error: "bad request", code: "pair" });
    let msg;
    try { msg = open(store.key, body.data, store.pairId); } catch { store.audit("device", "device", "sync", "rejected"); return send(res, 400, { error: "bad request", code: "key" }); }
    const t = now();
    if (typeof msg.nonce !== "string") return send(res, 400, { error: "bad request", code: "key" });
    if (Math.abs(t - Number(msg.ts)) > 300_000) { store.audit("device", "device", "sync", "clock"); return send(res, 400, { error: "bad request", code: "clock" }); }
    if (seen.has(msg.nonce)) { store.audit("device", "device", "sync", "replay"); return send(res, 400, { error: "bad request", code: "replay" }); }
    seen.set(msg.nonce, t);
    for (const [n, ts] of seen) if (t - ts > 600_000) seen.delete(n);

    let changed = false;
    for (const raw of Array.isArray(msg.block) ? msg.block.slice(0, 200) : []) { const d = cleanDomain(raw); if (d) changed = store.block(d, "phone") || changed; }
    for (const raw of Array.isArray(msg.unblock) ? msg.unblock.slice(0, 200) : []) { const d = cleanDomain(raw); if (d) changed = store.unblock(d, "phone") || changed; }
    for (const e of Array.isArray(msg.seen) ? msg.seen.slice(0, 100) : []) {
      const d = e && cleanDomain(e.domain);
      if (d && (e.level === "danger" || e.level === "caution") && Number.isFinite(e.ts)) store.noteSeen(d, e.level, e.ts);
    }
    if (changed) { reapply(); store.audit("device", "owner", "sync", "applied"); }
    const reply = { ts: t, blocklist: store.domains(), history: store.history(50) };
    return send(res, 200, { data: seal(store.key, reply, store.pairId) });
  }

  async function handle(req, res) {
    const url = new URL(req.url, "http://x");
    const ip = req.socket.remoteAddress || "?";
    const route = `${req.method} ${url.pathname}`;

    if (route === "POST /sync") {
      const wait = syncLimit.check(ip);
      if (wait) return send(res, 429, { error: "too many requests" }, { "Retry-After": String(wait) });
      return syncHandler(req, res);
    }
    if (route === "GET /health") return send(res, 200, { ok: true });
    if (route === "GET /" || route === "GET /dashboard") {
      const nonce = require("crypto").randomBytes(16).toString("base64");
      return send(res, 200, dashboard(nonce), { "Content-Security-Policy": `default-src 'none'; script-src 'nonce-${nonce}'; style-src 'nonce-${nonce}'; connect-src 'self'; base-uri 'none'; form-action 'none'`, "Cache-Control": "no-store" });
    }

    if (route === "POST /api/login") {
      const wait = loginLimit.check(ip);
      if (wait) { store.audit("?", "?", "login", "rate-limited"); return send(res, 429, { error: "too many attempts" }, { "Retry-After": String(wait) }); }
      const { username, password } = await json(req);
      if (typeof username !== "string" || typeof password !== "string" || !USERNAME.test(username) || password.length > 200) return send(res, 400, { error: "invalid input" });
      const user = store.state.users[username];
      const ok = user && await verifyPassword(password, user.hash);
      store.audit(username, user ? user.role : "?", "login", ok ? "ok" : "denied");
      if (!ok) return send(res, 401, { error: "wrong username or password" });
      return send(res, 200, { token: signToken(config.jwtSecret, { sub: username, role: user.role }), role: user.role });
    }

    if (url.pathname.startsWith("/api/")) {
      const wait = apiLimit.check(ip);
      if (wait) return send(res, 429, { error: "too many requests" }, { "Retry-After": String(wait) });
    }

    const guard = (perm, action) => {
      const a = authorize(req, perm);
      if (a.status) { store.audit(a.claims?.sub || "?", a.claims?.role || "?", action, a.status === 403 ? "forbidden" : "unauthenticated"); send(res, a.status, { error: a.status === 403 ? "your role may not do this" : "sign in first" }); return null; }
      return a.claims;
    };

    if (route === "GET /api/blocklist") { if (!guard("blocklist:read", "blocklist.read")) return; return send(res, 200, { domains: store.domains() }); }
    if (route === "GET /api/history") { if (!guard("history:read", "history.read")) return; return send(res, 200, { history: store.history() }); }
    if (route === "POST /api/blocklist") {
      const c = guard("blocklist:write", "blocklist.add"); if (!c) return;
      const d = cleanDomain((await json(req)).domain);
      if (!d) return send(res, 400, { error: "that is not a domain name" });
      store.block(d, c.sub); reapply(); store.audit(c.sub, c.role, "blocklist.add", "ok", d);
      return send(res, 201, { domain: d });
    }
    if (req.method === "DELETE" && url.pathname.startsWith("/api/blocklist/")) {
      const c = guard("blocklist:write", "blocklist.remove"); if (!c) return;
      const d = cleanDomain(decodeURIComponent(url.pathname.slice("/api/blocklist/".length)));
      if (!d) return send(res, 400, { error: "that is not a domain name" });
      const had = store.unblock(d, c.sub); reapply(); store.audit(c.sub, c.role, "blocklist.remove", had ? "ok" : "absent", d);
      return send(res, had ? 200 : 404, { domain: d });
    }
    if (route === "GET /api/seen") { if (!guard("history:read", "seen.read")) return; return send(res, 200, { seen: store.seen() }); }
    if (route === "GET /api/audit") { if (!guard("audit:read", "audit.read")) return; return send(res, 200, { audit: store.readAudit() }); }
    if (route === "POST /api/users") {
      const c = guard("users:manage", "users.create"); if (!c) return;
      const { username, password, role } = await json(req);
      if (typeof username !== "string" || !USERNAME.test(username) || typeof password !== "string" || password.length < 8 || password.length > 200 || !ROLES.includes(role)) return send(res, 400, { error: "invalid input" });
      if (store.state.users[username]) return send(res, 409, { error: "that username is taken" });
      store.state.users[username] = { role, hash: await hashPassword(password) }; store.save();
      store.audit(c.sub, c.role, "users.create", "ok", username);
      return send(res, 201, { username, role });
    }
    return send(res, 404, { error: "not found" });
  }

  return http.createServer((req, res) => {
    handle(req, res).catch((e) => {
      if (!res.headersSent) send(res, e.status || 500, { error: e.status ? e.message : "something went wrong" });
      if (!e.status) console.error("request failed:", e.message);
    });
  });
}

/** The laptop dashboard: sign in, then see and do only what your role allows. It holds no data itself; every list comes from the API. */
const DASHBOARD = fs.readFileSync(path.join(__dirname, "dashboard.html"), "utf8");
const dashboard = (nonce) => DASHBOARD.replaceAll("{{NONCE}}", nonce);

module.exports = { createServer, PERMS };
