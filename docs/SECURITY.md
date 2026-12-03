# Security Model & Cryptography

Tokito is designed around local-first processing: notifications, documents, and AI inference stay on the device. External network calls occur only for optional model downloads (Hugging Face), optional Google Safe Browsing URL lookups, and optional encrypted backups.

## On-Device Data Protection

- **Hardware-Backed Vault (`Vault.kt`)**:
  - Uses Google Tink `AES256_GCM` with keys managed in Android Keystore (`android-keystore://`).
  - Document files and `IdentityStore` (`identity.bin`) are sealed with Associated Authenticated Data (AAD) bound to each filename.
- **Biometric Gate & Screen Shield (`AppLock.kt`)**:
  - Sensitive screens (`ProfileScreen`, `DocumentViewerScreen`) and `TokitoAutofillService` require `BiometricPrompt` authentication and apply `WindowManager.LayoutParams.FLAG_SECURE` via `SecureScreen()` to block screenshots and recent-apps previews.
  - `IdentityStore` is invalidated when the app backgrounds (`ON_STOP`).

## Link & Message Threat Detection

- **Local URL Hygiene (`LinkScanner.kt`)**:
  - Runs offline at 0 ms network latency: detects `@` userinfo tricks, raw IP hosts, punycode/IDN homographs, Levenshtein brand typosquatting, and deceptive `upi://pay` collect requests.
- **Google Safe Browsing (`SafeBrowsingClient.kt`)**:
  - Enabled only when `SAFE_BROWSING_API_KEY` is configured in `local.properties`. Only the URL is sent to Google; `Unavailable` results are not cached so transient offline states recover automatically.
- **Prompt Injection & Scam Vectors**:
  - `PromptInjectionGuard` runs `sec_guard.tflite` (falling back to regex anchors if the native interpreter is unavailable) before LLM extraction.
  - `ThreatVectorClassifier` scores incoming text against scam anchor embeddings using `Model2VecEmbedder`.

## Zero-Knowledge Encrypted Backup (`BackupCrypto.kt`)

- **Key Derivation**: `PBKDF2-HMAC-SHA256` with `600,000` iterations and a 16-byte random salt.
- **Stream Encryption**: `AES-GCM` in 1 MiB chunks (`STREAM` construction) with a random 7-byte nonce prefix, per-chunk counter, and final-chunk flag to prevent chunk reordering, dropping, or truncation.
- **Server Blindness**: The backup password and derived key never leave the device. `backend/` stores only ciphertext in GridFS and public KDF parameters (`formatVersion`, `kdf`, `kdfIterations`, `kdfSalt`, `sha256`, `device`).

## Known Boundaries

- **Backend Auth Mode**: In `backend/src/server.js`, if `FIREBASE_PROJECT_ID` is unset, `requireAuth` falls back to a shared `'local_user'` identity for local development. `Backend.kt` currently does not attach a bearer token, so production deployments requiring per-user isolation must configure client auth tokens alongside `FIREBASE_PROJECT_ID`.
- **Android Keystore Scope**: `BackupManager` excludes `backup-key.bin` from backup archives so a restored device keeps its own backup key, while `Vault` files are re-encrypted under the backup master password during transit.
