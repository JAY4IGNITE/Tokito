# Tokito (`v1.1.0`)

**On-Device AI Assistant & Security Sentry for Android**

Tokito captures notifications, extracts commitments, protects links and messages, and stores identity documents in a hardware-backed encrypted vault—running inference locally on Android (API 26+) with a Terracotta Teal Liquid Glass UI (`#0F2E35` / `#D96B2B` / `#F7EFE6` / `#0B1217`), voice-reactive assistant overlay, and optional zero-knowledge cloud backups.

---

## Core Capabilities

- **Notification Capture & Task Extraction**: `NotificationCaptureService` deduplicates incoming notifications, filters noise (`NotificationFilter`), classifies category/urgency (`LayaDecisionEngine`), and extracts tasks using an on-device MediaPipe LLM (`ExtractionEngine`) or built-in rule-based fallback.
- **On-Device Security Screening**:
  - `PromptInjectionGuard` (`sec_guard.tflite`) screens untrusted text before LLM extraction.
  - `ThreatVectorClassifier` (`Model2VecEmbedder`) flags known scam patterns (digital arrest, electricity disconnection, job fraud, malicious APK updates).
  - `LinkScanner`, `SafeBrowsingClient`, and `LinkGuardActivity` inspect tapped URLs and `upi://` links before forwarding to a browser.
- **Hardware-Sealed Identity Vault & Autofill**: Scans ID documents with ML Kit OCR and `IdParser` (including Verhoeff checksum validation for Aadhaar), seals them with Google Tink (`AES256_GCM` + Android Keystore) in `Vault`, and gates `TokitoAutofillService` behind `BiometricPrompt` (`AppLock`).
- **Assistant, Voice & Camera Vision**: `AssistantIntentDispatcher`, `ActionExecutor`, `SpeechToTextManager` (single-tap listening sessions), `TtsEngine`, `VisualContextExtractor`, `AskScreen` (`Instant Mode` local chat), and `VoiceOverlay` (floating pill dock, voice-reactive perimeter waves, expanding mic orb ripples, and thinking indicator) handle local queries, reminders, app launches, and camera OCR questions.
- **Liquid Glass UI & Navigation**: Brand-matched Terracotta Teal / Warm Cream / Obsidian themes (`TokitoColors`), per-scaffold frosted `GlassSurface` + `FloatingTabBar`, Profile/Avatar quick menu (`AppMenu`), `HistoryScreen` clear workflow, and non-minimizing predictive-back transitions (`TokitoNavHost`).
- **Zero-Knowledge Encrypted Backup**: `BackupCrypto` encrypts Room + Vault snapshots client-side with `PBKDF2-HMAC-SHA256` (600,000 rounds) and `STREAM AES-GCM` (1 MiB chunks), stored as opaque ciphertext in MongoDB GridFS by `backend/`.

---

## Project Structure

- `app/` — Android application (Kotlin, Jetpack Compose, Room, MediaPipe GenAI, TFLite, Tink)
- `backend/` — Express 5 + MongoDB GridFS backup server
- `branding/` — SVG and PNG app icon assets
- `docs/` — [Architecture](docs/ARCHITECTURE.md), [Security Model](docs/SECURITY.md), and [Setup Guide](docs/SETUP.md)

---

## Quick Start

### Android

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

Optional API keys (`BACKEND_URL`, `SAFE_BROWSING_API_KEY`, `HF_TOKEN`) go in `local.properties`. See [docs/SETUP.md](docs/SETUP.md) for full details.

### Backup Backend (Optional)

```bash
cd backend
npm install
npm test
npm start
```

---

## Documentation

- [Architecture Overview](docs/ARCHITECTURE.md)
- [Security & Cryptography](docs/SECURITY.md)
- [Developer Setup & Build Guide](docs/SETUP.md)
