# Security Model & Cryptography

Tokito is designed around local-first processing: notifications, documents, and AI inference stay on the device. External network calls occur only for optional encrypted backups and for Gmail when the user connects it. Links, QR codes, documents, chat and the AI model never use the network.

## On-Device Data Protection

- **Hardware-Backed Vault (`Vault.kt`)**:
  - Uses Google Tink `AES256_GCM` with keys managed in Android Keystore (`android-keystore://`).
  - Document files and `IdentityStore` (`identity.bin`) are sealed with Associated Authenticated Data (AAD) bound to each filename.
- **Biometric Gate & Screen Shield (`AppLock.kt`)**:
  - Sensitive screens (`ProfileScreen`, `DocumentViewerScreen`) and `TokitoAutofillService` require `BiometricPrompt` authentication and apply `WindowManager.LayoutParams.FLAG_SECURE` via `SecureScreen()` to block screenshots and recent-apps previews.
  - `IdentityStore` is invalidated when the app backgrounds (`ON_STOP`).

## Link & Message Threat Detection

- **Local URL Hygiene (`LinkScanner.kt`)**:
  - Runs offline at 0 ms network latency: detects `@` userinfo tricks, raw IP hosts, punycode/IDN homographs, Levenshtein brand typosquatting, and `upi://collect` requests, brand names glued into longer domains, and sign-in pages hosted on open publishing sites.
- **Offline threat list (`ThreatHostList.kt`)**:
  - A snapshot of known phishing hosts (Phishing.Database, ~390,000 hosts, dated 2026-12-18) ships in `assets/security/threat-hosts.bin` as sorted 8-byte SHA-256 prefixes and is checked with a binary search. No link is ever sent to any server. Rebuild it with `node scripts/build-threat-hosts.js <list.txt>`; it is a snapshot, so the heuristics above still judge every link alone.
- **Prompt Injection & Scam Vectors**:
  - `PromptInjectionGuard` runs `sec_guard.tflite` (falling back to regex anchors) on captured notifications before LLM extraction. It does not yet screen email bodies, chat input or documents.
  - `EmailThreatScanner` scores each inbox message (failed SPF/DKIM/DMARC, forged display names, links whose text and target differ, dangerous links, scam wording) and `EmailThreatNotifier` alerts on likely phishing. Only inbox mail is judged.
  - `ThreatVectorClassifier` scores incoming text against scam anchor embeddings using `Model2VecEmbedder`.

## Zero-Knowledge Encrypted Backup (`BackupCrypto.kt`)

- **Key Derivation**: `PBKDF2-HMAC-SHA256` with `600,000` iterations and a 16-byte random salt.
- **Stream Encryption**: `AES-GCM` in 1 MiB chunks (`STREAM` construction) with a random 7-byte nonce prefix, per-chunk counter, and final-chunk flag to prevent chunk reordering, dropping, or truncation.
- **Server Blindness**: The backup password and derived key never leave the device. Supabase Storage holds only ciphertext and public KDF parameters (`formatVersion`, `kdf`, `kdfIterations`, `kdfSalt`, `sha256`). The device name is not uploaded.

## Known Boundaries

- **Backup access**: `Backend.kt` sends the signed-in user's Supabase access token. Storage policies (`website/supabase/storage.sql`) allow each user only their own folder. The session itself is sealed in the Vault and excluded from backups.
- **Android Keystore Scope**: `BackupManager` excludes `backup-key.bin` from backup archives so a restored device keeps its own backup key, while `Vault` files are re-encrypted under the backup master password during transit.
- **Database encryption**: the whole Room database (cached mail, captured notifications, chat, tasks) is encrypted with SQLCipher (AES-256). The passphrase is random and sealed in the Vault, so the file is unreadable off this phone. The assistant's custom prompt is kept in the Vault; plain preferences hold only settings (theme, toggles), the account id and one-use mail sign-in state. Message, reminder and question text is not written to the system log. An existing plain database is converted on first start after the update, checked table by table, and the plain copy is overwritten and deleted. If conversion fails the app keeps the plain database and retries next start. Backups carry a plain copy protected by the backup password; the database key is never backed up.
- **Language model**: Qwen 3.5 0.8B ships inside the APK (checked against its SHA-256 when the app is built), so Tokito never downloads a model at runtime.
