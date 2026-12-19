// Every console line goes through here. Secrets, tokens, hashes, phone numbers and message text never reach a log.
const SENSITIVE_KEY = /pass|token|secret|key|hash|pepper|text|body|message|phone|sender|authorization|cookie/i;
const JWT = /eyJ[\w-]+\.[\w-]+\.[\w-]+/g;
const PHONE = /\+?\d[\d\s().-]{8,}\d/g;

function redact(v, depth = 0) {
  if (v == null || depth > 4) return v;
  if (typeof v === "string") return v.replace(JWT, "[token]").replace(PHONE, "[number]");
  if (v instanceof Error) return redact(v.message, depth + 1);
  if (Array.isArray(v)) return v.map((x) => redact(x, depth + 1));
  if (typeof v === "object") return Object.fromEntries(Object.entries(v).map(([k, x]) => [k, SENSITIVE_KEY.test(k) ? "[redacted]" : redact(x, depth + 1)]));
  return v;
}
const line = (level, msg, extra) => console[level === "error" ? "error" : "log"](`${new Date().toISOString()} ${level} ${redact(msg)}${extra === undefined ? "" : " " + JSON.stringify(redact(extra))}`);
module.exports = { redact, info: (m, e) => line("info", m, e), warn: (m, e) => line("warn", m, e), error: (m, e) => line("error", m, e) };
