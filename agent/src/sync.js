const crypto = require("crypto");
const { sealEnvelope, openEnvelope, sessionKeys, proof, fingerprint } = require("./sodium");
const { cleanItem, schemas, parse } = require("./validate");
const { can } = require("./permissions");
const { applyBlocklist, flushDns } = require("./blocker");
const log = require("./log");

/** Pairing and encrypted threat sync. Everything on the wire after pairing is a signed, encrypted envelope. */
function createSync({ store, config, now = Date.now }) {
  const backup = require("path").join(config.dataDir, "hosts.bak");

  /** Writes the hosts file and flushes DNS. `{ok, reason}`; a failure never throws into the caller. */
  async function enforce() {
    try { applyBlocklist(config.hostsFile, store.domains(), backup); } catch (e) { log.error("enforce failed", { reason: e.message }); return { ok: false, reason: e.message }; }
    if (config.realHosts) await flushDns();
    return { ok: true };
  }

  const sessionFor = (peer) => sessionKeys({ asServer: true, myXpk: store.me.x_pk, myXsk: store.me.x_sk, peerXpk: peer.x_pk });

  /** The QR payload. The secret is one-use and dies after 120 seconds. */
  function pairStart(user, hosts) {
    const secret = crypto.randomBytes(32).toString("base64");
    store.pairing = { secret, exp: now() + config.pairTtlMs, owner: user.sub, group: user.group };
    return { v: 2, device_id: store.me.device_id, name: config.deviceName, ed25519_pubkey: store.me.ed_pk, x25519_pubkey: store.me.x_pk, hosts, port: config.port, secret, expires_at: store.pairing.exp, fingerprint: store.fingerprint };
  }

  /** The phone proves it holds the secret; we store its keys as a trusted peer. `{ok, ...}` or `{ok:false}` (the reason goes to the audit log only). */
  function pairComplete(body, ctx) {
    const b = parse(schemas.pair, body);
    const p = store.pairing;
    const want = p && p.exp > now() ? proof(p.secret, "pair", b.device_id, b.ed25519_pubkey, b.x25519_pubkey, store.me.device_id) : null;
    const good = want && want.length === b.proof.length && crypto.timingSafeEqual(Buffer.from(want), Buffer.from(b.proof));
    store.audit({ ...ctx, actor: p ? p.owner : "?", role: "device_owner", action: "device.pair", type: "device", resource: b.device_id, outcome: good ? "success" : "denied" });
    if (!good) return { ok: false };
    store.pairing = null; // one time
    store.lastPairPayload = null;
    store.state.peers[b.device_id] = { name: b.name, ed_pk: b.ed25519_pubkey, x_pk: b.x25519_pubkey, role: "device_owner", owner: p.owner, group: p.group, since: now(), last_seq: 0 };
    store.save();
    return { ok: true, ack: proof(p.secret, "ack", store.me.device_id, b.device_id), fingerprint: store.fingerprint, peer_fingerprint: fingerprint(b.ed25519_pubkey, b.x25519_pubkey) };
  }

  function unpair(id, group, ctx, actor) {
    const peer = store.state.peers[id];
    if (!peer || peer.group !== group) return false; // ownership: only your own devices
    delete store.state.peers[id]; store.save();
    store.audit({ ...ctx, actor, role: "device_owner", action: "device.unpair", type: "device", resource: id, outcome: "success" });
    return true;
  }

  /** One encrypted request from a paired phone. Returns the sealed reply, or throws {reject} for anything refused (the HTTP layer answers a bare 400). */
  async function handle(env, ctx) {
    const receivedAt = now();
    const refuse = (reason, peer) => {
      store.audit({ ...ctx, actor: peer ? peer.name : "?", role: "device_owner", action: "sync.reject", type: "sync", resource: reason, outcome: "denied" });
      store.addHistory({ direction: "in", peer_name: peer ? peer.name : "unknown", kind: "", value: "", action: "", status: "rejected", latency_ms: 0, reason });
      store.save();
      throw Object.assign(new Error(reason), { reject: reason });
    };
    const peer = store.state.peers[env && env.sender_id];
    if (!peer) return refuse("unknown peer");
    let msg;
    try { msg = openEnvelope({ env, peerEdPk: peer.ed_pk, rx: sessionFor(peer).rx, now: receivedAt, maxSkewMs: config.maxSkewMs }); }
    catch (e) { return refuse(e.reason === "bad-signature" ? "bad signature" : e.reason === "stale" ? "stale timestamp" : e.reason === "bad-envelope" ? "malformed envelope" : "tampered message", peer); }
    if (env.seq <= peer.last_seq) return refuse("replayed message", peer);
    peer.last_seq = env.seq; // only after the signature and the decryption passed, so a forger can't push it forward
    const m = schemas.sync.safeParse(msg);
    if (!m.success) return refuse("invalid sync message", peer);

    const mayPush = can(peer.role, "sync:push");
    const results = [], pending = []; let changed = false;
    for (const raw of m.data.items) {
      const item = mayPush ? cleanItem(raw) : null;
      if (!item) {
        const reason = mayPush ? "invalid item" : "this device may not push blocks";
        store.addHistory({ direction: "in", peer_name: peer.name, kind: String((raw && raw.kind) || "").slice(0, 12), value: "", action: "", status: "rejected", latency_ms: 0, reason, received_at: receivedAt });
        store.audit({ ...ctx, actor: peer.name, role: peer.role, action: "sync.reject", type: "threat", resource: reason, outcome: "denied" });
        results.push({ id: String((raw && raw.id) || "").slice(0, 40), status: "rejected", reason });
        continue;
      }
      const r = store.merge(item);
      changed = changed || r.changed;
      const res = { id: item.id, status: r.status, reason: r.reason };
      results.push(res); pending.push({ item, r, res });
    }
    let enforced = { ok: true }, enforcedAt = 0;
    if (changed) { enforced = await enforce(); enforcedAt = now(); }
    for (const { item, r, res } of pending) {
      const failed = r.changed && !enforced.ok;
      if (failed) { res.status = "failed"; res.reason = enforced.reason; }
      store.addHistory({
        direction: "in", peer_name: peer.name, kind: item.kind, value: item.value, action: item.action, status: failed ? "failed" : r.status, reason: failed ? enforced.reason : r.reason,
        created_at: item.created_at, received_at: receivedAt, enforced_at: r.changed && !failed ? enforcedAt : 0, latency_ms: r.changed ? enforcedAt - receivedAt : 0
      });
      store.audit({ ...ctx, actor: peer.name, role: peer.role, action: r.status === "applied" && !failed ? "sync.accept" : "sync.reject", type: "threat", resource: item.value, outcome: r.status === "applied" && !failed ? "success" : "denied" });
    }
    const reply = { cursor: store.state.head, items: store.since(m.data.cursor, env.sender_id), results, now: now() };
    for (const it of reply.items) store.addHistory({ direction: "out", peer_name: peer.name, kind: it.kind, value: it.value, action: it.action, status: "applied", latency_ms: Math.max(0, now() - it.created_at), reason: "", created_at: it.created_at });
    const seq = ++store.me.seq; store.save();
    return sealEnvelope({ me: store.me, tx: sessionFor(peer).tx, seq, obj: reply });
  }

  return { pairStart, pairComplete, unpair, handle, enforce };
}
module.exports = { createSync };
