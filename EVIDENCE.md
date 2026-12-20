# Evidence

Proof of what was built and how it was checked. Every figure below comes from a command run in this repository on 20 December 2026 or from a file committed to it. Commands are listed so each result can be reproduced.

## Project

| Item | Value |
|---|---|
| App | Tokito, an on-device AI assistant and security sentry for Android |
| Version | 1.3.8 (`tokito.versionName` in `gradle.properties`, versionCode 10308) |
| Application ID | `com.teamtokito.tokito` |
| SDK levels | minSdk 26, targetSdk 36, compileSdk 37 |
| Repository | https://github.com/NandiVardhan2007/Tokito |
| Releases | https://github.com/NandiVardhan2007/Tokito/releases |
| History | 133 commits on `main`; 13 release tags, `v1.1.0` to `v1.3.8` (no tag for 1.3.4) |
| Documentation | [`docs/HWA26-46U4_docs.pdf`](docs/HWA26-46U4_docs.pdf), plus `docs/ARCHITECTURE.md`, `SECURITY.md`, `SETUP.md`, `RELEASING.md`, `PHASE2.md` |

## Test results

### Android unit tests

```powershell
./gradlew :app:testDebugUnitTest -PskipModel
```

Result: **175 tests in 37 suites, 0 failures, 0 errors, 0 skipped.**

Instrumented tests live in `app/src/androidTest` (`AppLockAndDataIntegrityTest`, `DbEncryptionTest`, `AppDatabaseRestoreTest`, `EntryTest`, `QwenProbeTest`). They need an emulator or device and were not run for this document.

### Laptop agent tests

```powershell
cd agent
npm test
```

Result: **28 tests, 28 passed, 0 failed.** Line coverage 94.96%, branch coverage 87.35%, function coverage 93.79%.

Suites: `api`, `e2e`, `net`, `qr`, `r3`, `r4`, `units` in `agent/test/`. They cover role checks (403), rate limiting (429), input validation, hash-chained audit log tamper detection, password hashing, token expiry, hosts-file blocking, and the one-time pairing QR.

### Scam-model accuracy

Measured on held-out test splits during training (`ml/out/metrics.json`, trained 2026-12-19). Retrain with `ml/README.md`.

| Model | Test size | Accuracy | Precision | Recall | F1 | False-positive rate | Size |
|---|---|---|---|---|---|---|---|
| URL | 8,097 | 96.55% | 95.87% | 97.47% | 96.66% | 4.40% | 517.8 KB |
| Message | 753 | 98.67% | 99.12% | 96.57% | 97.83% | 0.38% | 1029.9 KB |

These are results on the training data's own test split, not on live traffic.

## Security measures present in the code

| Measure | Where |
|---|---|
| Room database encrypted with SQLCipher (AES-256), passphrase sealed in the Vault | `db/DbEncryption.kt`, `security/Vault.kt` |
| Documents sealed with Tink AES256_GCM in Android Keystore | `security/Vault.kt`, `documents/IdentityStore.kt` |
| Biometric gate and `FLAG_SECURE` on sensitive screens | `security/AppLock.kt` |
| Client-side backup encryption: PBKDF2-HMAC-SHA256, 600,000 iterations, AES-GCM STREAM in 1 MiB chunks | `backup/BackupCrypto.kt` |
| Offline phishing list, about 390,000 hosts (snapshot 2026-12-18), binary-searched on SHA-256 prefixes | `security/ThreatHostList.kt`, `assets/security/threat-hosts.bin` |
| Phone to laptop sync: libsodium `crypto_kx`, XChaCha20-Poly1305, Ed25519 signatures, replay and stale-message rejection | `sync/SyncCrypto.kt`, `agent/src/sodium.js` |
| Agent: bcrypt cost 12, 15-minute JWTs, rotating refresh tokens, per-endpoint rate limits, hash-chained audit log | `agent/src/crypto.js`, `ratelimit.js`, `audit.js` |

## Code-quality checks

Run on 20 December 2026.

- **Compiler warnings.** The Kotlin compile of the app's main sources reported 6 warnings. Two were fixed (an unnecessary safe call and a redundant `Unit`). The other four are deprecation notices from Android and Compose APIs.
- **Dead code removed.** Declarations that were referenced nowhere were deleted: 34 Kotlin functions, properties and constants, one vendored class file (`CanvasBackdrop.kt`), 216 unused imports, and in the agent two unused AES-GCM helper functions and 8 unused exports. The app tests (175) and agent tests (28) pass after the removal, and the debug APK builds.
- **Unused resources removed.** 64 unused string entries across the English, Hindi and Telugu files, plus one unused drawable.
- **Compatibility fix.** `PackageInfo.longVersionCode` needs API 28 while the app supports API 26. It now goes through `PackageInfoCompat`.
- **Documentation corrected.** README, `docs/SETUP.md` and `docs/ARCHITECTURE.md` were brought in line with version 1.3.8 and the actual cipher used for sync.
- **Android Lint** (`./gradlew :app:lintDebug`) still reports findings that were not changed in this pass: Compose guidance about reading `LocalContext`, `UseKtx` suggestions, spelling and plural suggestions, an `AppLinkUrlError` on the OAuth redirect (a custom scheme with no host, by design), and a deprecated `startActivityAndCollapse` call in the Quick Settings tile. Lint does not pass cleanly.

## Screenshots

56 screenshots captured from an emulator and a physical phone are in `store-shots/raw/`. A selection is shown in Appendix A of the documentation PDF.

## Release history

| Version | Date | Commit |
|---|---|---|
| 1.1.0 | 2026-12-06 | a7b7a89 |
| 1.1.1 | 2026-12-19 | 1418208 |
| 1.1.2 | 2026-12-19 | 9e850a6 |
| 1.2.0 | 2026-12-19 | a8f82e4 |
| 1.2.1 | 2026-12-19 | 8e2ecf7 |
| 1.3.0 | 2026-12-19 | 7965454 |
| 1.3.1 | 2026-12-19 | d609925 |
| 1.3.2 | 2026-12-19 | be92cbb |
| 1.3.3 | 2026-12-19 | eeec5b0 |
| 1.3.4 | 2026-12-20 | 3d22a85 |
| 1.3.5 | 2026-12-20 | 7279cb6 |
| 1.3.6 | 2026-12-20 | 6dbc6c6 |
| 1.3.7 | 2026-12-20 | a981352 |
| 1.3.8 | 2026-12-20 | a28c262 |

Run `git log --oneline` for the full history.

## Not covered here

- The instrumented tests were not run, and no cloud sign-in, Google sign-in or backup round trip was tested against a live Supabase project.
- The release APK size and runtime performance were not measured.
