# Tokito demo runbook: R3 (phone ↔ laptop threat sync) and R4 (roles and log protection)

Commands are for **Git Bash / macOS / Linux**. On Windows, run the agent from an **Administrator** terminal (it edits the hosts file) and use Git Bash for the `curl` lines.

## 0. Before you start (manual, once)

1. Laptop and phone on the **same Wi-Fi** (a guest network or "AP isolation" blocks phone→laptop traffic).
2. Node 20+ on the laptop. The app installed on the phone: `./gradlew :app:installDebug` with the phone on USB debugging.
3. Allow the agent through the firewall: Windows shows a prompt on first start (tick **Private networks**), or `netsh advfirewall firewall add rule name="Tokito agent" dir=in action=allow protocol=TCP localport=8443`.
4. Optional, for the packet capture: Wireshark (Windows needs Npcap) or `tcpdump`.

## 1. Start the agent (real hosts file)

```sh
# Administrator / root terminal
scripts/start.sh          # Windows: scripts\start.ps1
```
First run makes `agent/.env` with random secrets and creates the users `admin` and `owner`; their passwords are in `agent/.env` (`ADMIN_PASSWORD`, `OWNER_PASSWORD`). It prints the laptop's **fingerprint** (e.g. `73CC-2A05-8008`). To try without admin rights, set `HOSTS_FILE=./hosts.test` in `.env`: the agent then edits that scratch file instead and cannot block anything for real.

Demo users, one per role (random passwords, shown once):
```sh
cd agent && npm run seed        # owner1 (device_owner), family1 (family_member), admin1 (admin)
```

## 2. R3-1 Pair over the LAN

```sh
cd agent
export TOKITO_USER=owner1 TOKITO_PASSWORD='<owner1 password from seed>'
npm run pair                    # prints a QR code, valid 120 s, usable once, plus the fingerprint
```
Phone: **Scan tab (ScanGuard)** → scan the QR. The phone shows `Paired with <laptop>. Check that this code matches…`; **Settings → Device sync** shows both fingerprints. Compare with the laptop's.
Evidence: after section 6 sets up `$OT`, `curl -s localhost:8443/api/peers -H "Authorization: Bearer $OT"` lists the phone, and the audit log has `device.pair success`.
Try: pair as `family1` (`TOKITO_USER=family1 npm run pair` → "only a device owner may pair devices", 403); scan the same QR again after pairing (refused: one-time) or after 120 s (refused: expired).

## 3. R3-3 Block on the phone, enforced on the laptop in under 10 s

Pick a domain that resolves today, so the change is visible: `example.org`.
```sh
curl.exe -sS -m 5 -o /dev/null -w "before: %{http_code}\n" http://example.org     # 200
cd agent && npm run accept -- example.org        # waits…
```
Now on the phone: **Settings → Device sync → type `example.org` → Block on phone and laptop.**
The script prints `phone -> enforced: <ms>` and `OS resolver says example.org -> 0.0.0.0`, then `PASS` (exit 0) or `FAIL` (exit 1, over 10 s or not blocked).
```sh
curl.exe -sS -m 5 http://example.org             # now fails to connect
ping example.org                                  # 0.0.0.0
type C:\Windows\System32\drivers\etc\hosts        # the # TOKITO BEGIN … END block; hosts.bak is in agent/data
```
Clock note: the number is laptop time minus the phone's `created_at`. If the two clocks differ by seconds the figure is off by that much; the laptop-only figure (`latency_ms` in `npm run history`) is always exact. Unblock on the phone (or `DELETE /api/blocklist/example.org`) to undo.

No phone handy: `npm run accept -- example.org --simulate` pairs a software phone and does the same thing.

## 4. R3-4 History on both devices

- Phone: **Settings → Device sync → Sync history** (status, direction, latency, reason).
- Laptop: `cd agent && npm run history`, or open `http://localhost:8443/` on the laptop (loopback only).

## 5. R3-2 Ciphertext only, and tampering refused

Capture while you block a domain: Wireshark filter `tcp.port == 8443` → right-click a packet → **Follow → TCP stream**. You will see HTTP with a JSON body of `v, sender_id, seq, ts, nonce, ciphertext, sig` and no domain name. Linux/macOS: `sudo tcpdump -i any -A -s0 'tcp port 8443'`.
Replay: copy a captured request body to `body.json` and, within 60 s:
```sh
curl -s -X POST localhost:8443/sync -d @body.json      # {"error":"bad request",...} 400
cd agent && npm run history                            # …rejected … replayed message
```
Edit one character of `ciphertext` in `body.json` and send a fresh capture: the history says `bad signature`. Automated version of all of this (tamper, replay, stale, unknown peer, wrong key): `cd agent && node --test test/r3.test.js`.

## 6. R4-1 Two roles, one action

```sh
B=http://localhost:8443
tok() { curl -s $B/api/login -d "{\"username\":\"$1\",\"password\":\"$2\"}" | node -pe "JSON.parse(require('fs').readFileSync(0)).access_token"; }
OT=$(tok owner1 '<pw>'); FT=$(tok family1 '<pw>'); AT=$(tok admin1 '<pw>')
curl -s -w ' [%{http_code}]\n' -X POST $B/api/blocklist -H "Authorization: Bearer $OT" -d '{"domain":"demo-scam.example.com"}'   # 201
curl -s -w ' [%{http_code}]\n' -X POST $B/api/blocklist -H "Authorization: Bearer $FT" -d '{"domain":"x.example.com"}'          # 403
curl -s -w ' [%{http_code}]\n' -X POST $B/api/blocklist -H "Authorization: Bearer $AT" -d '{"domain":"x.example.com"}'          # 403
curl -s -w ' [%{http_code}]\n' $B/api/blocklist                                                                                 # 401
curl -s -w ' [%{http_code}]\n' $B/api/users -H "Authorization: Bearer $AT"                                                      # 200 (admin only)
```
Automated: `cd agent && node --test test/r4.test.js` (the full matrix).

## 7. R4-2 The 429 and bad input

```sh
# agent/.env: RATE_LOGIN=2   (restart the agent)
for i in 1 2 3; do curl -s -o /dev/null -D - $B/api/login -d '{"username":"owner1","password":"wrong-wrong"}' | grep -E "^HTTP|Retry-After"; done
curl -s -w ' [%{http_code}]\n' -X POST $B/api/blocklist -H "Authorization: Bearer $OT" -d '{"domain":"a.com","admin":true}'      # 422, names the field, never echoes values
curl -s -w ' [%{http_code}]\n' -X POST $B/api/blocklist -H "Authorization: Bearer $OT" -d '{not json'                           # 400, {error, request_id}, no stack
```
Fuzz: `cd agent && node --test --test-name-pattern fuzz test/r4.test.js`.

## 8. R4: the audit entry for a critical action

```sh
curl -s "$B/api/audit?action=blocklist.add&limit=3" -H "Authorization: Bearer $AT"     # id, actor, role, outcome, ip, request_id, prev_hash, entry_hash
curl -s "$B/api/audit?outcome=denied&limit=5"       -H "Authorization: Bearer $AT"     # the 403s and 429s
curl -s -w ' [%{http_code}]\n' "$B/api/audit" -H "Authorization: Bearer $FT"            # 403
cd agent && npm run verify-audit                                                         # audit log OK, N entries, chain intact
# tamper, then verify again (stop the agent first, or work on a copy of data/audit.log):
sed -i '2s/success/denied /' data/audit.log && npm run verify-audit                      # TAMPERED at entry 2, exit 1
```

## 9. R4-3 / R4-4 Secrets and messages

```sh
cd agent && node --test test/r4.test.js      # bcrypt cost 12, redaction, and the canary test: a scanned message appears nowhere
git grep -nE "JWT_SECRET=.+|HMAC_PEPPER=.+" -- . ':!*.example'     # nothing
git check-ignore -v agent/.env agent/data/state.json                 # both ignored
```

---

## Requirement checklist

PASS means a test or command in this repo was run and passed on the development laptop. PENDING means it needs your phone, your admin terminal or Wireshark and has **not** been run by me.

| # | Requirement | How it is met | Proof | Status |
|---|---|---|---|---|
| R3-1 | Pair and sync over the LAN | QR with one-time secret (120 s), public keys, HMAC proof, fingerprints, mDNS `_tokito._tcp` | `agent/test/r3.test.js` (pairing); `npm run pair` + phone scan | PASS (agent, software phone) · PENDING (real phone on Wi-Fi) |
| R3-2 | Ciphertext only; tampered/replayed refused | `crypto_kx` + XChaCha20-Poly1305 + Ed25519; seq, 60 s skew, unknown peer | `node --test test/r3.test.js`; Kotlin `ThreatSyncTest` opens agent-sealed data and the agent opens phone-sealed data | PASS (tests inspect the raw bodies) · PENDING (Wireshark capture) |
| R3-3 | Phone→laptop enforcement ≤ 10 s | hosts block + backup + DNS flush; `received_at`/`enforced_at` | `npm run accept -- <domain> [--simulate]` | PASS (simulated, scratch hosts file, 16 ms) · PENDING (real phone, real hosts file, real `curl`) |
| R3-4 | History on both devices | `id, ts, direction, peer_name, kind, value, action, status, latency_ms, reason` | `npm run history`; `/` page; app Sync history screen | PASS (agent) · PENDING (seeing the app screen on a device) |
| R4-1 | Roles: 200 / 403 / 401 | one permission table, ownership checks | `node --test test/r4.test.js` | PASS |
| R4-2 | Validation 400/422, 429, fuzz | zod strict schemas, per-class limits from env, global error handler | `node --test test/r4.test.js` | PASS |
| R4-3 | bcrypt, `.env`, redaction | bcrypt cost 12, fail-fast on missing secrets, redacting logger, allow-list responses; secret scan of tree and history found only placeholders | `node --test test/r4.test.js`; `git grep` above | PASS |
| R4-4 | Message contents never stored | only HMAC-SHA256 indicators + verdict kept | canary test in `test/r4.test.js` | PASS (agent). The phone keeps the text only if the owner turns on "keep message text" (default off). |
| Audit | Append-only, hash-chained, `verify-audit`, admin `GET /audit` | `agent/src/audit.js` | `test/r4.test.js`, section 8 | PASS |
| Android | Same protocol on the phone | lazysodium, `sync/` | `./gradlew :app:testDebugUnitTest` (169 tests); debug APK builds | PASS (compiles, unit tests) · PENDING (run on a phone) |

## Known limits

- Laptop→phone changes arrive on the phone's next sync (every 5 s while the Device sync screen is open); there is no push channel.
- Session keys derive from the long-term keys, so there is no forward secrecy.
- The phone does not advertise itself over mDNS; it only discovers the laptop (it initiates every connection, so nothing listens on the phone).
- The optional firewall rule is not implemented; blocking is by hosts file only. A browser using DNS-over-HTTPS with its own resolver can still bypass a hosts-file block.
- No open `/register`: an admin creates accounts, an owner invites family members.
