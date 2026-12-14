# Tokito implementation handoff

## Start here

The user approved implementation of a production-readiness and UI redesign plan, then asked to pause for a session limit. Continue from the **current working tree**. The app builds and runs, but release acceptance is incomplete. The user explicitly wants **their Pixel 8 emulator** used for testing.

- Workspace is `D:\Hackathons\HackWithAditya\Tokito` on Windows PowerShell. Branch `main`, HEAD `cb2cd1b`. No commits or staging by this agent. All implementation is on disk, including untracked files.
- Run `git status --short`, `git diff --stat`, and inspect the untracked files. The diff includes **28 pre-existing changed/deleted paths**. There is no clean pre-implementation snapshot. Do not reset, clean, restore or stage the whole tree. Preserve existing changes, especially automation, database, auth, manifest and backend edits.
- Pre-existing deletions include DeviceAutomator.kt, TokitoAccessibilityService.kt, accessibility_service_config.xml, SavedFactTest.kt and TimeQuestionTest.kt. Do not restore them automatically.
- Untracked additions to keep include this file, SessionManager.kt, AskViewModel.kt, ContrastTest.kt, app/src/androidTest/ and benchmark/measure.ps1. A patch created only with git diff will miss these.
- Native Android 1.1.0, Kotlin 2.4.20, Jetpack Compose, Material 3, Room, Navigation Compose. Min API 26, target 36, compile 37. JDK 17. Backend is Node/Express, MongoDB and Firebase Admin. Kotlin paths below are relative to `app/src/main/java/com/teamtokito/tokito/`.

## Verified state

| Check | Result |
|---|---|
| Android debug, instrumentation APK, release build and release vital lint | Passed on the latest code. Release artifact is unsigned. |
| Android JVM suite | 91 tests across 22 suites, passed |
| Backend | 33 tests passed, including unverified backup rejection |
| Pixel 8 instrumented tests | 3 passed for guest entry, onboarding skip and optional permissions |
| Git whitespace check | Passed |
| Cloud, Google and actual model integration | Unverified. No configured test Firebase project or deployed backend supplied. |
| Performance | Target missed. See measurements below. |

Latest APKs are `app/build/outputs/apk/debug/app-debug.apk`, `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` and `app/build/outputs/apk/release/app-release-unsigned.apk`. The Pixel 8 currently has the **optimized release build signed with the local debug key for QA**. The temporary copy is `$env:TEMP\tokito-qa-release.apk`. Never distribute it. Reinstall the debug APK before running instrumentation. No production signing or publishing was performed.

The user's Pixel_8 was emulator-5554, API 37, x86_64, 16 KB pages, 1080×2400, density 420. Confirm the serial before operating it. The separate temporary TokitoQA API 35 AVD was stopped. Do not use it in place of the user's Pixel 8. The SDK emulator and API 35 image were installed during setup.

## Reproduce on PowerShell

```powershell
git status --short
.\gradlew.bat --offline --max-workers=3 testDebugUnitTest assembleDebug assembleDebugAndroidTest assembleRelease
Push-Location backend
npm.cmd test
Pop-Location
adb devices
$serial = "emulator-5554"
adb -s $serial emu avd name
adb -s $serial install -r app/build/outputs/apk/debug/app-debug.apk
adb -s $serial install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $serial shell am instrument -w com.teamtokito.tokito.test/androidx.test.runner.AndroidJUnitRunner
adb -s $serial shell am start -W -n com.teamtokito.tokito/.MainActivity
git diff --check
```

Remove --offline if dependency caches are missing. Espresso 3.5.0 failed on API 37 with InputManager.getInstance. Explicit 3.7.0 fixed it. An earlier concurrent lint run crashed with Kotlin “Unexpected owner function” in AskScreen. Subsequent limited-worker runs passed without disabling lint. Latest logs may remain at `$env:TEMP\tok-build.log`, `tok-pixel.log` and `tok-perf.txt`.

For release measurements, sign a **copy** with the local debug keystore, install it with -r, wait for package update to finish, then use `./benchmark/measure.ps1 -Serial $serial -Iterations 5`. The helper force-stops and relaunches Tokito, cycles Home/resume, swipes the current screen and prints gfxinfo and memory. Use a dedicated test session. Never wipe emulator data. Do not grant microphone, notification listener, device lock, link-opening or other sensitive permissions on the user's behalf.

## Pixel 8 findings

- Manual checks covered guest entry, the four onboarding steps, continuing without permissions, Today, Ask, Library, Settings, Appearance light/dark, profile lock without a PIN, and relaunch. The first guest run happened before removing automatic battery exemption and notification prompts. Repeat fresh-entry coverage on the latest build using isolated test state.
- Found and fixed an inaccurate all-clear message without notification access, an ellipsized model chip, an offline help suggestion that required an LLM, and clipped floating-tab labels at 200% font. Confirmed the new permission guidance, help response and icon-only large-font navigation. Restored system font scale to 1.0 and theme to System. Guest setup remains complete and test messages remain in Ask, including an old failed response from before the fix.
- Optimized QA build, two cold launches measured 520 and 507 ms, two retained-activity resumes 144 and 121 ms. These are Android launch timings, not time to interactive. Empty Today swipe run recorded 9/110 janky frames (8.18%). Six tab switches recorded 10/315 (3.17%), p50 17 ms, p90 25 ms, p95 27 ms, p99 38 ms. PSS about 61,735 KB. The goal is below 1% missed frames on representative hardware. Emulator measurements are directional. No seeded large-list, physical-device, or complete pre-change baseline exists.

## What changed

1. **Identity and backup** — Replaced simulated Google success, on-screen OTP and local reset with Firebase email registration, verification links, password reset links, Google Credential Manager, local guest entry and a backend token provider. See account/SessionManager.kt, ui/screens/AuthScreen.kt, BackupScreen.kt, TokitoApp.kt, app/build.gradle.kts and docs/SETUP.md. Backend /v1/backup now requires email_verified. Backup keys are bound to the verified UID, sign-out turns off scheduling, and metadata failures support retry. Legacy local completion allows local entry only. Local data is shared on the device and retained on sign-out.
2. **Capability integrity** — Withdrew Sentry setup and Whistle/Mirage selection from visible UI, removed fixed-negative fraud results and simulated waveform fallback. Speech uses Android recognition, document OCR uses the existing parser. Unsupported wrappers return unavailable. Model activation now attempts runtime loading on IO before reporting success. Updated download cancellation and error handling. No compatible Whistle/Mirage runtime was integrated.
3. **UX and motion** — Refined existing palette, typography, shape/spacing tokens, contrast and interactive areas. Added safer insets, IME handling, centered content widths, wide-screen rail, wrapping appearance choices, shorter splash, reduced-motion behavior, simpler glass fallback, responsive Ask cards and jump-to-latest. Kept existing Compose components and mascot.
4. **Onboarding and privacy** — Persisted limited-mode completion and capture choices. Settings controls commitment extraction and notification-link scanning. Tapped-link handling remains an independent Android role. Removed unsolicited first-launch permission prompts. Protected profile and app lock now require successful device authentication. Added camera bind recovery.
5. **State and performance** — Moved some Room collectors to destinations, used lifecycle-aware collection, added counts and bounded 100-message history expansion, AskViewModel, lazy history rows, background package icons and labels, time refresh, sampled images and on-demand PDF page rendering. Added JVM contrast tests, Compose entry tests and the PowerShell benchmark helper.

## Next work in priority order

### P0 — Release integrity

1. **Validate cloud accounts end to end.** Read docs/SETUP.md. Android needs FIREBASE_APP_ID, FIREBASE_API_KEY, FIREBASE_PROJECT_ID, GOOGLE_WEB_CLIENT_ID and HTTPS BACKEND_URL in ignored local.properties. The server needs matching project configuration and MongoDB. Do not commit credentials. When configuration is absent, preserve working guest access and the explicit unavailable-backup state. Exercise sign-up, verification, Google cancellation, recovery, token expiry/revocation, sign-out, account changes, upload, restore, delete and wrong-password errors. Backend tests use test identities and in-memory MongoDB.
2. **Review account boundaries.** BackupManager.kt uses one local vault key slot and local profile. Verify switching accounts, old unbound keys, concurrent worker/sign-out and failed restore do not leak or overwrite another account's data. Unbound keys require password setup again. Verify app lock, profile and document reauthentication on resume and after the sensitive window expires. Auth form submission and backup state still live mostly in composables. Move long operations to lifecycle-safe owners, handle 401/403 explicitly and prevent duplicate operations.
3. **Model lifecycle.** Exercise a supported model on capable hardware, check install integrity, failed initialization, retries after cancellation, concurrent starts and active-model deletion. ModelDownloadManager still has shared job/cancellation fields. Keep unsupported engines hidden. Review old catalog descriptions, dormant wrappers and tests before further cleanup. Do not advertise readiness from a file size check.
4. **Data integrity.** AskViewModel currently retains messages while Room provides initial/history data. Consolidate authoritative state, clear-history ordering, failed saves, cancellation and response metadata. Check new chat, older history, configuration recreation and process death. Review password-protected PDF import separately. The viewer can render all available PDF pages, but DocumentIntake still limits pages during import and rasterizes protected PDFs.

### P1 — Performance and UI completion

5. Profile optimized builds on Pixel 8 and real hardware. Compare glass enabled/disabled, trace tab transitions and scrolling with Perfetto. MainActivity still collects all events and memories globally for voice. Fetch voice context when requested, move UI flows to destination state owners, and remember flow instances. LargeTitleScaffold still reads scroll progress in composition. Inspect backdrop recording, header blur, list entrance animation and continuously rendered voice UI. Add Macrobenchmark and seeded workloads. The current script is a smoke benchmark.
6. Finish shared component and resource extraction. The proposed token/component file layout was only partially implemented. Existing Design.kt, InsetList.kt, Motion.kt, Glass.kt and theme files remain the primary primitives. Finish localization, icon consistency, form errors, large-text wrapping, transient Toast replacement, accessible live announcements and contrast tests across every accent and composited surface.
7. Complete the verification matrix for compact screens, landscape, tablets, keyboard and cutouts, API 26–37, font scaling, TalkBack, motion/transparency preferences, notifications, model downloads, encrypted documents, camera/mic failures, Link Guard, Autofill and backup. The earlier 27-surface inventory is in the conversation. No final no-mock or 60fps sign-off yet. Keep the user informed of concrete blockers and avoid claiming production readiness without evidence.
