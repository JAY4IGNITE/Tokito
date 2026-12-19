const http = require("http");
const crypto = require("crypto");
const { open, seal, hashPassword, verifyPassword, signToken, verifyToken } = require("./crypto");
const { RateLimiter } = require("./ratelimit");
const { cleanDomain, schemas, parse } = require("./validate");
const { can } = require("./permissions");
const { applyBlocklist } = require("./blocker");
const { scanMessage } = require("./indicators");
const log = require("./log");

const sha = (s) => crypto.createHash("sha256").update(s).digest("hex");
const RETURN_FIELDS = (u, name) => ({ username: name, role: u.role }); // allow-list: never the hash

function createServer({ store, config, now = Date.now }) {
  const L = config.limits;
  const loginLimit = new RateLimiter(L.login, 60_000, now);
  const writeLimit = new RateLimiter(L.write, 60_000, now);
  const readLimit = new RateLimiter(L.read, 60_000, now);
  const syncLimit = new RateLimiter(L.sync, 60_000, now);
  const seen = new Map(); // nonce -> ts, to refuse a replayed sync request

  const reapply = () => { try { applyBlocklist(config.hostsFile, store.domains()); return true; } catch (e) { log.error("hosts update failed", { code: e.code || e.message }); return false; } };

  const send = (res, code, body, headers = {}) => {
    const out = typeof body === "string" || code < 400 ? body : { ...body, request_id: res.rid };
    const data = typeof out === "string" ? out : JSON.stringify(out);
    res.writeHead(code, { "Content-Type": typeof out === "string" ? "text/html; charset=utf-8" : "application/json", "Content-Length": Buffer.byteLength(data), "X-Content-Type-Options": "nosniff", "X-Request-Id": res.rid, ...headers });
    res.end(data);
  };

  const readBody = (req) => new Promise((resolve, reject) => {
    let size = 0; const chunks = [];
    req.on("data", (c) => { size += c.length; if (size > 64 * 1024) { reject(Object.assign(new Error("body too large"), { status: 413 })); req.destroy(); } else chunks.push(c); });
    req.on("end", () => resolve(Buffer.concat(chunks).toString("utf8")));
    req.on("error", reject);
  });

  const json = async (req) => {
    const raw = await readBody(req);
    try { const v = JSON.parse(raw || "{}"); if (v && typeof v === "object" && !Array.isArray(v)) return v; } catch { /* falls through */ }
    throw Object.assign(new Error("invalid json"), { status: 400 });
  };

  async function syncHandler(req, res, ctx) {
    const body = await json(req);
    const rej = (reason) => { store.audit({ ...ctx, actor: "device", role: "device_owner", action: "sync.accept", type: "sync", outcome: "denied" }); return send(res, 400, { error: "bad request" }); };
    if (body.pairId !== store.pairId || typeof body.data !== "string") return rej();
    let msg;
    try { msg = open(store.key, body.data, store.pairId); } catch { return rej(); }
    const t = now();
    if (typeof msg.nonce !== "string" || Math.abs(t - Number(msg.ts)) > 60_000 || seen.has(msg.nonce)) return rej();
    seen.set(msg.nonce, t);
    for (const [n, ts] of seen) if (t - ts > 120_000) seen.delete(n);

    let changed = false;
    for (const raw of Array.isArray(msg.block) ? msg.block.slice(0, 200) : []) { const d = cleanDomain(raw); if (d) changed = store.block(d, "phone") || changed; }
    for (const raw of Array.isArray(msg.unblock) ? msg.unblock.slice(0, 200) : []) { const d = cleanDomain(raw); if (d) changed = store.unblock(d, "phone") || changed; }
    if (changed) { reapply(); store.audit({ ...ctx, actor: "device", role: "device_owner", action: "sync.accept", type: "sync", outcome: "success" }); }
    return send(res, 200, { data: seal(store.key, { ts: t, blocklist: store.domains(), history: store.history(50) }, store.pairId) });
  }

  // Each route: [method, path pattern, permission or null, rate class, handler(ctx)]. Permission and limits are applied once, in handle().
  const routes = [
    ["GET", /^\/api\/blocklist$/, "blocklist:read", "read", (c) => c.send(200, { domains: store.domains() })],
    ["GET", /^\/api\/history$/, "history:read", "read", (c) => c.send(200, { history: store.history() })],
    ["POST", /^\/api\/blocklist$/, "blocklist:write", "write", async (c) => {
      const { domain } = parse(schemas.addBlock, await json(c.req));
      store.block(domain, c.user.sub); reapply();
      c.done("blocklist.add", "domain", domain);
      c.send(201, { domain });
    }],
    ["DELETE", /^\/api\/blocklist\/(.+)$/, "blocklist:write", "write", (c, m) => {
      const domain = cleanDomain(decodeURIComponent(m[1]));
      if (!domain) throw Object.assign(new Error("invalid input: domain"), { status: 422 });
      const had = store.unblock(domain, c.user.sub); reapply();
      c.done("blocklist.remove", "domain", domain, had ? "success" : "error");
      c.send(had ? 200 : 404, had ? { domain } : { error: "not blocked" });
    }],

    // Threat log: hashed indicators only. Family sees their owner's group; admin sees counts and times, never indicators.
    ["POST", /^\/api\/scan$/, "threats:write", "write", async (c) => {
      const { text, sender, source_device } = parse(schemas.scan, await json(c.req));
      const r = scanMessage({ text, sender }, { pepper: config.pepper, isBlocked: (d) => store.state.blocklist[d] });
      const entry = { id: crypto.randomUUID(), ts: Date.now(), group: c.user.group, source_device, verdict: r.verdict, score: r.score, indicators: r.indicators };
      store.state.threats.push(entry); if (store.state.threats.length > 2000) store.state.threats.shift(); store.save();
      c.done("threat.scan", "threat", entry.id);
      c.send(201, { id: entry.id, verdict: r.verdict, score: r.score, indicators: r.indicators.length });
    }],
    ["GET", /^\/api\/threats$/, "threats:read", "read", (c) => {
      const rows = store.state.threats.filter((t) => c.user.role === "admin" || t.group === c.user.group).slice(-100).reverse();
      c.send(200, { threats: rows.map((t) => (c.user.role === "admin" ? { id: t.id, ts: t.ts, verdict: t.verdict, indicators: t.indicators.length } : t)) });
    }],
    ["GET", /^\/api\/threats\/export$/, "threats:export", "read", (c) => {
      const rows = store.state.threats.filter((t) => c.user.role === "admin" || t.group === c.user.group);
      c.done("threat.export", "threat", String(rows.length));
      c.send(200, { threats: rows.map((t) => (c.user.role === "admin" ? { id: t.id, ts: t.ts, verdict: t.verdict, score: t.score } : t)) });
    }],
    ["DELETE", /^\/api\/threats$/, "threats:delete", "write", (c) => {
      const before = store.state.threats.length;
      store.state.threats = store.state.threats.filter((t) => c.user.role !== "admin" && t.group !== c.user.group);
      store.save();
      c.done("threat.delete", "threat", String(before - store.state.threats.length));
      c.send(200, { deleted: before - store.state.threats.length });
    }],

    ["POST", /^\/api\/family$/, "family:manage", "write", async (c) => {
      const { username, password } = parse(schemas.family, await json(c.req));
      if (store.state.users[username]) throw Object.assign(new Error("that username is taken"), { status: 409 });
      store.state.users[username] = { role: "family_member", group: c.user.group, hash: await hashPassword(password) }; store.save();
      c.done("family.invite", "user", username);
      c.send(201, { username, role: "family_member" });
    }],
    ["DELETE", /^\/api\/family\/(.+)$/, "family:manage", "write", (c, m) => {
      const name = parse(schemas.name, m[1]);
      const u = store.state.users[name];
      if (!u || u.role !== "family_member" || u.group !== c.user.group) return c.send(404, { error: "not found" }); // ownership: only your own group
      delete store.state.users[name]; store.save();
      c.done("family.remove", "user", name);
      c.send(200, { username: name });
    }],

    ["GET", /^\/api\/users$/, "users:manage", "read", (c) => c.send(200, { users: Object.entries(store.state.users).map(([n, u]) => RETURN_FIELDS(u, n)) })],
    ["POST", /^\/api\/users$/, "users:manage", "write", async (c) => {
      const { username, password, role } = parse(schemas.newUser, await json(c.req));
      if (store.state.users[username]) throw Object.assign(new Error("that username is taken"), { status: 409 });
      store.state.users[username] = { role, group: username, hash: await hashPassword(password) }; store.save();
      c.done("user.create", "user", username);
      c.send(201, { username, role });
    }],
    ["PATCH", /^\/api\/users\/([^/]+)$/, "users:manage", "write", async (c, m) => {
      const name = parse(schemas.name, m[1]); const { role } = parse(schemas.setRole, await json(c.req));
      if (!store.state.users[name]) return c.send(404, { error: "not found" });
      store.state.users[name].role = role; store.save();
      c.done("user.role_change", "user", name);
      c.send(200, { username: name, role });
    }],
    ["DELETE", /^\/api\/users\/([^/]+)$/, "users:manage", "write", (c, m) => {
      const name = parse(schemas.name, m[1]);
      if (!store.state.users[name]) return c.send(404, { error: "not found" });
      if (name === c.user.sub) throw Object.assign(new Error("you cannot delete yourself"), { status: 409 });
      delete store.state.users[name]; store.save();
      c.done("user.delete", "user", name);
      c.send(200, { username: name });
    }],

    ["GET", /^\/api\/audit$/, "audit:read", "read", (c) => {
      const q = parse(schemas.auditQuery, Object.fromEntries(c.url.searchParams));
      if (c.user.role !== "admin") q.actor = c.user.sub; // an owner sees only their own actions
      c.send(200, store.auditLog.query(q));
    }]
  ];

  async function login(req, res, ctx) {
    const { username, password } = parse(schemas.login, await json(req));
    const wait = loginLimit.check(`${ctx.ip}|${username}`);
    if (wait) { store.audit({ ...ctx, actor: username, action: "login", type: "session", outcome: "denied" }); return send(res, 429, { error: "too many attempts" }, { "Retry-After": String(wait) }); }
    const user = store.state.users[username];
    const ok = await verifyPassword(password, user && user.hash);
    store.audit({ ...ctx, actor: username, role: user ? user.role : "?", action: "login", type: "session", outcome: ok ? "success" : "denied" });
    if (!ok) return send(res, 401, { error: "wrong username or password" });
    return send(res, 200, issue(username, user));
  }

  function issue(username, user) {
    const refresh = crypto.randomBytes(32).toString("base64url");
    store.state.refresh[sha(refresh)] = { sub: username, exp: Date.now() + 7 * 864e5 }; store.save();
    return { access_token: signToken(config.jwtSecret, { sub: username, role: user.role, group: user.group || username }, 900), refresh_token: refresh, expires_in: 900, role: user.role };
  }

  async function refresh(req, res, ctx) {
    const { refresh_token } = parse(schemas.refresh, await json(req));
    const key = sha(refresh_token), rec = store.state.refresh[key];
    delete store.state.refresh[key]; // single use: a stolen token that was already spent gets nothing
    const user = rec && rec.exp > now() && store.state.users[rec.sub];
    store.audit({ ...ctx, actor: rec ? rec.sub : "?", role: user ? user.role : "?", action: "token.refresh", type: "session", outcome: user ? "success" : "denied" });
    if (!user) { store.save(); return send(res, 401, { error: "sign in again" }); }
    return send(res, 200, issue(rec.sub, user));
  }

  async function handle(req, res) {
    const url = new URL(req.url, "http://x");
    const ip = req.socket.remoteAddress || "?";
    const ctx = { ip, rid: res.rid };
    const route = `${req.method} ${url.pathname}`;

    if (route === "GET /health") return send(res, 200, { ok: true });
    if (route === "GET /") { // the history page is for the person at the laptop, not the network
      if (!["127.0.0.1", "::1", "::ffff:127.0.0.1"].includes(ip)) return send(res, 403, { error: "forbidden" });
      return send(res, 200, dashboard(store));
    }
    if (route === "POST /sync") {
      const wait = syncLimit.check(ip);
      if (wait) { store.audit({ ...ctx, actor: "device", action: "sync.accept", type: "sync", outcome: "denied" }); return send(res, 429, { error: "too many requests" }, { "Retry-After": String(wait) }); }
      return syncHandler(req, res, ctx);
    }
    if (route === "POST /api/login") return login(req, res, ctx);
    if (route === "POST /api/refresh") return refresh(req, res, ctx);
    if (route === "POST /api/logout") {
      const { refresh_token } = parse(schemas.refresh, await json(req));
      delete store.state.refresh[sha(refresh_token)]; store.save();
      return send(res, 200, { ok: true });
    }

    const r = routes.find(([method, re]) => method === req.method && re.test(url.pathname));
    if (!r) return send(res, 404, { error: "not found" });
    const [, re, perm, cls, fn] = r;

    const limiter = cls === "write" ? writeLimit : readLimit;
    const h = req.headers.authorization || "";
    const claims = h.startsWith("Bearer ") ? verifyToken(config.jwtSecret, h.slice(7)) : null;
    const wait = limiter.check(`${ip}|${claims ? claims.sub : ""}`);
    const who = { ...ctx, actor: claims ? claims.sub : "?", role: claims ? claims.role : "?" };
    if (wait) { store.audit({ ...who, action: "rate_limit", type: "route", resource: url.pathname.split("/")[2] || "", outcome: "denied" }); return send(res, 429, { error: "too many requests" }, { "Retry-After": String(wait) }); }
    if (!claims) { store.audit({ ...who, action: "auth", type: "route", resource: url.pathname.split("/")[2] || "", outcome: "denied" }); return send(res, 401, { error: "sign in first" }); }
    const user = store.state.users[claims.sub];
    if (!user || user.role !== claims.role) return send(res, 401, { error: "sign in first" }); // deleted user, or role changed since the token was issued
    if (!can(claims.role, perm)) { store.audit({ ...who, action: perm, type: "route", outcome: "denied" }); return send(res, 403, { error: "forbidden" }); }

    const c = {
      req, url, user: claims,
      send: (code, body) => send(res, code, body),
      done: (action, type, resource, outcome = "success") => store.audit({ ...who, action, type, resource, outcome })
    };
    return fn(c, url.pathname.match(re));
  }

  return http.createServer((req, res) => {
    res.rid = crypto.randomUUID();
    handle(req, res).catch((e) => {
      const status = e.status || 500;
      if (!res.headersSent) send(res, status, { error: e.status ? e.message : "something went wrong" });
      if (!e.status) { log.error("request failed", { request_id: res.rid, error: e.message }); store.audit({ rid: res.rid, action: "error", type: "route", outcome: "error" }); }
    });
  });
}

function dashboard(store) {
  const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
  const rows = store.history(50).map((h) => `<tr><td>${esc(new Date(h.ts).toLocaleString())}</td><td>${esc(h.action)}</td><td>${esc(h.domain)}</td><td>${esc(h.source)}</td></tr>`).join("");
  return `<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>Tokito agent</title>
<style>body{font:16px system-ui;margin:1rem auto;max-width:42rem;padding:0 1rem;background:#f7efe6;color:#0b1217}h1{font-size:1.4rem}table{width:100%;border-collapse:collapse}td,th{padding:.4rem;border-bottom:1px solid #d8c9b8;text-align:left}</style>
<h1>Tokito agent</h1><p>${store.domains().length} blocked domains · sync history</p>
<table><tr><th>When</th><th>Action</th><th>Domain</th><th>From</th></tr>${rows || "<tr><td colspan=4>Nothing synced yet.</td></tr>"}</table>`;
}

module.exports = { createServer };
