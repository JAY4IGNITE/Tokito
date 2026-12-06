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
- `FIREBASE_PROJECT_ID`: Enables Firebase ID token verification when set; omitted for local no-auth testing.

### Running Backend Tests

```bash
cd backend
npm test
```

> Note: `npm test` uses `vitest` and `mongodb-memory-server` (requires `npm install` in `backend/`).
