const crypto = require("crypto");
const { cleanDomain } = require("./validate");
const log = require("./log");

const URL_OR_DOMAIN = /\b(?:https?:\/\/)?(?:[a-z0-9-]+\.)+[a-z]{2,63}\b(?:\/[^\s]*)?/gi;
const PHONE = /\+?\d[\d\s().-]{7,}\d/g;
const FILE_HASH = /\b(?:[a-f0-9]{64}|[a-f0-9]{40})\b/gi;
const SHORTENERS = new Set(["bit.ly", "tinyurl.com", "t.co", "goo.gl", "is.gd", "cutt.ly", "rb.gy"]);

const hmac = (pepper, kind, value) => crypto.createHmac("sha256", pepper).update(`${kind}:${value}`).digest("hex");

/**
 * Reads a message once and returns only what may be kept: HMAC'd indicators and a verdict.
 * The text is a local variable here and goes out of scope on return; nothing below stores or logs it.
 */
function scanMessage({ text, sender }, { pepper, isBlocked, isSignature }) {
  const found = [];
  const add = (kind, norm) => { if (norm && !found.some((f) => f.kind === kind && f.norm === norm)) found.push({ kind, norm }); };
  for (const m of text.match(FILE_HASH) || []) add("file_hash", m.toLowerCase());
  for (const m of text.match(PHONE) || []) { const d = m.replace(/\D/g, ""); if (d.length >= 8 && d.length <= 15) add("phone", d); }
  for (const m of text.match(URL_OR_DOMAIN) || []) add("domain", cleanDomain(m));
  if (sender) add("sender", sender.trim().toLowerCase());

  let score = 0;
  for (const f of found) {
    if (f.kind === "file_hash" && isSignature(f.norm)) { score = 0.95; log.warn("signature hit", { kind: "file_hash" }); }
    if (f.kind === "domain") {
      if (isBlocked(f.norm)) score = Math.max(score, 0.95);
      else if (SHORTENERS.has(f.norm) || f.norm.includes("xn--")) score = Math.max(score, 0.5);
    }
  }
  return { verdict: score >= 0.9 ? "malicious" : score >= 0.5 ? "suspicious" : "clean", score, indicators: found.map((f) => ({ kind: f.kind, h: hmac(pepper, f.kind, f.norm) })) };
}
module.exports = { scanMessage, hmac };
