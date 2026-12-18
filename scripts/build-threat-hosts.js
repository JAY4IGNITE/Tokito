// Builds app/src/main/assets/security/threat-hosts.bin from a text file of one hostname per line
// (the Phishing.Database "ACTIVE domains" list, MIT licence). Each host becomes the first 8 bytes of
// SHA-256(lowercase host), sorted, so the app can check a host offline with a binary search and the
// file stays about 3 MB instead of 11 MB. Usage: node scripts/build-threat-hosts.js phishing-domains-ACTIVE.txt
const fs = require('fs');
const crypto = require('crypto');
const input = process.argv[2];
if (!input) { console.error('usage: node scripts/build-threat-hosts.js <hosts.txt>'); process.exit(1); }
const hosts = new Set(
  fs.readFileSync(input, 'utf8').split(/\r?\n/).map(l => l.trim().toLowerCase()).filter(l => /^[a-z0-9.-]+\.[a-z0-9-]{2,}$/.test(l))
);
const hashes = new BigUint64Array(hosts.size);
let i = 0;
for (const h of hosts) hashes[i++] = crypto.createHash('sha256').update(h).digest().readBigUInt64BE(0);
hashes.sort();
const out = Buffer.alloc(8 + hashes.length * 8);
out.write('THL1', 0, 'ascii');
out.writeUInt32BE(hashes.length, 4);
hashes.forEach((v, idx) => out.writeBigUInt64BE(v, 8 + idx * 8));
fs.writeFileSync('app/src/main/assets/security/threat-hosts.bin', out);
console.log(`wrote ${hashes.length} hosts, ${out.length} bytes`);
