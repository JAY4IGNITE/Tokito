const sodium = require("libsodium-wrappers");
const crypto = require("crypto");

const ready = sodium.ready;
const b64 = (u8) => Buffer.from(u8).toString("base64");
const unb64 = (s) => new Uint8Array(Buffer.from(String(s), "base64"));
const KEY_B64 = /^[A-Za-z0-9+/]{43}=$/; // 32 bytes

/** Long-term identity: Ed25519 to sign, X25519 to agree session keys. */
function newIdentity() {
  const sign = sodium.crypto_sign_keypair(), kx = sodium.crypto_kx_keypair();
  return { device_id: crypto.randomBytes(8).toString("hex"), ed_pk: b64(sign.publicKey), ed_sk: b64(sign.privateKey), x_pk: b64(kx.publicKey), x_sk: b64(kx.privateKey), seq: 0 };
}

/** Short code both screens show so a person can compare them: 12 hex characters in groups of four. */
function fingerprint(edPk, xPk) {
  const h = crypto.createHash("sha256").update(unb64(edPk)).update(unb64(xPk)).digest("hex").slice(0, 12).toUpperCase();
  return h.match(/.{4}/g).join("-");
}

// shortcut: static-static key agreement, so no forward secrecy; add an ephemeral crypto_kx per connection if that is ever needed.
/** The laptop is the kx server, the phone the client; each side's tx key is the other's rx key. */
function sessionKeys({ asServer, myXpk, myXsk, peerXpk }) {
  const f = asServer ? sodium.crypto_kx_server_session_keys : sodium.crypto_kx_client_session_keys;
  const k = f(unb64(myXpk), unb64(myXsk), unb64(peerXpk));
  return { rx: k.sharedRx, tx: k.sharedTx };
}

const signInput = (e) => `${e.v}|${e.sender_id}|${e.seq}|${e.ts}|${e.nonce}|${e.ciphertext}`;

/** {v, sender_id, seq, ts, nonce, ciphertext, sig}: XChaCha20-Poly1305 over the JSON, header bound as AAD, Ed25519 over the lot. */
function sealEnvelope({ me, tx, seq, obj, ts = Date.now() }) {
  const nonce = sodium.randombytes_buf(sodium.crypto_aead_xchacha20poly1305_ietf_NPUBBYTES);
  const e = { v: 2, sender_id: me.device_id, seq, ts, nonce: b64(nonce) };
  const ct = sodium.crypto_aead_xchacha20poly1305_ietf_encrypt(JSON.stringify(obj), `${e.v}|${e.sender_id}|${seq}|${ts}`, null, nonce, tx);
  e.ciphertext = b64(ct);
  e.sig = b64(sodium.crypto_sign_detached(signInput(e), unb64(me.ed_sk)));
  return e;
}

const fail = (reason) => Object.assign(new Error(reason), { reason });

/** The decrypted object, or throws an Error whose .reason is bad-envelope | bad-signature | stale | tampered. Replay (seq) is the caller's check. */
function openEnvelope({ env, peerEdPk, rx, now = Date.now(), maxSkewMs = 60_000 }) {
  if (!env || env.v !== 2 || !Number.isSafeInteger(env.seq) || !Number.isFinite(env.ts) || ["sender_id", "nonce", "ciphertext", "sig"].some((k) => typeof env[k] !== "string")) throw fail("bad-envelope");
  let ok = false;
  try { ok = sodium.crypto_sign_verify_detached(unb64(env.sig), signInput(env), unb64(peerEdPk)); } catch { /* malformed signature */ }
  if (!ok) throw fail("bad-signature");
  if (Math.abs(now - env.ts) > maxSkewMs) throw fail("stale");
  try {
    const pt = sodium.crypto_aead_xchacha20poly1305_ietf_decrypt(null, unb64(env.ciphertext), `${env.v}|${env.sender_id}|${env.seq}|${env.ts}`, unb64(env.nonce), rx);
    return JSON.parse(Buffer.from(pt).toString("utf8"));
  } catch { throw fail("tampered"); }
}

/** Proofs that the phone held the one-time pairing secret (and the laptop too), without sending it. */
const proof = (secretB64, ...parts) => crypto.createHmac("sha256", Buffer.from(secretB64, "base64")).update(parts.join("|")).digest("hex");

module.exports = { ready, sodium, b64, unb64, KEY_B64, newIdentity, fingerprint, sessionKeys, sealEnvelope, openEnvelope, proof };
