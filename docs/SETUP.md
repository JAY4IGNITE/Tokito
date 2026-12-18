# Developer Setup & Build Guide

## Prerequisites

- **Android**: JDK 17, Android SDK (Compile SDK 37, Target SDK 36, Min SDK 26), Gradle wrapper (`./gradlew` / `.\gradlew.bat`). Current app version is defined in `gradle.properties` (`tokito.versionName=1.1.0`, deriving `versionCode=10100`).
- **Backend (optional, for encrypted backups)**: Node.js 22.x and a MongoDB instance.

## Android Configuration

Create a `local.properties` file in the repository root (git-ignored). All fields are optional; blank values disable the corresponding external integration:

```properties
sdk.dir=C:\\Users\\<you>\\AppData\\Local\\Android\\Sdk

# Optional: Backup server base URL (e.g. https://your-service.onrender.com)
BACKEND_URL=

# Android Supabase Auth for com.teamtokito.tokito
SUPABASE_URL=
SUPABASE_PUBLISHABLE_KEY=
# OAuth web client ID for Google sign-in
GOOGLE_WEB_CLIENT_ID=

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
- `PORT`: HTTP port (defaults to `8080`).
- `MAX_BACKUP_BYTES`: Maximum encrypted backup upload size.
- `SUPABASE_URL` & `SUPABASE_PUBLISHABLE_KEY`: Preferred auth verification (must match the Android client's Supabase project).
- `FIREBASE_PROJECT_ID`: Legacy fallback if `SUPABASE_URL` is not set.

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

## Gmail and Outlook sign-in (one-time, by the app owner)

Users tap "Connect Gmail" or "Connect Outlook" and sign in with their own account. They never enter a client ID. You register the app once and put the two IDs in `local.properties`:

```properties
GOOGLE_OAUTH_CLIENT_ID=xxxx.apps.googleusercontent.com
MICROSOFT_OAUTH_CLIENT_ID=00000000-0000-0000-0000-000000000000
```

**Google Cloud Console**
1. Enable the Gmail API. Under Google Auth Platform, set the app name and support email, and add the scope `https://www.googleapis.com/auth/gmail.modify`.
2. Create an OAuth client of type **Android**: package `com.teamtokito.tokito` plus the SHA-1 of each signing key you install with (debug and release). Turn on **Enable custom URI scheme** for the client. The redirect is `com.teamtokito.tokito:/oauth2redirect`.
3. While the consent screen is in *Testing*, only listed test users can sign in (100 at most). To open it to everyone, publish the app and pass Google's verification for the restricted Gmail scope, which includes a security assessment. Plan for that before launch.

**Microsoft Entra (Azure) portal**
1. App registrations, New registration. Supported account types: *Accounts in any organizational directory and personal Microsoft accounts*.
2. Authentication, Add a platform, *Mobile and desktop applications*, custom redirect URI `com.teamtokito.tokito://oauth2redirect`. Enable *Allow public client flows*.
3. API permissions (delegated): `User.Read`, `Mail.ReadWrite`, `Mail.Send`, `offline_access`. Users can consent themselves; no secret is needed.

With a blank ID, that provider's connect button is hidden. Tokito checks connected inboxes every 30 minutes in the background and raises a notification for new mail it judges to be phishing.

## The bundled language model

The APK contains Qwen 3.5 0.8B (mixed 4/8-bit, 464 MiB) so nobody has to download or choose a model. It is not in git. The first Gradle build runs `fetchModel`, which downloads it into `app/src/main/assets/models/` and verifies its SHA-256; later builds reuse the file. Use `-PskipModel` to build without it (the app then stays in Instant Mode). On first launch the app copies the model to private storage (about 500 MB of free space needed, plus the APK itself) and loads it; until then it answers with the instant, rule-based path.
