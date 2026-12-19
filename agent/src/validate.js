const { z } = require("zod");
const { KEY_B64 } = require("./sodium");

const DOMAIN = /^(?=.{1,253}$)(?!-)([a-z0-9-]{1,63}(?<!-)\.)+[a-z]{2,63}$/;
const NEVER_BLOCK = new Set(["localhost", "localhost.localdomain"]);
const IPV4 = /^\d{1,3}(\.\d{1,3}){3}$/;

/** Clean lower-case punycode domain, or null when it isn't a plain domain name (IPs, wildcards, junk are refused). */
function cleanDomain(input) {
  if (typeof input !== "string" || input.length > 2048) return null;
  let d = input.trim().toLowerCase().replace(/^https?:\/\//, "").split(/[/?#]/)[0].replace(/\.$/, "");
  if (d.includes("@") || d.includes(":") || d.includes("*")) return null;
  if (d.startsWith("www.")) d = d.slice(4);
  try { d = new URL("http://" + d).hostname; } catch { return null; } // punycode
  return !IPV4.test(d) && DOMAIN.test(d) && !NEVER_BLOCK.has(d) ? d : null;
}

const ROLES = ["device_owner", "family_member", "admin"];
const USERNAME = /^[a-z0-9_.-]{3,32}$/;

const username = z.string().regex(USERNAME);
const password = z.string().min(8).max(72); // bcrypt ignores everything past 72 bytes
const domain = z.string().max(2048).transform((v, ctx) => cleanDomain(v) ?? (ctx.addIssue({ code: "custom", message: "not a domain" }), z.NEVER));

const schemas = {
  login: z.strictObject({ username, password: z.string().min(1).max(72) }),
  refresh: z.strictObject({ refresh_token: z.string().min(20).max(200) }),
  addBlock: z.strictObject({ domain }),
  family: z.strictObject({ username, password }),
  newUser: z.strictObject({ username, password, role: z.enum(ROLES) }),
  setRole: z.strictObject({ role: z.enum(ROLES) }),
  scan: z.strictObject({
    text: z.string().min(1).max(20000),
    sender: z.string().max(200).optional(),
    source_device: z.string().regex(/^[a-zA-Z0-9_. -]{1,40}$/).default("phone")
  }),
  addSignature: z.strictObject({ hash: z.string().regex(/^[a-fA-F0-9]{64}$/).transform((h) => h.toLowerCase()) }),
  name: username,
  pair: z.strictObject({ device_id: z.string().regex(/^[0-9a-f]{16}$/), name: z.string().min(1).max(40), ed25519_pubkey: z.string().regex(KEY_B64), x25519_pubkey: z.string().regex(KEY_B64), proof: z.string().regex(/^[0-9a-f]{64}$/) }),
  peerId: z.string().regex(/^[0-9a-f]{16}$/),
  item: z.strictObject({
    id: z.uuid(), kind: z.enum(["domain", "signature"]), value: z.string().min(1).max(253), action: z.enum(["add", "remove"]),
    severity: z.enum(["low", "medium", "high"]), source: z.string().max(40), created_at: z.number().int().positive(),
    lamport: z.number().int().min(0).max(2 ** 40), origin_device: z.string().regex(/^[0-9a-f]{16}$/)
  }),
  auditQuery: z.strictObject({
    limit: z.coerce.number().int().min(1).max(200).default(50),
    before: z.coerce.number().int().min(1).optional(),
    actor: username.optional(), action: z.string().max(40).optional(), outcome: z.enum(["success", "denied", "error"]).optional()
  })
};

schemas.sync = z.strictObject({ cursor: z.number().int().min(0), items: z.array(z.unknown()).max(200) });

/** An item with its value normalised (domain cleaned, signature lower-cased), or null when the value is not valid for its kind. */
function cleanItem(raw) {
  const r = schemas.item.safeParse(raw);
  if (!r.success) return null;
  const i = r.data;
  const value = i.kind === "domain" ? cleanDomain(i.value) : /^[a-fA-F0-9]{64}$/.test(i.value) ? i.value.toLowerCase() : null;
  return value ? { ...i, value } : null;
}

/** Parsed value, or throws a 400/422 whose message names the fields and never echoes a value. */
function parse(schema, value) {
  const r = schema.safeParse(value);
  if (r.success) return r.data;
  const fields = [...new Set(r.error.issues.flatMap((i) => (i.code === "unrecognized_keys" ? i.keys : [i.path.join(".") || "body"])))];
  throw Object.assign(new Error("invalid input: " + fields.join(", ")), { status: 422 });
}

module.exports = { cleanItem, cleanDomain, ROLES, USERNAME, schemas, parse };
