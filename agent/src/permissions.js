// The one permission table. A role missing from a row gets 403. Documented in the README.
const PERMS = {
  "blocklist:read": ["device_owner", "family_member", "admin"],
  "history:read": ["device_owner", "family_member", "admin"],
  "blocklist:write": ["device_owner"],
  "sync:push": ["device_owner"],
  "devices:manage": ["device_owner"], // pair / unpair
  "family:manage": ["device_owner"], // invite / remove family members
  "threats:read": ["device_owner", "family_member", "admin"], // admin gets metadata only (see server)
  "threats:write": ["device_owner"], // report a scanned message
  "threats:export": ["device_owner", "admin"],
  "threats:delete": ["device_owner", "admin"],
  "users:manage": ["admin"],
  "audit:read": ["device_owner", "admin"] // owner sees only their own actions
};
const can = (role, perm) => !!PERMS[perm] && PERMS[perm].includes(role);
module.exports = { PERMS, can };
