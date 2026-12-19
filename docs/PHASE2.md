# Phase 2: what is built, where, and how to check it

| Req | What | Where | How to see it |
|---|---|---|---|
| R1 | Notification listener scans SMS/WhatsApp text for scam links and wording | `services/NotificationCaptureService.kt` | Send a test message with a bad link; an alert appears with **Block / Ignore / Listen** |
| R1 | Links opened from any app are checked first | `security/LinkGuardActivity.kt` (Tokito as the link opener, Settings > Links) | Open a test phishing link from any app |
| R1 | Alerts in plain words, with Block / Ignore | `security/LinkGuardNotifier.kt`, `LinkAlertReceiver.kt` | Notification buttons; the warning screen has Block this site and Listen |
| R1 | Nothing leaves the phone while scanning | link, QR and message checks use no network code | Watch the device's network monitor while testing |
| R2 | Local models for URLs and messages | `ml/` (training), `app/src/main/assets/models/phish/*.tflite`, `ml/PhishModel.kt` | Settings > Scam protection model |
| R2 | Measured accuracy | `ml/out/metrics.json`, shown in the app | See the table below; retrain with `ml/README.md` |
| R2 | Size and speed | models are 0.5 MB and 1.0 MB; the app times them on the phone | Settings > Scam protection model > Run speed test |
| R2 | False-positive review and trusted senders | `security/ThreatReview.kt`, `ui/screens/ProtectionScreen.kt` | Same screen: Flagged alerts > Trust sender |
| R3 | Phone and laptop agent sync blocked domains over the local network, encrypted | `agent/`, `sync/ThreatSync.kt` | `scripts/start.sh`, scan the QR with ScanGuard, then Settings > Device sync |
| R3 | Laptop blocks the domain in its hosts file within 10 s | `agent/src/blocker.js` | Block on the phone; check the hosts file (the agent applies it in the same request) |
| R3 | Sync history on both devices | phone: Device sync screen; laptop: `http://<laptop>:8443/` | |
| R4 | Roles: device owner, family member, admin; 403 for a wrong role | agent API (`agent/src/server.js`), phone `security/Rbac.kt` | `agent/test/api.test.js`; Settings > Users & roles |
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
| URL | 96.5 % (8,000 test URLs) | 96.1 % | 96.9 % | 3.9 % | 518 KB |
| Message | 97.5 % (630 test messages) | 98.3 % | 89.0 % | 0.4 % | 1,030 KB |

Read these with care. The URL negatives are Tranco domains with generic paths added, so the 96.5 % measures phishing-vs-popular-site, not
every kind of normal link. The message set is the UCI SMS Spam Collection plus about 700 template-generated Indian scam and normal
messages, so its test split is small and partly synthetic. In the app the URL model can only raise a clean-looking link to
**Caution**, never block on its own, and it needs a 97 % score.

## Not verified here

- Battery use per hour (needs a real phone: `benchmark/battery.ps1`).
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
