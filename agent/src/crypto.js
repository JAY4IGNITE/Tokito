const crypto = require("crypto");

/** AES-256-GCM envelope: base64(nonce(12) || ciphertext || tag(16)). `aad` binds it to the pairing. */
function seal(key, obj, aad) {
  const nonce = crypto.randomBytes(12);
  const c = crypto.createCipheriv("aes-256-gcm", key, nonce);
  c.setAAD(Buffer.from(aad));
  const ct = Buffer.concat([c.update(JSON.stringify(obj), "utf8"), c.final()]);
  return Buffer.concat([nonce, ct, c.getAuthTag()]).toString("base64");
}

function open(key, envelope, aad) {
  const raw = Buffer.from(String(envelope), "base64");
  if (raw.length < 12 + 16 + 2) throw new Error("short envelope");
  const d = crypto.createDecipheriv("aes-256-gcm", key, raw.subarray(0, 12));
  d.setAAD(Buffer.from(aad));
  d.setAuthTag(raw.subarray(raw.length - 16));
  const pt = Buffer.concat([d.update(raw.subarray(12, raw.length - 16)), d.final()]);
  return JSON.parse(pt.toString("utf8"));
}

const sha256 = (s) => crypto.createHash("sha256").update(String(s)).digest("hex");

async function hashPassword(password) {
  const salt = crypto.randomBytes(16);
  const dk = await new Promise((res, rej) => crypto.scrypt(password, salt, 32, { N: 16384 }, (e, k) => (e ? rej(e) : res(k))));
  return `scrypt$${salt.toString("hex")}$${dk.toString("hex")}`;
}

async function verifyPassword(password, stored) {
  const [alg, saltHex, hashHex] = String(stored).split("$");
  if (alg !== "scrypt") return false;
  const dk = await new Promise((res, rej) => crypto.scrypt(password, Buffer.from(saltHex, "hex"), 32, { N: 16384 }, (e, k) => (e ? rej(e) : res(k))));
  return crypto.timingSafeEqual(dk, Buffer.from(hashHex, "hex"));
}

const b64u = (b) => Buffer.from(b).toString("base64url");

function signToken(secret, payload, ttlSeconds = 3600) {
  const body = b64u(JSON.stringify({ ...payload, exp: Math.floor(Date.now() / 1000) + ttlSeconds }));
  const sig = crypto.createHmac("sha256", secret).update(body).digest("base64url");
  return `${body}.${sig}`;
}

function verifyToken(secret, token) {
  const [body, sig] = String(token).split(".");
  if (!body || !sig) return null;
  const want = crypto.createHmac("sha256", secret).update(body).digest("base64url");
  if (sig.length !== want.length || !crypto.timingSafeEqual(Buffer.from(sig), Buffer.from(want))) return null;
  const payload = JSON.parse(Buffer.from(body, "base64url").toString("utf8"));
  return payload.exp > Date.now() / 1000 ? payload : null;
}

module.exports = { seal, open, sha256, hashPassword, verifyPassword, signToken, verifyToken };
