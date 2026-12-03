# Tokito Architecture

Tokito is an on-device Android personal assistant and security sentry (API 26+) paired with an optional zero-knowledge encrypted backup service.

## Repository Layout

```text
Tokito/
├── app/                         Android application (Kotlin, Jetpack Compose, Room)
│   └── src/main/
│       ├── assets/models/       Bundled Model2Vec weights/vocab and TFLite guard model
│       └── java/com/teamtokito/tokito/
│           ├── account/         HTTP client for the backup service (Backend.kt)
│           ├── automation/      Action registry/executor, app launcher, intent dispatcher, reminders
│           ├── backup/          Client-side STREAM AES-GCM crypto and backup orchestration
│           ├── cactus/          On-device model file checks and wrappers (CactusEngine, MirageVLM, WhistleSTT)
│           ├── db/              Room AppDatabase (v6), entities, and DAOs
│           ├── documents/       OCR document intake, IdParser (Verhoeff), encrypted IdentityStore
│           ├── models/          ModelCatalog, ModelDownloadManager, SmartModelRouter, LAYA engine
│           ├── security/        LinkScanner, SafeBrowsingClient, PromptInjectionGuard, ThreatVectorClassifier, Vault, AppLock
│           ├── services/        NotificationCaptureService, ExtractionEngine, ImportanceScorer, STT/TTS, Accessibility, Autofill
│           ├── ui/              Compose screens, components, and theme
│           └── vision/          VisualContextExtractor for camera OCR queries
├── backend/                     Node.js / Express 5 encrypted backup server (MongoDB GridFS)
├── branding/                    Tokito SVG and PNG icon assets
└── docs/                        Project architecture, security, and setup documentation
```

## On-Device Notification & AI Pipeline

1. **Capture & Deduplication**: `NotificationCaptureService` listens for incoming notifications, ignores system/self packages, hashes `(packageName, text)` via `DeduplicationEngine`, and records unique notifications in Room (`notifications` table).
2. **Security Screening**:
   - URLs in notifications are scanned locally by `LinkScanner` and optionally checked via `SafeBrowsingClient`; dangerous links trigger `LinkGuardNotifier`.
   - `PromptInjectionGuard` (`sec_guard.tflite` with regex fallback) screens for prompt-injection payloads.
   - `ThreatVectorClassifier` compares 64-dim `Model2VecEmbedder` embeddings against scam centroids (digital arrest, electricity disconnection, part-time job fraud, malicious APK updates).
3. **Filtering & Extraction**:
   - `NotificationFilter` gates non-actionable messages before inference.
   - `LayaDecisionEngine` classifies category and urgency using Model2Vec similarity and conformal prediction sets.
   - `ExtractionEngine` extracts structured tasks (`what`, `when`, `who`, `category`, `urgency`) via an installed MediaPipe `LlmInference` model or the built-in `ruleBased` extractor.
   - `ImportanceScorer` ranks actionable items and persists `CapturedEvent` and `Task` rows.

## Identity Vault & Autofill

- `DocumentIntake` reads images or PDFs via ML Kit `TextRecognition` and `IdParser` (including Verhoeff checksum validation for Aadhaar numbers).
- `Vault` seals documents and `IdentityStore` (`identity.bin`) with Google Tink `AES256_GCM` backed by Android Keystore.
- `TokitoAutofillService` + `AutofillUnlockActivity` gate credential release behind `AppLock` (`BiometricPrompt`).

## Zero-Knowledge Backup

- `BackupManager` checkpoints the Room database (`AppDatabase.checkpointWal`), bundles it with decrypted `Vault` entries into a ZIP, and encrypts it with `BackupCrypto` (`PBKDF2-HMAC-SHA256` + `STREAM AES-GCM` in 1 MiB chunks).
- `Backend` uploads the `.chtb` ciphertext to `backend/` (`/v1/backup`), which stores only encrypted bytes and public KDF metadata in MongoDB GridFS.
