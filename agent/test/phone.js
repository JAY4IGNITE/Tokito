const crypto = require("crypto");
const { newIdentity, sessionKeys, sealEnvelope, openEnvelope, proof, fingerprint } = require("../src/sodium");

/** A phone that speaks the real protocol: pairs with the one-time secret, then sends signed, encrypted envelopes. */
class Phone {
  constructor(name = "Test phone") { this.me = newIdentity(); this.name = name; this.seq = 0; this.lamport = 0; this.cursor = 0; }

  async pair(base, ownerToken) {
    const post = (p, body, token) => fetch(base + p, { method: "POST", headers: { "Content-Type": "application/json", ...(token ? { Authorization: "Bearer " + token } : {}) }, body: JSON.stringify(body) });
    const start = await post("/api/pair/start", {}, ownerToken);
    if (start.status !== 201) return { status: start.status };
    const q = await start.json();
    this.laptop = { id: q.device_id, ed: q.ed25519_pubkey, x: q.x25519_pubkey };
    this.secret = q.secret;
    this.base = base;
    const res = await post("/pair", { device_id: this.me.device_id, name: this.name, ed25519_pubkey: this.me.ed_pk, x25519_pubkey: this.me.x_pk, proof: proof(q.secret, "pair", this.me.device_id, this.me.ed_pk, this.me.x_pk, q.device_id) });
    const body = await res.json();
    if (res.status === 201 && body.ack !== proof(q.secret, "ack", q.device_id, this.me.device_id)) throw new Error("laptop failed to prove it holds the secret");
    this.keys = sessionKeys({ asServer: false, myXpk: this.me.x_pk, myXsk: this.me.x_sk, peerXpk: this.laptop.x });
    return { status: res.status, body, secret: q.secret, expectFingerprint: q.fingerprint, myFingerprint: fingerprint(this.me.ed_pk, this.me.x_pk) };
  }

  item(kind, value, action = "add", over = {}) {
    return { id: crypto.randomUUID(), kind, value, action, severity: "high", source: "phone", created_at: Date.now(), lamport: ++this.lamport, origin_device: this.me.device_id, ...over };
  }
  envelope(items = [], cursor = this.cursor, over = {}) {
    return sealEnvelope({ me: this.me, tx: this.keys.tx, seq: ++this.seq, obj: { cursor, items }, ...over });
  }
  async post(env) {
    const res = await fetch(this.base + "/sync", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(env) });
    const body = await res.json();
    if (res.status !== 200) return { status: res.status, body };
    const reply = openEnvelope({ env: body, peerEdPk: this.laptop.ed, rx: this.keys.rx });
    this.cursor = reply.cursor; this.lamport = Math.max(this.lamport, ...reply.items.map((i) => i.lamport), 0);
    return { status: 200, reply };
  }
  send(items, cursor) { return this.post(this.envelope(items, cursor)); }
}
module.exports = { Phone };
