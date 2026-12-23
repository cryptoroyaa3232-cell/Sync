# Sync

Sync is a native Android digital-wellbeing and focus application built with Kotlin and Jetpack Compose. It combines local-first usage enforcement with optional Firebase-backed account and cross-device features.

> **Release status:** Pre-release. The debug build and JVM/Robolectric tests passed in CI on 23 December 2026, but the latest CI run reported Android Lint errors. A signed production build has not yet been produced. See [the release checklist](docs/RELEASE_CHECKLIST.md).

## Capabilities

- App-usage monitoring, configurable limits, schedules, focus sessions, and bedtime controls.
- Offline-first enforcement with a local Room database.
- Optional account, household, and cross-device synchronization through Firebase Authentication and Cloud Firestore.
- Local-network device pairing and synchronization.
- Encrypted backup and device-protected secret storage.
- Native Android widgets and a Quick Settings tile.
- Persian and English UI support, with light and dark themes.

The app does not require a web view. Its Android UI is implemented with Jetpack Compose.

## Android requirements

- JDK 21
- Android SDK Platform 37 and Build Tools 37.0.0
- Gradle Wrapper (included in this repository)
- An Android device or emulator running Android 7.0 / API 24 or newer

The current application ID is `com.aistudio.focussync.kqxmpv`. The current Gradle version metadata is `2.0.0 (versionCode 2)`.

## Firebase setup

1. Create a Firebase project and register an Android app with the exact application ID above.
2. Enable the Google provider in Firebase Authentication.
3. Configure the OAuth consent screen and create the Web OAuth client used by Credential Manager. Register the SHA-1 and SHA-256 fingerprints for each signing certificate that must authenticate (debug and production upload/release keys).
4. Download the matching `google-services.json` and place it at `app/google-services.json`. Do **not** commit this file.
5. Confirm the Firestore database ID matches `app/src/main/res/values/firebase_applet_config.xml` and `firebase.json`.
6. Review and deploy `firestore.rules` to the intended Firebase project. Never deploy permissive test rules to production.

The CI workflow validates the Android package and the presence of a Web OAuth client in the Firebase configuration. That check does not prove that the correct SHA fingerprints, OAuth consent configuration, Authentication provider, Firestore database, billing limits, or production rules are configured in the Firebase console.

### Optional Gemini configuration

For local development, create a root `.env` file from `.env.example` and supply your own `GEMINI_API_KEY` only if you use the Gemini integration. Keep `.env` out of version control. Do not put a server-side Gemini key in the Android application: client-distributed keys can be extracted.

## Build and test

After placing the Firebase configuration at `app/google-services.json`:

```bash
# Debug APK
./gradlew :app:assembleDebug

# Unit and Robolectric tests
./gradlew :app:testDebugUnitTest

# Android Lint
./gradlew :app:lintDebug

# Release APK and Google Play bundle (requires release signing variables)
./gradlew :app:assembleRelease :app:bundleRelease
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

### Firestore rules tests

The repository includes `firestore.test.js`. It uses Node's built-in test runner, `@firebase/rules-unit-testing`, the Firebase client SDK, and the Firestore Emulator. Install the required local development packages, then run:

```bash
npm install --no-save firebase-tools firebase @firebase/rules-unit-testing
npx firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
```

These rules tests are not currently part of the Android Gradle CI workflow. Passing Android unit tests does not mean the Firestore rules tests have passed.

## GitHub Actions

The Android CI workflow builds the debug APK, runs unit/Robolectric tests, and runs Android Lint. It requires these repository Actions secrets:

| Secret | Purpose |
| --- | --- |
| `GOOGLE_SERVICES_JSON_BASE64` | Base64-encoded Firebase Android `google-services.json` |
| `DEBUG_KEYSTORE_BASE64` | Stable debug keystore used only for the CI debug APK |

The signed release workflow additionally requires:

| Secret | Purpose |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded production upload keystore |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password for alias `upload` |

Keep the release keystore and passwords offline in a secure backup. Never reuse the debug keystore for production distribution. A lost production signing key can prevent future updates unless the app is enrolled in a supported managed signing arrangement.

## Creating a signed release

The dedicated workflow `.github/workflows/android-release.yml` is designed to build a signed APK and AAB when a version tag is pushed. After completing every item in [the release checklist](docs/RELEASE_CHECKLIST.md), create a tag matching `versionName`, for example:

```bash
git tag v2.0.0
git push origin v2.0.0
```

The workflow verifies the tag/version match, validates the signing key, builds both distribution formats, verifies the APK signature, calculates SHA-256 checksums, and creates a GitHub Release. It must not be used until the production Firebase and signing configuration has been reviewed.

## Permissions and privacy

Sync may request Usage Access, Accessibility Service, overlay, notification, exact-alarm, Do Not Disturb, foreground-service, and optional camera permissions. Each special permission must be explained in context and granted by the user in Android settings. The camera feature is optional and is declared as not required by the manifest.

The app's cloud data model includes account/profile data, connected devices, app-usage events and quotas, focus sessions, household requests, device-health state, and tamper/override logs. Before public distribution, publish a privacy policy that accurately describes collection, purpose, retention, deletion, sharing, and the optional Gemini integration. Complete the applicable Google Play Data safety declarations from the actual production data flows.

## Security

See [SECURITY.md](SECURITY.md) for credential handling and vulnerability reporting. The manifest disables Android backup and global cleartext traffic; local loopback is separately permitted in the network security configuration. These settings are useful safeguards, not a substitute for testing the full app and backend configuration.
