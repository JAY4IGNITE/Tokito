# Tokito Architecture

Tokito is an on-device Android personal assistant and security sentry (API 26+) built with Jetpack Compose, Room, TFLite, MediaPipe GenAI, and Google Tink, paired with an optional zero-knowledge encrypted backup service.

## Repository Layout

```text
Tokito/
├── app/                         Android application (Kotlin, Jetpack Compose, Room)
│   └── src/main/
│       ├── assets/models/       Bundled Model2Vec weights/vocab and TFLite guard model
│       └── java/com/teamtokito/tokito/
│           ├── MainActivity.kt  Compose host, TokitoNavHost, VoiceUiHolder, AppMenuActions
│           ├── TokitoApp.kt     Async database, ModelCatalog, embedder, and LLM warmup
│           ├── account/         Supabase session (SessionManager.kt) and backup storage client (Backend.kt)
│           ├── automation/      Action registry/executor, app launcher, intent dispatcher, reminders
│           ├── backup/          Client-side STREAM AES-GCM crypto and backup orchestration
│           ├── db/              Room AppDatabase (v6), entities, and DAOs
│           ├── documents/       OCR document intake, IdParser (Verhoeff), encrypted IdentityStore
│           ├── models/          ModelCatalog (one bundled model), BundledModel (copies it out of the APK on first start), LAYA
│           ├── security/        LinkScanner, SafeBrowsingClient, PromptInjectionGuard, ThreatVectorClassifier, Vault, AppLock
│           ├── services/        NotificationCaptureService, ExtractionEngine, ImportanceScorer, SpeechToTextManager, TtsEngine, Accessibility, Autofill
│           ├── ui/              Compose screens, Liquid Glass components, floating tab bar, voice overlay, theme
│           │   ├── components/  Design tokens, TokitoLogo, LargeTitleScaffold, InsetList, AppMenu, Glass, VoiceOverlay, VoiceWaveVisuals, backdrop/, floatingtabbar/
│           │   ├── screens/     TodayScreen, AskScreen, LibraryScreen, HistoryScreen, SettingsScreen, AppearanceScreen, PermissionsOnboardingScreen, BackupScreen, LockScreen, SplashScreen
│           │   ├── settings/    ProfileScreen, DocumentViewerScreen
│           │   └── theme/       TokitoColors (Terracotta Teal / Warm Cream / Obsidian), TokitoThemeConfig, Type, Theme
│           └── vision/          VisualContextExtractor for camera OCR queries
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
   - `LayaDecisionEngine` answers category, urgency and threat questions from example messages (compared by Model2Vec meaning) plus exact word cues, with conformal prediction sets. `LayaAccuracyTest` measures it on labelled messages.
   - `ExtractionEngine` extracts structured tasks (`what`, `when`, `who`, `category`, `urgency`) via the bundled Qwen 3.5 0.8B (mixed 4/8-bit) model, run by LiteRT-LM or the built-in `ruleBased` extractor.
   - `ImportanceScorer` ranks actionable items and persists `CapturedEvent` and `Task` rows.

## UI, Liquid Glass & Voice Architecture

- **Navigation & Predictive Back (`TokitoNavHost`)**:
  - Uses explicit `enter`, `exit`, `popEnter`, `popExit`, `predictivePopEnterTransition`, and `predictivePopExitTransition` cubic-bezier glides with `sizeTransform = { null }`, avoiding `DefaultNavTransitions` page-shrinking (`scaleOut`) on system back presses.
  - Sub-screens use `NavHostController.safePopFrom(entry)` and rely directly on `NavHost`'s back stack handler instead of nested `BackHandler` overrides.
- **Liquid Glass & Scaffolds**:
  - `LargeTitleScaffold` isolates per-screen `HazeState` and `LayerBackdrop` inside `LocalGlass` (`onDetach` guarded in `LayerBackdropModifier`), renders a cached dot-matrix `ArchitecturalBackdrop`, aligns top bar chrome on a `16.dp` horizontal gutter, and supports sticky docked footers (`PermissionsOnboardingScreen`, `ModelSetupScreen`) above system navigation bars.
  - `AppMenuButton` renders the user's `Avatar` initial (or `AppleSymbols.Person` profile glyph) in the top-right bar across `Today`, `Ask`, and `Library`, opening `Personal details`, `Backup`, `Appearance & Glass`, and `Settings`.
  - `DarkTokitoColors` uses true Pure Black OLED backgrounds (`#000000` / `#090E12` / `#101A20`) paired with burnt terracotta (`#D96B2B` / `#E57F42`) and deep teal (`#0F2E35`), alongside `LightTokitoColors` on warm cream (`#F7EFE6`).
- **Voice Assistant Overlay & Single-Tap STT**:
  - `VoiceOverlay` pairs a dark floating dock pill (`[ +  Ask Tokito  (📷)  (🎙)  |||| ]`) and Live Camera preview with `VoiceWaveVisuals.kt`.
  - `GeminiWavyEdgeCanvas` precomputes rounded `42.dp` U-perimeter geometry (`PerimeterGeometry`) and caches rotating `SweepGradient` + `RadialGradient` shaders with `BlendMode.DstIn` top alpha feathering for zero-allocation 60/120fps motion. Waves, expanding `MicOrbAuraRing` ripples, `ThinkingDotsGlyph`, and `GeminiLiveBarsGlyph` adapt cleanly across `LISTENING`, `THINKING`, `SPEAKING`, and `RESULT` states.
  - `SpeechToTextManager` uses a single explicit session per mic tap (`currentSessionId` guard, 6500 ms initial window, zero auto-restart chime loops) and `VoiceUiHolder` isolates 60 Hz RMS/transcript updates from `TokitoNavHost`.
- **Startup Warmup & Memory Management**:
  - `TokitoApp.onCreate` asynchronously warms Room, `ModelCatalog`, `Model2VecEmbedder`, and `ExtractionEngine` off the main thread, and `onTrimMemory` unloads inference weights at `ComponentCallbacks2.TRIM_MEMORY_BACKGROUND`.

## Identity Vault & Autofill

- `DocumentIntake` reads images or PDFs via ML Kit `TextRecognition` and `IdParser` (including Verhoeff checksum validation for Aadhaar numbers).
- `Vault` seals documents and `IdentityStore` (`identity.bin`) with Google Tink `AES256_GCM` backed by Android Keystore.
- `TokitoAutofillService` + `AutofillUnlockActivity` gate credential release behind `AppLock` (`BiometricPrompt`).

## Zero-Knowledge Backup

- `BackupManager` checkpoints the Room database (`AppDatabase.checkpointWal`), bundles it with decrypted `Vault` entries into a ZIP, and encrypts it with `BackupCrypto` (`PBKDF2-HMAC-SHA256` + `STREAM AES-GCM` in 1 MiB chunks).
- `Backend` uploads the `.chtb` ciphertext to the private Supabase Storage bucket `backups` (`<uid>/b.bin`) with public KDF metadata beside it (`<uid>/m.json`).

## Phase 2 additions

- `sync/` (phone) and `agent/` (laptop): pairing by QR, mDNS discovery (`_tokito._tcp`), XChaCha20-Poly1305 messages with Ed25519-signed envelopes,
  replay protection (nonce and timestamp), blocked domains written to the laptop's hosts file in the same request.
- `security/Rbac.kt`, `AuditLog.kt`, `Privacy.kt`, `ThreatReview.kt`: roles, an audit trail of hashed targets, a switch that
  keeps message text off the phone, and the false-positive review with trusted senders.
- `ml/` and `app/src/main/assets/models/phish/`: the two TFLite models, their training code and measured results.
- `ui/AppLanguage.kt` and `ui/T.kt`: the language switch (English, Telugu, Hindi) and a string lookup that works anywhere.
