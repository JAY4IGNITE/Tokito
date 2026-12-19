const DOMAIN = /^(?=.{1,253}$)(?!-)([a-z0-9-]{1,63}(?<!-)\.)+[a-z]{2,63}$/;
const NEVER_BLOCK = new Set(["localhost", "localhost.localdomain"]);

/** Returns the clean lower-case domain, or null when it isn't a plain domain name. */
function cleanDomain(input) {
  if (typeof input !== "string") return null;
  let d = input.trim().toLowerCase().replace(/^https?:\/\//, "").split(/[/?#]/)[0].replace(/\.$/, "");
  if (d.startsWith("www.")) d = d.slice(4);
  return DOMAIN.test(d) && !NEVER_BLOCK.has(d) ? d : null;
}

const ROLES = ["owner", "family", "admin"];
const USERNAME = /^[a-z0-9_.-]{3,32}$/;

module.exports = { cleanDomain, ROLES, USERNAME };
