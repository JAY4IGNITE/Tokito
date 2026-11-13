# Tokito In-App AI Model Manager & Installer — Design Specification

**Date:** 2026-11-13  
**Status:** Pending Approval  
**Target:** Tokito Native Android App (`com.teamtokito.tokito`)  

---

## 1. Intent & Purpose

Currently, running on-device LLM inference in Tokito requires developers or technical users to manually push weights (`gemma.bin`) over USB using `adb push ... /data/local/tmp/`. This creates severe friction for everyday users and non-technical evaluators.

This feature adds an **In-App AI Model Downloader & Manager Screen** (`ModelManagerScreen`) directly into Tokito. Users can browse a catalog of supported offline models, download their chosen model with 1-tap using a securely bundled Hugging Face credential (`BuildConfig.HF_TOKEN`), monitor progress in real time, switch active models, or delete stored weights to free internal storage.

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals
- **1-Tap Direct Download:** Download supported offline model weights directly to the app's private files directory (`context.filesDir/models/`) over authenticated HTTPS.
- **Battery & RAM Safeguards:**
  - Streaming I/O uses a fixed 64 KiB buffer directly to disk; zero buffering of model gigabytes in RAM.
  - Downloads run as an efficient, interruptible coroutine job that yields CPU cycles.
  - Strictly enforce that **at most one** LLM instance resides in RAM at any time; switching or unloading explicitly releases native MediaPipe memory before loading a new model.
- **Model Management:** View installed vs. available models, disk space used, 1-tap activation, and 1-tap deletion.
- **Seamless Engine Integration:** Enable `ExtractionEngine` to dynamically switch models at runtime or revert to the 0 MB Rule-based Regex engine without restarting the app.

### Non-Goals
- Running arbitrary quantized formats (GGUF, PyTorch, Safetensors) — Tokito's inference runtime is Google MediaPipe GenAI (`tasks-genai:0.10.14`), which strictly requires MediaPipe-converted `.bin` binaries.
- Background downloads across device reboots (WorkManager chunking) — downloads are user-initiated and foreground/screen-managed with an active progress indicator.

### Anti-Goals
- **No Background Battery Drain:** Never run background download polling or keep CPU wakelocks alive when no download is active.
- **No Telemetry / Analytics:** The model download contacts only the model repository endpoint; no telemetry or analytics are gathered.

---

## 3. Approaches Considered & Trade-Offs

### Approach 1: Reactive In-App Streaming Manager (Chosen)
* **Architecture:** Custom `ModelDownloadManager` leveraging `HttpURLConnection` / Kotlin Coroutines streaming directly to `File.outputStream()`.
* **Pros:** Complete control over HTTP headers (crucial for passing `Authorization: Bearer <HF_TOKEN>` cleanly through Hugging Face CDN redirects); live reactive Compose UI state (%, MB/s, remaining size); immediate file atomicity (download to `.tmp`, atomic rename to `.bin`).
* **RAM & Battery:** Predictable 64 KiB fixed memory footprint; low CPU overhead; automatic cleanup if canceled.

### Approach 2: System DownloadManager Delegation (Rejected)
* **Architecture:** Hand off download URL to Android's `android.app.DownloadManager`.
* **Cons:** Known failures when following Hugging Face CDN redirect hops while preserving `Authorization` bearer tokens; poor integration with Jetpack Compose UI state; requires reading/moving files across Android scoped storage boundaries.

---

## 4. Technical Architecture & Implementation

### 4.1 RAM & Battery Guardrails

1. **Memory Protection:**
   - Model download streams via a 64 KiB byte buffer (`ByteArray(65536)`). Memory consumption during download remains constant at < 1 MB.
   - When switching or deleting models, `ExtractionEngine` closes any active `LlmInference` native session before opening a new one.
   - If the user prefers, they can select "Rule-Based Regex (0 MB RAM)" to completely unload any model from RAM.

2. **Battery Protection:**
   - Uses adaptive UI progress throttle (updates Compose state at most once every 250 ms rather than every socket packet, preventing UI thread churn and battery drain).
   - Aborts socket connections immediately upon cancellation.
   - Operates in-app; does not schedule indefinite battery-draining background alarms.

### 4.2 Model Catalog Definition (`ModelCatalog.kt`)

| Model ID | Display Name | Parameters | Quantization | Est. Size | Description |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `gemma-1.1-2b-cpu-int4` | **Gemma 1.1 2B IT (Recommended)** | 2.5 Billion | 4-bit CPU | ~1.3 GB | Tuned for Tokito task extraction, smart replies, and daily agenda queries. |
| `gemma-2b-cpu-int4` | **Gemma 2B IT (Standard)** | 2.5 Billion | 4-bit CPU | ~1.3 GB | Google's base instruction-tuned Gemma 2B model. |
| `phi-2-cpu-int4` | **Phi-2 (Compact Reasoning)** | 2.7 Billion | 4-bit CPU | ~1.7 GB | Microsoft's small language model with high reasoning capabilities. |
| `rule-based-nlp` | **Rule-Based Regex Engine** | 0 | None | 0 MB | Instant, ultra-low-latency, zero RAM/battery overhead. |

### 4.3 Storage Layout
```
/data/user/0/com.teamtokito.tokito/files/models/
├── gemma-1.1-2b-cpu-int4.bin
├── .active_model (contains active model id)
└── [model_id].tmp (partial download, deleted on cancel/error)
```

### 4.4 Engine Updates (`ExtractionEngine.kt` & `TokitoApp.kt`)
- Add `reloadModel(newModelPath: String?): Boolean` to `ExtractionEngine`.
- If `newModelPath` is `null` or points to Rule-Based, `llmInference` is set to `null` and native memory is reclaimed.
- Dynamic detection: on startup, check if an active model exists in `context.filesDir/models/`. If yes, load it; if not, check `/data/local/tmp/gemma.bin`; if neither, default to Rule-Based.

### 4.5 UI Integration (`ModelManagerScreen.kt`)
- Accessible from:
  1. **Settings > AI Models & Offline Weights**
  2. **AI Lab > Switch / Install Models**
  3. **Ask Screen Banner** (when running in rule-based mode, a subtle pill: *"Install On-Device AI Model"*).
- Model Card Components:
  - Name, size, memory status, download progress bar (if active), "Download", "Activate", "Active", and "Delete" actions.
  - Storage summary bar showing total phone storage and Tokito model storage usage.

---

## 5. Verification Plan

1. **Build & Config Verification:** Verify that `HF_TOKEN` in `local.properties` populates `BuildConfig.HF_TOKEN` without errors.
2. **Download Streaming Test:** Download a model and observe RAM usage via Android Studio Profiler (RAM stays flat, CPU load remains minimal).
3. **Model Switching:** Switch between an installed model and Rule-Based engine; verify that `ExtractionEngine.lastInferenceMode` updates immediately.
4. **Cancellation & Space Reclamation:** Cancel mid-download and verify `.tmp` file cleanup. Delete a model and confirm internal storage is freed.
