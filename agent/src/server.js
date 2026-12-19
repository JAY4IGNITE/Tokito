const http = require("http");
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
function dashboard(nonce) {
  return `<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>Tokito agent</title>
<style nonce="${nonce}">body{font:16px system-ui;margin:1rem auto;max-width:44rem;padding:0 1rem;background:#f7efe6;color:#0b1217}h1{font-size:1.4rem}h2{font-size:1.1rem;margin-top:1.6rem}
input,select,button{font:inherit;padding:.5rem .7rem;margin:.2rem .2rem .2rem 0;border-radius:8px;border:1px solid #c9b8a4}button{background:#d96b2b;color:#fff;border-color:#d96b2b;cursor:pointer}
button.x{background:#fff;color:#a4290f;border-color:#a4290f}table{width:100%;border-collapse:collapse}td,th{padding:.4rem;border-bottom:1px solid #d8c9b8;text-align:left}
#msg{min-height:1.4rem;font-weight:600}.bad{color:#a4290f}.ok{color:#116b3a}[hidden]{display:none}</style>
<h1>Tokito agent</h1><p id=msg role=status></p>
<form id=login><h2>Sign in</h2><label>User <input id=u autocomplete=username required></label><label>Password <input id=p type=password autocomplete=current-password required></label><button>Sign in</button></form>
<main id=app hidden><p>Signed in as <b id=who></b> (<span id=role></span>) <button class=x id=out type=button>Sign out</button></p>
<h2>Blocked domains</h2><form id=add><input id=dom placeholder="scam-bank.com" required><button>Block</button></form><table id=bl></table>
<h2>Sync history</h2><table id=hist></table>
<section id=auditS hidden><h2>Audit log</h2><table id=audit></table></section>
<section id=usersS hidden><h2>Add a user</h2><form id=nu><input id=nuu placeholder=username required><input id=nup type=password placeholder="password (8+)" required><select id=nur><option>owner<option>family<option>admin</select><button>Create</button></form></section></main>
<script nonce="${nonce}">
const $=(i)=>document.getElementById(i);let token="",role="";
const say=(t,ok)=>{$("msg").textContent=t||"";$("msg").className=ok?"ok":"bad"};
async function api(m,p,b){const r=await fetch(p,{method:m,headers:{"Content-Type":"application/json",...(token?{Authorization:"Bearer "+token}:{})},body:b?JSON.stringify(b):undefined});let j={};try{j=await r.json()}catch(e){}if(!r.ok)throw new Error((j.error||"error")+" ("+r.status+")");return j}
function rows(t,head,data){t.replaceChildren();const h=t.insertRow();head.forEach(x=>{const c=document.createElement("th");c.textContent=x;h.appendChild(c)});data.forEach(r=>{const tr=t.insertRow();r.forEach(x=>{const c=tr.insertCell();if(x instanceof Node)c.appendChild(x);else c.textContent=x})})}
async function refresh(){
  const bl=await api("GET","/api/blocklist");rows($("bl"),["Domain",""],bl.domains.map(d=>{const b=document.createElement("button");b.className="x";b.type="button";b.textContent="Unblock";b.onclick=async()=>{try{await api("DELETE","/api/blocklist/"+encodeURIComponent(d));say("Unblocked "+d,true);refresh()}catch(e){say(e.message)}};return [d,b]}));
  const h=await api("GET","/api/history");rows($("hist"),["When","Action","Domain","From"],h.history.map(x=>[new Date(x.ts).toLocaleString(),x.action,x.domain,x.source]));
  $("auditS").hidden=$("usersS").hidden=role!=="admin";
  if(role==="admin"){const a=await api("GET","/api/audit");rows($("audit"),["When","Who","Role","Action","Result","Target #"],a.audit.map(x=>[x.ts,x.actor,x.role,x.action,x.outcome,x.target]))}
}
$("login").onsubmit=async(e)=>{e.preventDefault();try{const r=await api("POST","/api/login",{username:$("u").value,password:$("p").value});token=r.token;role=r.role;$("p").value="";$("who").textContent=$("u").value;$("role").textContent=role;$("login").hidden=true;$("app").hidden=false;say("",true);await refresh()}catch(x){say(x.message)}};
$("add").onsubmit=async(e)=>{e.preventDefault();try{await api("POST","/api/blocklist",{domain:$("dom").value});$("dom").value="";say("Blocked.",true);refresh()}catch(x){say(x.message)}};
$("nu").onsubmit=async(e)=>{e.preventDefault();try{await api("POST","/api/users",{username:$("nuu").value,password:$("nup").value,role:$("nur").value});$("nup").value="";say("User created.",true);refresh()}catch(x){say(x.message)}};
$("out").onclick=()=>{token="";role="";$("app").hidden=true;$("login").hidden=false;say("Signed out.",true)};
</script>`;
}

module.exports = { createServer, PERMS };
