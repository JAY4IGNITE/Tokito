const crypto = require("crypto");

const sha256 = (s) => crypto.createHash("sha256").update(String(s)).digest("hex");

const bcrypt = require("bcryptjs");
const COST = 12; // OWASP floor for bcrypt; never lower it, even in tests
// A fixed hash to compare against when the user doesn't exist, so a wrong name costs as much time as a wrong password.
const DUMMY = bcrypt.hashSync("tokito-dummy-password", COST);

const hashPassword = (password) => bcrypt.hash(password, COST);
async function verifyPassword(password, stored) {
  const real = typeof stored === "string" && stored.startsWith("$2");
  const ok = await bcrypt.compare(password, real ? stored : DUMMY);
  return real && ok;
}

const b64u = (b) => Buffer.from(b).toString("base64url");
const HEADER = b64u(JSON.stringify({ alg: "HS256", typ: "JWT" }));
const mac = (secret, data) => crypto.createHmac("sha256", secret).update(data).digest("base64url");

/** Standard HS256 JWT. */
function signToken(secret, payload, ttlSeconds = 900) {
  const body = b64u(JSON.stringify({ ...payload, exp: Math.floor(Date.now() / 1000) + ttlSeconds }));
  return `${HEADER}.${body}.${mac(secret, `${HEADER}.${body}`)}`;
}

/** The claims, or null for anything forged, malformed or expired. Never throws. */
function verifyToken(secret, token) {
  try {
    const [h, body, sig] = String(token).split(".");
    if (h !== HEADER || !body || !sig) return null;
    const want = mac(secret, `${h}.${body}`);
    if (sig.length !== want.length || !crypto.timingSafeEqual(Buffer.from(sig), Buffer.from(want))) return null;
    const payload = JSON.parse(Buffer.from(body, "base64url").toString("utf8"));
    return payload && payload.exp > Date.now() / 1000 ? payload : null;
  } catch { return null; }
}

module.exports = { hashPassword, verifyPassword, signToken, verifyToken };
