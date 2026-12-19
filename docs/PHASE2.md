# Phase 2: what is built, where, and how to check it

| Req | What | Where | How to see it |
|---|---|---|---|
| R1 | Notification listener scans SMS/WhatsApp text for scam links and wording | `services/NotificationCaptureService.kt` | Send a test message with a bad link; an alert appears with **Block / Ignore / Listen** |
| R1 | Links opened from any app are checked first | `security/LinkGuardActivity.kt` (Tokito as the link opener, Settings > Links), and `net/DnsGuardService.kt`: a DNS-only local VPN (Settings > Web protection for all apps) that makes known phishing hosts and your blocked domains fail to resolve in every app and browser | Open a test phishing link from any app; with the VPN on, `ping` a blocked domain: "unknown host" |
| R1 | Alerts in plain words, with Block / Ignore | `security/LinkGuardNotifier.kt`, `LinkAlertReceiver.kt` | Notification buttons; the warning screen has Block this site and Listen |
| R1 | Nothing leaves the phone while scanning | link, QR and message checks use no network code | Turn on airplane mode and open a phishing link: the full verdict still appears (checked on the emulator). The only network use is the web protection passing ordinary lookups on to your normal DNS server |
| R2 | Local models for URLs and messages | `ml/` (training), `app/src/main/assets/models/phish/*.tflite`, `ml/PhishModel.kt` | Settings > Scam protection model |
| R2 | Measured accuracy | `ml/out/metrics.json`, shown in the app | See the table below; retrain with `ml/README.md` |
| R2 | Size and speed | models are 0.5 MB and 1.0 MB; the app times them on the phone | Settings > Scam protection model > Run speed test |
| R2 | False-positive review and trusted senders | `security/ThreatReview.kt`, `ui/screens/ProtectionScreen.kt` | Same screen: Flagged alerts > Trust sender |
| R3 | Phone and laptop agent sync blocked domains over the local network, encrypted | `agent/`, `sync/ThreatSync.kt` | `scripts/start.sh`, scan the QR with ScanGuard, then Settings > Device sync |
| R3 | Laptop blocks the domain in its hosts file within 10 s | `agent/src/blocker.js` | Block on the phone; check the hosts file (the agent applies it in the same request) |
| R3 | Sync history on both devices | phone: Device sync screen; laptop: `http://<laptop>:8443/` | |
| R4 | Roles: device owner, family member, admin; 403 for a wrong role | agent API (`agent/src/server.js`) and its sign-in dashboard at `http://<laptop>:8443/`; phone `security/Rbac.kt` | Sign in as `family` and press Block (403), then as `owner` (works), then `admin` (also sees the audit log and users); `agent/test/api.test.js`; Settings > Users & roles |
| R4 | Validation, rate limits (429), no crashes | agent `validate.js`, `ratelimit.js`; phone `RateLimiter` | `npm test` in `agent/` |
| R4 | Passwords hashed, secrets in `.env`, no sensitive fields in logs | bcrypt (cost 12) hashes, `agent/.env`; audit logs hold hashes only | `agent/data/audit.log` |
| R4 | Message text not stored; only hashed indicators | `security/Privacy.kt`, `AuditLog.kt`, `ThreatReview.kt` | Settings > Users & roles > Privacy (off by default) |
| R4 | Audit trail | phone: Users & roles > Audit log (admin); laptop: `GET /api/audit` (admin) | |
| R5 | English, Telugu, Hindi with a language switch | `res/values*/strings.xml`, `ui/AppLanguage.kt`, `ui/T.kt` | Settings > Language |
| R5 | Alerts read aloud in the chosen language | `services/TtsEngine.kt` (te-IN, hi-IN) | Listen button on alerts and in chat; needs the phone's Telugu/Hindi voice installed |
| R5 | 360 px wide, no horizontal scrolling, accessibility check | `scripts/a11y-audit.js` | `node scripts/a11y-audit.js` with the emulator running |
| R5 | Onboarding of at most 5 steps, replayable | `OnboardingStepperScreen.kt` (4 steps), Settings > Replay the welcome tour | |
| NFR | One-command setup | `scripts/start.sh` / `scripts/start.ps1` / `docker compose up` | |
| NFR | Tests with one command | `scripts/test-all.sh` | agent: 24 tests, about 92 % line coverage; app: JVM unit tests |
| NFR | Performance | `agent`: `npm run perf`; app: `ScanLatencyTest`, speed test screen; `benchmark/battery.ps1` | |

## Model results (held-out test split, from `ml/out/metrics.json`)

| Model | Accuracy | Precision | Recall | False alarms | Size |
|---|---|---|---|---|---|
| URL | 96.6 % (8,097 test URLs) | 95.9 % | 97.5 % | 4.4 % | 518 KB |
| Message | 98.7 % (753 test messages) | 99.1 % | 96.6 % | 0.4 % | 1,030 KB |

The split is by group, so the test set holds things the model never saw a sibling of: whole hosts for URLs (a host is never on both sides),
and whole message templates for the Indian scam messages. Accuracy by source: phishing links 97.5 %, popular sites
95.6 %; UCI SMS 98.2 %, generated Indian messages 100.0 %.

Read these with care. The phishing links come from Phishing.Database, a public aggregate that includes PhishTank reports (PhishTank's own
download needs a key). The URL negatives are Tranco domains with generic paths added, so the figure measures phishing-vs-popular-site, not every
kind of normal link. The Indian messages (about 1,300 from 104 templates in English, Hinglish, Hindi and Telugu) were written for this project
and are far more regular than real scam texts, so the 100 % on them says little; the UCI figure is the more honest one, and it is English only.
In the app the URL model can only raise a clean-looking link to **Caution**, never block on its own, and it needs a 97 % score.

## How the dashboard and the phone connect

They never talk to each other. Both talk to the agent on the laptop, which is the only place the shared list lives.

```
phone  --(encrypted sync, key from the pairing QR)-->  agent  <--(HTTP, sign in with a role)--  dashboard in the laptop browser
```

- **Phone to agent:** `POST /sync`, every message sealed with AES-256-GCM using the key from the pairing QR. The phone sends what you blocked or unblocked and the sites it flagged (site name and level only). The reply carries the laptop's block list.
- **Dashboard to agent:** `http://<laptop>:8443/`, a sign-in page. A token carries your role: owner and admin can block or unblock, family can only read, admin also sees the audit log and manages users. A role that is not allowed gets 403.
- **So:** block a site on the dashboard, and the phone has it within about 15 minutes (or at once when Device sync is open). Block a site on the phone, and it shows on the dashboard and in the laptop's hosts file after the next sync. A risky link the phone checks shows under "Seen on the phone".

## If the phone cannot reach the laptop

The Device sync screen names what is wrong. In order of how often it happens:

1. **Windows firewall.** Windows blocks incoming connections on Public Wi-Fi until allowed. Run `scripts\allow-firewall.ps1` once as administrator (`scripts\start.ps1` does it when run as administrator).
2. **Different networks.** The phone must be on the same Wi-Fi as the laptop (a phone on mobile data cannot reach it). Some guest Wi-Fi blocks devices from talking to each other.
3. **Docker.** In a container the agent only sees the container's address. Put the laptop's Wi-Fi address in `PUBLIC_HOSTS` in `agent/.env`.
4. **Clock.** If the phone's and laptop's clocks differ by more than 5 minutes the laptop refuses the sync; set both to automatic time.
5. **Wrong code.** Unpair on the phone and scan the agent's QR again (the key changes if `agent/data` is deleted).

The agent prints the addresses it announces when it starts. The phone also finds the laptop by name on the network (mDNS) when its address changes.

## Translation coverage

English, Telugu and Hindi are complete for every screen: Today, Urgent, Ask (with its sheets and reply actions), Library, Settings and every screen under it (Device sync, Users & roles, Scam protection model, Appearance, Backup, Personal details and documents, Emails), sign-in, onboarding and permissions, the lock and recovery screens, the tab bar and menu, Voice mode, and the alert notifications. Scanner explanations ("why Tokito stopped it") are translated too. Still English: the search keywords on the Settings search box, the fixed replies of the instant assistant ("Opened WhatsApp..."), UPI QR error details, and anything the on-device language model writes in a chat reply.

## Not verified here

- Battery use per hour (needs a real phone: `benchmark/battery.ps1`; the phone was unplugged from the computer before I could run it).
- Sync over real Wi-Fi with mDNS discovery (tested through `adb reverse` and the emulator's network; the emulator reaches the laptop's Wi-Fi address and syncs, but multicast does not cross to it).
- Blocking in your laptop's real hosts file (tested against a scratch file, since writing the real one needs administrator rights).
- Inference time on a mid-range phone (the app measures it on whatever phone runs it; the desktop figure in `metrics.json` is not a phone figure).
- Telugu and Hindi speech needs those voices installed in the phone's text-to-speech settings.
- Lighthouse audits web pages, so it was run on the website (mobile 98 / 100 / 100 / 100, desktop 99 / 100 / 100 / 100 for
  performance / accessibility / best practices / SEO). The Android app is checked with `scripts/a11y-audit.js` instead.

## Voice mode and the neural voices

The round mic button to the right of the tab bar opens Voice mode: it listens (Android speech recognition in English, Hindi or
Telugu, following the app language), answers with the on-device assistant, and speaks the answer, then listens again.
Settings > Voice mode voices picks female or male and plays a sample.

| Language | Female | Male | Source model |
|---|---|---|---|
| English | Amy | Ryan | Piper `en_US-amy-medium`, `en_US-ryan-medium` |
| Hindi | Priyamvada | Pratham | Piper `hi_IN-priyamvada-medium`, `hi_IN-pratham-medium` |
| Telugu | Padmavathi | Venkatesh | Piper `te_IN-padmavathi-medium`, `te_IN-venkatesh-medium` (converted by `scripts/convert_piper.py`) |

They run offline through sherpa-onnx 1.12.23 (version 2.x removed the built-in espeak pronunciation these voices need).
`scripts/fetch-voices.sh` downloads everything (about 450 MB, not in git). Each answer is read by the voice for the script it is
written in, so a Telugu answer uses the Telugu voice. Notes: the debug APK grows to about 1.1 GB; the English voices speak
American English, since Piper has no Indian-English voice; and Telugu and Hindi speech *recognition* is Google's, which may need a connection.
