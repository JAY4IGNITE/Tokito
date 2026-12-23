<p align="center">
  <img src="branding/tokito-logo/png/tokito-icon-primary/tokito-icon-primary-192.png" alt="Tokito" width="88" height="88" />
</p>

<h1 align="center">Tokito</h1>

<p align="center">
  <strong>On-device AI personal assistant and security sentry for Android.</strong><br />
  Captures commitments, blocks phishing and scams offline, and seals identity documents in a hardware-backed encrypted vault — with zero cloud dependency required.
</p>

<p align="center">
  <a href="https://github.com/NandiVardhan2007/Tokito/releases/latest">
    <img src="https://img.shields.io/badge/release-v1.4.0-D96B2B?style=flat-square" alt="Release v1.4.0" />
  </a>
  <img src="https://img.shields.io/badge/Android-API%2026%2B-0F2E35?style=flat-square" alt="Android API 26+" />
  <img src="https://img.shields.io/badge/AI-100%25%20On--Device-0B1217?style=flat-square" alt="100% On-Device AI" />
  <img src="https://img.shields.io/badge/Database-SQLCipher%20AES--256-0F2E35?style=flat-square" alt="SQLCipher AES-256" />
</p>

---

## Download

Get the latest signed release APK and its SHA-256 checksum from the [GitHub Releases](https://github.com/NandiVardhan2007/Tokito/releases/latest) page.

- **Minimum Android:** 8.0 Oreo (`API 26`)
- **Target SDK:** `API 36` (`compileSdk 37`)
- **Model included:** Qwen 3.5 0.8B ships inside the APK, so the app works with no model download
- **Optional larger model:** "Tokito AI Plus" (Gemma 4 E2B, about 2.48 GB) can be downloaded from Settings for better Telugu and Hindi

---

## Core Capabilities

- **Notification Capture & Task Extraction** — `NotificationCaptureService` deduplicates incoming notifications, filters noise (`NotificationFilter`), classifies category and urgency (`LayaDecisionEngine`), and extracts structured tasks (`what`, `when`, `who`, `category`, `urgency`) locally via the bundled LiteRT-LM model with a built-in rule-based fallback.
- **Offline Scam, Phishing & Link Protection**
  - `LinkScanner` checks URLs and `upi://` payment links locally for homographs, `@` userinfo tricks, raw IP hosts, brand typosquatting, and suspicious collect requests.
  - `ThreatHostList` runs a binary search against a bundled offline snapshot of ~390,000 known phishing hosts (`threat-hosts.bin`) without sending any URL to a server.
  - `PromptInjectionGuard` (`sec_guard.tflite` + regex fallback) screens untrusted notifications before LLM extraction.
  - `ThreatVectorClassifier` compares 64-dim `Model2Vec` embeddings against scam patterns (digital arrest, utility disconnection, job fraud, malicious APK updates).
  - `EmailThreatScanner` scores inbox messages for failed SPF/DKIM/DMARC, forged sender names, mismatched links, and scam phrasing.
- **Hardware-Sealed Identity Vault & Autofill** — Scans ID documents (images and PDFs) using ML Kit OCR and `IdParser` (including Verhoeff checksum validation for Aadhaar), encrypts them with Google Tink (`AES256_GCM` + Android Keystore), and gates `TokitoAutofillService` and sensitive screens behind `BiometricPrompt` + `FLAG_SECURE`.
- **Voice, Chat & Camera Assistant** — Local `Ask` chat, `VoiceOverlay` (voice-reactive perimeter waves and single-tap speech recognition), `ActionExecutor` for reminders and app launches, and camera OCR context extraction (`VisualContextExtractor`).
- **Liquid Glass UI** — Terracotta orange (`#D96B2B`) accent on warm neutrals, light and dark themes, frosted glass bars and cards over a soft warm backdrop, adaptive layout widths, and predictive-back transitions. Glass can be tuned or turned off in Appearance.
- **Optional Zero-Knowledge Encrypted Backup** — `BackupCrypto` encrypts the Room database and Vault snapshot client-side with `PBKDF2-HMAC-SHA256` (600,000 rounds) and `STREAM AES-GCM` (1 MiB chunks). The optional backup server stores only opaque ciphertext and public KDF metadata.

---

## On-Device AI Stack

All inference runs locally on the device.

| Component | Model / Artifact | Size | Role |
|---|---|---|---|
| Local Language Model | `qwen3.5-0.8b-mixed48.litertlm` (LiteRT-LM) | ~464 MB | Task extraction & offline chat |
| Semantic Embeddings | `Model2Vec` (`m2v_weights.bin`, `m2v_vocab.txt`) | ~3.8 MB | Scam classification & decision engine |
| Prompt Injection Guard | `sec_guard.tflite` + regex fallback | ~2.7 MB | Screens untrusted notification text |
| Offline Phishing List | `threat-hosts.bin` (sorted SHA-256 prefixes) | ~3.0 MB | Instant offline host lookup |
| Document & Camera OCR | Google ML Kit Text Recognition | Bundled | ID parsing & visual queries |

---

## Security & Privacy

- **Local-first by design:** Notifications, links, QR codes, documents, chat, and AI inference stay on the phone. Network calls happen only for optional sign-in (Supabase), Gmail (when explicitly connected), and optional encrypted backups.
- **Encrypted local storage:** The Room database is encrypted with **SQLCipher (AES-256)** using a random passphrase sealed inside the Tink/Keystore `Vault`.
- **Biometric & screenshot protection:** Identity documents, profile details, and autofill require `BiometricPrompt` authentication and apply `FLAG_SECURE` to block screenshots and recents previews.
- **Zero-knowledge cloud backups:** Passwords and encryption keys never leave the device; the backup server cannot read uploaded `.chtb` archives.

For full threat boundaries and cryptographic details, see [docs/SECURITY.md](docs/SECURITY.md).

---

## Repository Structure

```text
Tokito/
├── app/         Android application (Kotlin, Jetpack Compose, Room, SQLCipher, LiteRT-LM, TFLite, Tink)
├── agent/       Laptop agent (Node.js) that enforces blocked domains over a paired LAN link
├── ml/          Training code and metrics for the URL and message scam models
├── branding/    App icons and vector logo assets (SVG & PNG)
├── docs/        Architecture, security model, setup guide, release instructions, and evidence/ (measurements and screenshots)
├── scripts/     Utility scripts (start, tests, accessibility audit, rebuilding the offline phishing host list)
├── benchmark/   Battery and performance measurement scripts (PowerShell)
├── tools/       notify-probe: small Android app that posts test notifications for latency checks
├── DEMO.md      Step-by-step demo runbook with a PASS/PENDING checklist
├── EVIDENCE.md  What was built and tested, with proof
└── HANDOFF.md   Working notes from an earlier implementation session (may be out of date)
```

---

## Getting Started

### Android App

Prerequisites: **JDK 17** and **Android SDK** (`compileSdk 37`).

```bash
# Run unit tests (skip downloading the bundled LLM asset)
./gradlew :app:testDebugUnitTest -PskipModel

# Build debug APK
./gradlew :app:assembleDebug
```

Optional configuration keys (`SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, `GOOGLE_OAUTH_CLIENT_ID`, `GOOGLE_WEB_CLIENT_ID`, and release signing properties) go in the git-ignored `local.properties` file. Leaving optional keys blank builds cleanly with those features disabled. See [docs/SETUP.md](docs/SETUP.md) for details.

---

## CI & Signed Releases

- **CI** ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) — Runs automated checks on pushes and pull requests.
- **Release APK** ([`.github/workflows/release.yml`](.github/workflows/release.yml)) — Builds, R8-shrinks, signs, verifies with `apksigner`, generates a `.sha256` checksum, and publishes the APK to GitHub Releases. Trigger manually from the Actions tab or by pushing a `vMAJOR.MINOR.PATCH` tag matching `tokito.versionName` in [`gradle.properties`](gradle.properties).

See [docs/RELEASING.md](docs/RELEASING.md) for keystore setup and required GitHub Actions secrets.

---

## Documentation

- [Architecture Overview](docs/ARCHITECTURE.md)
- [Security & Cryptography](docs/SECURITY.md)
- [Developer Setup & Build Guide](docs/SETUP.md)
- [Releasing the Signed APK](docs/RELEASING.md)
- [Phase 2: sync, scam models, roles](docs/PHASE2.md)
- [Evidence of what was built and tested](EVIDENCE.md)
- [Demo runbook](DEMO.md)

---

## Phase 2: laptop sync, scam models, roles, Telugu and Hindi

Details and a requirement-by-requirement table are in [docs/PHASE2.md](docs/PHASE2.md). A step-by-step demo with proof for every check is in [DEMO.md](DEMO.md).

**Recent additions**

- Scam and DNS-block alerts use plain words, with Telugu and Hindi strings and a test that keeps the translations in step.
- Changing a user from Owner to Admin now needs the owner to unlock first; the Privacy and Audit Log screens are covered by tests.

**Run it with one command**

```sh
scripts/start.sh            # macOS / Linux   (Windows: scripts\start.ps1, in an Administrator terminal to edit the real hosts file)
docker compose up           # or in a container (copy agent/.env.example to agent/.env first)
cd agent && npm run pair    # prints the one-time pairing QR (needs TOKITO_USER / TOKITO_PASSWORD of a device owner)
```

In the app, scan the QR with ScanGuard (Scan tab) or paste the code in Settings > Device sync, then compare the fingerprint on both screens. If the phone cannot connect, see "If the phone cannot reach the laptop" in [docs/PHASE2.md](docs/PHASE2.md); on Windows run `scripts\allow-firewall.ps1` once as administrator.

**Environment variables** (`agent/.env`, copied from `agent/.env.example`; secrets never go in code; the agent will not start without the first two)

| Name | Meaning |
|---|---|
| `JWT_SECRET` | Signs login tokens. Required, 32+ characters. |
| `HMAC_PEPPER` | Keys the HMAC that makes message indicators irreversible. Required, 32+ characters. |
| `ADMIN_USER`, `ADMIN_PASSWORD`, `OWNER_USER`, `OWNER_PASSWORD` | The first admin and the first device owner, created on first start |
| `HOST`, `PORT` | Address and port the agent listens on (default `0.0.0.0:8443`) |
| `AGENT_URL` | Where `npm run pair` and `npm run accept` find the running agent (default `http://127.0.0.1:PORT`) |
| `HOSTS_FILE` | The file domains are blocked in (default: the system hosts file; needs administrator/root) |
| `DATA_DIR` | Where the agent keeps its keys, peers, blocklist, history and audit log |
| `RATE_LOGIN`, `RATE_WRITE`, `RATE_READ`, `RATE_SYNC`, `RATE_PAIR` | Requests per minute (defaults 5, 30, 120, 120, 10). Set `RATE_LOGIN=2` to see a 429 fast. |
| `RATE_WINDOW_SECONDS`, `ACCESS_TTL_SECONDS`, `REFRESH_TTL_DAYS`, `PAIR_TTL_SECONDS`, `MAX_CLOCK_SKEW_SECONDS` | Rate window, token lifetimes, how long a pairing QR works (default 120 s) and the allowed phone/laptop clock difference (default 60 s) |

**Security model**

- *Pairing:* the laptop shows a QR with its Ed25519 and X25519 public keys and a 32-byte secret that works once and dies after 120 s. The phone proves it holds the secret with an HMAC (the secret never crosses the wire); the laptop proves it back. Each side stores the other's public keys as a trusted peer. Peers are recognised by key, not by IP. Both screens show a 12-hex fingerprint to compare by eye.
- *On the wire:* every message is `{v, sender_id, seq, ts, nonce, ciphertext, sig}`: libsodium `crypto_kx` session keys, XChaCha20-Poly1305 for the payload, an Ed25519 signature over the envelope. Tampered, replayed (`seq`), stale (>60 s) and unknown-peer messages get a bare 400 and are written to the audit log and the sync history with their reason.
- *Merge:* each blocked domain or signature is an item with a lamport clock; the highest `(lamport, origin_device)` wins, so the same item twice is a no-op and the devices converge. Domains are lower-cased, punycoded and refused if they are IPs, wildcards or malformed.
- *Enforcement:* the laptop writes the `# TOKITO BEGIN` / `# TOKITO END` block of the hosts file atomically after copying a backup, flushes the DNS cache, and records `received_at` / `enforced_at`.
- *Passwords and tokens:* bcrypt (cost 12), short-lived access JWT (15 min), single-use rotating refresh tokens.
- *Logs:* message text is never stored; only `HMAC-SHA256(pepper, indicator)` plus a verdict. Responses use allow-lists, the logger redacts, and the audit log is append-only and hash-chained (`npm run verify-audit`).

**Permission matrix** (one table in `agent/src/permissions.js`; a wrong role is a 403, no token a 401)

| Action | device_owner | family_member | admin |
|---|---|---|---|
| View the threat log (hashed indicators) | yes | yes, their owner's group only | counts and times only |
| Block / unblock domains, push sync | yes | 403 | 403 |
| Pair / unpair devices | yes | 403 | 403 |
| Invite / remove family members | yes (own group) | 403 | 403 |
| Manage users and roles | 403 | 403 | yes |
| View the audit log | own actions | 403 | all |
| Export / delete threat logs | yes (own group) | 403 | yes (audited) |

**Tests**

```sh
scripts/test-all.sh                         # everything
cd agent && npm test                        # laptop agent: 28 tests, ~95 % line coverage
cd agent && npm run perf                    # sync round trip timing (p50 about 11 ms locally)
cd agent && npm run accept -- <domain> --simulate   # phone -> laptop enforcement, fails over 10 s
./gradlew :app:testDebugUnitTest            # Android unit tests (197)
node scripts/a11y-audit.js                  # accessibility and 360 dp width check on the emulator
```

```mermaid
flowchart LR
  subgraph Phone
    N[Notification listener] --> S[Link, message and model checks]
    L[LinkGuard / ScanGuard] --> S
    S --> A[Alert: Block, Ignore, Listen]
    A --> B[Blocklist items]
    R[Roles + audit log] -.guards.-> B
  end
  B <-- "signed XChaCha20-Poly1305 envelopes over the LAN (QR pairing, mDNS)" --> G
  subgraph Laptop
    G[Agent API: roles, 403, 429, hash-chained audit] --> H[hosts file + DNS flush]
  end
```
