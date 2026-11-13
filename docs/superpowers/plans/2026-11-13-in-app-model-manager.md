# In-App AI Model Manager & Installer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Provide an in-app offline model manager screen allowing users to browse, download (via Hugging Face with bundled `HF_TOKEN`), monitor progress with strict RAM/battery safeguards, activate, and delete on-device MediaPipe models directly within Tokito.

**Architecture:** Model metadata and storage states are managed by `ModelCatalog`. A non-blocking streaming downloader (`ModelDownloadManager`) streams model weights in fixed 64 KiB chunks directly to private app storage (`context.filesDir/models/`) with 250 ms throttled UI progress updates. `ExtractionEngine` is enhanced with dynamic model path resolution and native memory release for zero-leak model hot-swapping. A responsive Jetpack Compose screen (`ModelManagerScreen`) exposes the UI, wired into Navigation, Settings, AI Lab, and Ask screens.

**Tech Stack:** Kotlin 2.4, Jetpack Compose (Material 3), Google MediaPipe GenAI (`tasks-genai:0.10.14`), Kotlin Coroutines (`StateFlow`), Android HttpURLConnection.

**Spec:** [docs/superpowers/specs/2026-11-13-in-app-model-manager-design.md](file:///D:/Hackathons/HackWithAditya/Tokito/docs/superpowers/specs/2026-11-13-in-app-model-manager-design.md)

## Global Constraints
- Target SDK: 37, Min SDK: 26, JVM 17.
- Zero heap spikes: fixed 64 KiB streaming buffer (`ByteArray(65536)`) directly to disk.
- At most one `LlmInference` native session loaded in memory at any time.
- All file I/O contained in app-private sandbox `context.filesDir/models/`.
- Offline Rule-Based Regex (0 MB) engine is always available as fallback.

## Review Focus
1. **Network Interruption / Aborted Download:** An aborted download must delete its `.tmp` file immediately so invalid partial bytes are never loaded by MediaPipe.
2. **Double Model Load Memory Leak:** Activating a new model must completely close and null out the existing `LlmInference` instance before creating a new one to prevent native OOM crashes.
3. **Missing or Expired Hugging Face Token:** If `BuildConfig.HF_TOKEN` is blank or invalid, the download error must present a clean, actionable user message rather than crashing the app.
4. **Concurrent Download Requests:** Initiating a download while another is in progress must reject or queue gracefully without spawning redundant streaming threads.
5. **Storage Space Exhaustion:** If available disk space is less than the model's required size (~1.4 GB), the download must refuse to start before writing any bytes.

---

### Task 1: Gradle Build Configuration & Hugging Face Token Integration

**Files:**
- Modify: `Tokito/app/build.gradle.kts`
- Modify: `Tokito/local.properties` (or read template)
- Test: `Tokito/app/src/test/java/com/teamtokito/tokito/ModelConfigTest.kt`

**Interfaces:**
- Produces: `BuildConfig.HF_TOKEN` (String) accessible in Android source code.

- [ ] **Step 1: Write the test verifying `BuildConfig.HF_TOKEN` availability**
Create `app/src/test/java/com/teamtokito/tokito/ModelConfigTest.kt` asserting that `BuildConfig` exposes an `HF_TOKEN` string property.

- [ ] **Step 2: Run test to verify it fails**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests com.teamtokito.tokito.ModelConfigTest`
Expected: Compilation failure or missing field error.

- [ ] **Step 3: Update `app/build.gradle.kts`**
Add `buildConfigField("String", "HF_TOKEN", "\"${localProperties.getProperty("HF_TOKEN") ?: ""}\"")` in `defaultConfig`.

- [ ] **Step 4: Run test to verify it passes**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests com.teamtokito.tokito.ModelConfigTest`
Expected: PASS.

- [ ] **Step 5: Commit changes**
```bash
git add app/build.gradle.kts app/src/test/java/com/teamtokito/tokito/ModelConfigTest.kt
git commit -m "build: add HF_TOKEN build config field for model downloading"
```

---

### Task 2: Model Catalog & Storage Abstraction

**Files:**
- Create: `Tokito/app/src/main/java/com/teamtokito/tokito/models/ModelCatalog.kt`
- Test: `Tokito/app/src/test/java/com/teamtokito/tokito/ModelCatalogTest.kt`

**Interfaces:**
- Produces: 
  - `data class ModelItem(val id: String, val name: String, val params: String, val quant: String, val sizeBytes: Long, val downloadUrl: String, val description: String, val isRecommended: Boolean)`
  - `object ModelCatalog`: `val models: List<ModelItem>`, `fun getModelDir(context: Context): File`, `fun getModelFile(context: Context, id: String): File`, `fun isInstalled(context: Context, id: String): Boolean`, `fun getActiveModelId(context: Context): String`, `fun setActiveModelId(context: Context, id: String)`

- [ ] **Step 1: Write the failing unit tests for `ModelCatalog`**
Test model definitions, file resolution, active model persistence in SharedPreferences, and installation detection.

- [ ] **Step 2: Run test to verify it fails**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests com.teamtokito.tokito.ModelCatalogTest`
Expected: FAIL with unresolved reference `ModelCatalog`.

- [ ] **Step 3: Implement `ModelCatalog.kt`**
Define catalog entries for Gemma 1.1 2B IT, Gemma 2B IT, Phi-2, and Rule-Based NLP. Provide file path helper methods and preferences storage for the active model ID.

- [ ] **Step 4: Run test to verify it passes**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests com.teamtokito.tokito.ModelCatalogTest`
Expected: PASS.

- [ ] **Step 5: Commit changes**
```bash
git add app/src/main/java/com/teamtokito/tokito/models/ModelCatalog.kt app/src/test/java/com/teamtokito/tokito/ModelCatalogTest.kt
git commit -m "feat(models): implement ModelCatalog and storage directory resolution"
```

---

### Task 3: Streaming Model Download Manager with RAM & Battery Guardrails

**Files:**
- Create: `Tokito/app/src/main/java/com/teamtokito/tokito/models/ModelDownloadManager.kt`
- Test: `Tokito/app/src/test/java/com/teamtokito/tokito/ModelDownloadManagerTest.kt`

**Interfaces:**
- Consumes: `ModelCatalog`
- Produces:
  - `sealed interface DownloadState { data object Idle : DownloadState; data class Downloading(val modelId: String, val bytesRead: Long, val totalBytes: Long, val progress: Float, val speedBytesPerSec: Long) : DownloadState; data class Completed(val modelId: String) : DownloadState; data class Error(val modelId: String, val message: String) : DownloadState }`
  - `object ModelDownloadManager`: `val downloadState: StateFlow<DownloadState>`, `suspend fun startDownload(context: Context, model: ModelItem, token: String = BuildConfig.HF_TOKEN): Boolean`, `fun cancelDownload()`, `fun deleteModel(context: Context, modelId: String): Boolean`

- [ ] **Step 1: Write unit tests for `ModelDownloadManager` state machine and cancellation**
Write tests validating download state transitions, `.tmp` cleanup on cancellation, and deletion handling.

- [ ] **Step 2: Run test to verify it fails**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests com.teamtokito.tokito.ModelDownloadManagerTest`
Expected: FAIL.

- [ ] **Step 3: Implement `ModelDownloadManager.kt`**
Implement authenticated HTTP streaming with `ByteArray(65536)` fixed buffer, redirect following, 250 ms UI state throttling, atomic file rename upon completion (`.tmp` -> `.bin`), and error cleanup.

- [ ] **Step 4: Run test to verify it passes**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests com.teamtokito.tokito.ModelDownloadManagerTest`
Expected: PASS.

- [ ] **Step 5: Commit changes**
```bash
git add app/src/main/java/com/teamtokito/tokito/models/ModelDownloadManager.kt app/src/test/java/com/teamtokito/tokito/ModelDownloadManagerTest.kt
git commit -m "feat(models): implement ModelDownloadManager with streaming buffers and battery safeguards"
```

---

### Task 4: Dynamic Model Loading & Hot-Swapping in ExtractionEngine

**Files:**
- Modify: `Tokito/app/src/main/java/com/teamtokito/tokito/services/ExtractionEngine.kt`
- Modify: `Tokito/app/src/main/java/com/teamtokito/tokito/TokitoApp.kt`
- Test: `Tokito/app/src/test/java/com/teamtokito/tokito/ExtractionEngineDynamicTest.kt`

**Interfaces:**
- Consumes: `ModelCatalog`
- Produces:
  - `ExtractionEngine.switchModel(modelPath: String?, modeLabel: String): Boolean`
  - Dynamic model path resolution on startup (checks `ModelCatalog.getActiveModelFile()` before fallback).

- [ ] **Step 1: Write unit test for dynamic model resolution and switching**
Assert that setting a null or invalid path switches mode gracefully to Rule-based Regex without crashing.

- [ ] **Step 2: Run test to verify it fails**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests com.teamtokito.tokito.ExtractionEngineDynamicTest`
Expected: FAIL.

- [ ] **Step 3: Update `ExtractionEngine.kt` and `TokitoApp.kt`**
Update `ExtractionEngine` initialization to check `ModelCatalog` active model. Add `switchModel()` method that synchronizes on `mutex`, unloads the previous `llmInference`, and initializes the new model path.

- [ ] **Step 4: Run test to verify it passes**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests com.teamtokito.tokito.ExtractionEngineDynamicTest`
Expected: PASS.

- [ ] **Step 5: Commit changes**
```bash
git add app/src/main/java/com/teamtokito/tokito/services/ExtractionEngine.kt app/src/main/java/com/teamtokito/tokito/TokitoApp.kt
git commit -m "feat(ai): support dynamic model path resolution and runtime engine hot-swapping"
```

---

### Task 5: Model Manager Screen UI (Jetpack Compose)

**Files:**
- Create: `Tokito/app/src/main/java/com/teamtokito/tokito/ui/screens/ModelManagerScreen.kt`
- Modify: `Tokito/app/src/main/java/com/teamtokito/tokito/ui/components/InsetList.kt` (if needed for model rows)

**Interfaces:**
- Consumes: `ModelCatalog`, `ModelDownloadManager`, `ExtractionEngine`
- Produces: `@Composable fun ModelManagerScreen(onBack: () -> Unit)`

- [ ] **Step 1: Build `ModelManagerScreen` composable**
  - Storage summary card displaying internal space used by Tokito models vs free device space.
  - Active model indicator pill.
  - Card list of models (Gemma 1.1 2B, Gemma 2B, Phi-2, Rule-Based Engine).
  - Model status badge ("Active", "Installed", "Available").
  - Download progress bar with percentage, downloaded MBs, and Cancel button when downloading.
  - 1-tap "Activate" button for installed models.
  - 1-tap "Delete" confirmation dialog to safely reclaim disk space.

- [ ] **Step 2: Verify Compose preview / build compilation**
Run: `.\gradlew.bat :app:assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit changes**
```bash
git add app/src/main/java/com/teamtokito/tokito/ui/screens/ModelManagerScreen.kt
git commit -m "feat(ui): add ModelManagerScreen Jetpack Compose UI"
```

---

### Task 6: Navigation Wiring & Screen Integration

**Files:**
- Modify: `Tokito/app/src/main/java/com/teamtokito/tokito/MainActivity.kt`
- Modify: `Tokito/app/src/main/java/com/teamtokito/tokito/ui/screens/SettingsScreen.kt`
- Modify: `Tokito/app/src/main/java/com/teamtokito/tokito/ui/screens/AiLabScreen.kt`
- Modify: `Tokito/app/src/main/java/com/teamtokito/tokito/ui/screens/AskScreen.kt`

**Interfaces:**
- Adds `Routes.MODELS = "models"` in `MainActivity.kt`.
- Links to `Routes.MODELS` from:
  1. `SettingsScreen`: Under "Intelligence & Privacy" section ("AI Models & Offline Weights").
  2. `AiLabScreen`: Header link button ("Switch / Download Models").
  3. `AskScreen`: Subtle install pill when running in rule-based fallback mode.

- [ ] **Step 1: Add route and composable destination in `MainActivity.kt`**
Add `Routes.MODELS` and register `composable(Routes.MODELS) { ModelManagerScreen(onBack = { navController.popBackStack() }) }`.

- [ ] **Step 2: Connect entry point in `SettingsScreen.kt`**
Add an `InsetRow` under Intelligence settings opening the Model Manager screen with active model badge.

- [ ] **Step 3: Connect entry point in `AiLabScreen.kt` and `AskScreen.kt`**
Add direct navigation action to open the model manager from AI Lab and Ask.

- [ ] **Step 4: Verify full project compilation and unit tests**
Run: `.\gradlew.bat :app:testDebugUnitTest`
Expected: ALL TESTS PASS.

- [ ] **Step 5: Commit changes**
```bash
git add app/src/main/java/com/teamtokito/tokito/MainActivity.kt app/src/main/java/com/teamtokito/tokito/ui/screens/SettingsScreen.kt app/src/main/java/com/teamtokito/tokito/ui/screens/AiLabScreen.kt app/src/main/java/com/teamtokito/tokito/ui/screens/AskScreen.kt
git commit -m "feat(nav): integrate ModelManagerScreen into Settings, AI Lab, and Ask flows"
```

---

### Task 7: Full System Verification & Profiler Sanity Check

**Files:**
- Verify: Full test suite passing
- Verify: Documentation updated

- [ ] **Step 1: Run comprehensive test suite**
Run: `.\gradlew.bat test`
Expected: BUILD SUCCESSFUL with 0 failures.

- [ ] **Step 2: Update feature documentation in [TOKITO_FEATURES.md](file:///D:/Hackathons/HackWithAditya/TOKITO_FEATURES.md)**
Record the newly implemented In-App Model Manager feature in the project's feature catalogue.

- [ ] **Step 3: Final commit**
```bash
git add TOKITO_FEATURES.md
git commit -m "docs: update Tokito features list with in-app model manager"
```
