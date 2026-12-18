# Releasing the signed APK

The `Release APK` workflow (`.github/workflows/release.yml`) builds a signed release APK on GitHub.
The `CI` workflow (`.github/workflows/ci.yml`) runs the tests on every push and pull request.

## One-time setup

### 1. The signing key

Skip this if you already have a release keystore. **Use the same keystore for every release**: Android
refuses to update an installed app that was signed with a different key, and a lost keystore cannot be
recovered. Keep two copies somewhere safe that are not this repository.

```bash
keytool -genkeypair -v -keystore release.jks -alias tokito -keyalg RSA -keysize 4096 -validity 10000
```

It asks for a password (the store password) and then a key password; both go into the secrets below.

### 2. The secrets

```bash
cp .github/.env.release.example .github/.env.release   # Windows: copy it in Explorer
# fill in .github/.env.release (the keystore goes in as base64, see the comments in the file)
gh auth login                                          # once, if gh is not signed in
gh secret set --env-file .github/.env.release          # uploads every line as a repository secret
```

`.github/.env.release` is git-ignored. Delete it after uploading. Check the result under
GitHub, Settings, Secrets and variables, Actions: all nine names should be listed.

## Building the first APK

1. Actions tab, **Release APK**, **Run workflow**. Leave "publish" unticked for a trial build.
2. When it finishes (about 15 to 25 minutes the first time, the language model is downloaded once and then
   cached), open the run and download the `tokito-v1.1.0-apk` artifact. It contains the APK and its
   `.sha256` file. The log prints the signing certificate's SHA-256.
3. Install it on a phone and try it before publishing: sign in, backup, scan, and a chat with the model.
   This is the first build with R8 shrinking on, so a feature that relies on reflection could behave
   differently from a debug build.

## Publishing a version

1. Set `tokito.versionName=X.Y.Z` in `gradle.properties` and commit it.
2. `git tag vX.Y.Z && git push origin vX.Y.Z`
3. The workflow refuses a tag that does not match `gradle.properties`, builds, verifies the signature and
   creates a GitHub Release with the APK and its checksum attached.

Download the `-mapping` artifact for each shipped version. It turns an obfuscated crash trace back into
readable code (kept 90 days; save it elsewhere if you need it longer).

## What the secrets are

| Secret | What it is |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | The keystore file, base64 on one line |
| `RELEASE_STORE_PASSWORD` | The keystore password |
| `RELEASE_KEY_ALIAS` | The key's alias inside the keystore (`tokito` in the command above) |
| `RELEASE_KEY_PASSWORD` | The key's password |
| `BACKEND_URL` | Base URL of the backup server |
| `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY` | Sign-in (the publishable key is public by design) |
| `GOOGLE_WEB_CLIENT_ID`, `GOOGLE_OAUTH_CLIENT_ID` | Google sign-in and Gmail |

Google sign-in, Gmail and Safe Browsing style restrictions are tied to the app's signing certificate. After
the first build, add the SHA-256 printed in the workflow log to the Google Cloud OAuth client for Android.
