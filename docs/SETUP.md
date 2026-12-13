# Developer Setup & Build Guide

## Prerequisites

- **Android**: JDK 17, Android SDK (Compile SDK 37, Target SDK 36, Min SDK 26), Gradle wrapper (`./gradlew` / `.\gradlew.bat`). Current app version is defined in `gradle.properties` (`tokito.versionName=1.1.0`, deriving `versionCode=10100`).
- **Backend (optional, for encrypted backups)**: Node.js 22.x and a MongoDB instance.

## Android Configuration

Create a `local.properties` file in the repository root (git-ignored). All fields are optional; blank values disable the corresponding external integration:

```properties
sdk.dir=C:\\Users\\<you>\\AppData\\Local\\Android\\Sdk

# Optional: Google Safe Browsing v4 API key (restricted to package + signing SHA-1)
SAFE_BROWSING_API_KEY=

# Optional: Backup server base URL (e.g. https://your-service.onrender.com)
BACKEND_URL=

# Android Firebase registration for com.teamtokito.tokito
FIREBASE_APP_ID=
FIREBASE_PROJECT_ID=
FIREBASE_API_KEY=
# OAuth web client ID for Google sign-in
GOOGLE_WEB_CLIENT_ID=

# Optional: Hugging Face token for gated model downloads
HF_TOKEN=

# Optional: Release signing keystore
RELEASE_STORE_FILE=
RELEASE_STORE_PASSWORD=
RELEASE_KEY_ALIAS=
RELEASE_KEY_PASSWORD=
```

## Building & Testing Android

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

## Backend Setup (`backend/`)

```bash
cd backend
npm install
cp .env.example .env
npm start
```

### Environment Variables

See [backend/.env.example](../backend/.env.example) and [backend/render.yaml](../backend/render.yaml):

- `MONGODB_URI`: MongoDB connection string (required for `npm start`).
- `PORT`: HTTP port (defaults to `3000`).
- `MAX_BACKUP_BYTES`: Maximum encrypted backup upload size.
- `FIREBASE_PROJECT_ID`: Required by the server. Use the same Firebase project as the Android client.

### Running Backend Tests

```bash
cd backend
npm test
```

> Note: `npm test` uses `vitest` and `mongodb-memory-server` (requires `npm install` in `backend/`).

## Account and backup verification

Register the debug and release signing fingerprints separately. Enable email/password and optionally Google in the Firebase project. Use the web OAuth client ID for the Android credential exchange. Firebase client configuration is packaged with the APK. Keep service account keys exclusively on the server.

Without the three Firebase properties, the app offers local use. Older installations retain their local data and onboarding progress. The legacy completion marker permits local entry only. Existing local credentials do not create a cloud identity. Open Backup to register or sign in, then follow the email verification link. Reset links are completed through the Firebase-hosted flow. Use an HTTPS backend with the same project ID.

The local profile is shared on a device. Signing out stops scheduled backups and keeps local data. Changing accounts or upgrading from an unbound backup key requires setting a backup password again before upload. Keep the original backup password for restoring an existing backup.

For release QA, use a separate test account and backend. Verify registration, verification link, sign-in, cancellation, recovery, sign-out, token expiration and encrypted backup round trips. Check a second account cannot read the first account's backup.

Run the unit suite with `gradlew testDebugUnitTest`, then install both debug APKs on a dedicated emulator and run `adb -s SERIAL shell am instrument -w com.teamtokito.tokito.test/androidx.test.runner.AndroidJUnitRunner`. Run `benchmark/measure.ps1 -Serial SERIAL` on a dedicated device after onboarding with seeded commitments. It reports Android launch timings, frame data and memory. The home/resume cycle measures a retained activity, not a full warm recreation.
