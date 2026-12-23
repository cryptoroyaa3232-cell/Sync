# Sync

Sync is a native Android digital-wellbeing and focus application built with Kotlin and Jetpack Compose. It combines local-first usage enforcement with optional Firebase-backed account and cross-device features.

> **Release status:** Release candidate, not yet approved for public production. On 23 December 2026, CI run #98 built the Debug APK and signed Release APK/AAB with the existing custom upload key, passed Unit/Robolectric tests and Firebase security tests, and passed Android Lint with 0 errors (112 warnings remain). Run #102 has passed its Firebase security-test job (11 server-side tests and 7 Firestore emulator tests); its Android job is still in the Debug APK build stage at the latest status check, so the latest signature-verification and Lint results remain pending. Deployment, Firebase Console verification, privacy/store disclosures, and physical-device QA remain. See [the release checklist](docs/RELEASE_CHECKLIST.md).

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
7. Deploy the server-side pairing functions from `functions/` using the Firebase CLI. These functions use the named Firestore database ID configured in this repository and require a billing-enabled Firebase project (Cloud Functions deployment may require the Blaze plan).
8. Register the Android app for Firebase App Check, configure Play Integrity, register the release signing certificate's SHA-256 fingerprint, and verify debug-provider setup on development devices. The Android app initializes Play Integrity for Release and the debug provider for Debug.

The CI workflow validates the Android package and the presence of a Web OAuth client in the Firebase configuration. That check does not prove that the correct SHA fingerprints, OAuth consent configuration, Authentication provider, Firestore database, billing limits, App Check enforcement, or deployed production rules are configured in the Firebase console.

### App Check and household pairing

- Release builds initialize the Play Integrity App Check provider; Debug builds load the debug provider from a debug-only dependency. Register the Debug token shown in Logcat in Firebase Console for the development app only. Never commit or distribute a debug token.
- The three household invitation operations are callable Cloud Functions with App Check enforcement enabled: create, revoke, and redeem. They store only a SHA-256 hash of the invitation secret in Firestore and consume invitations atomically.
- Manual invitation entry requires both the six-digit code and the 64-character hexadecimal secret. The six-digit code alone is intentionally rejected.
- After deploying Functions, configure Firestore TTL policies for the `expireAt` field in `pairingTokens` and `pairingRateLimits`. TTL cleanup is housekeeping; expiry is also enforced in application logic.
- Do not enable broad Firestore App Check enforcement until the Firebase Console metrics show legitimate traffic is attested. Callable Functions are already configured with `enforceAppCheck: true`.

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

The repository includes Firebase Rules Emulator tests and pure Node.js tests for invite validation, constant-time secret comparison, and rate-limit logic. The Firebase security CI job installs the pinned direct dependencies and runs both suites:

```bash
npm install --no-package-lock --ignore-scripts --no-audit --no-fund
npm install --prefix functions --no-package-lock --ignore-scripts --no-audit --no-fund
npm run test:security
```

The same command is available locally with Node.js 22 and Java 25. The Firestore Emulator uses the test project ID `demo-no-project` and the checked-in `firestore.rules`. Direct dependencies are pinned in `package.json` and `functions/package.json`; a committed npm lockfile is still a reproducibility improvement to complete before production.

## GitHub Actions

The Android CI workflow builds the debug APK, runs unit/Robolectric tests, and runs Android Lint. It requires these repository Actions secrets:

| Secret | Purpose |
| --- | --- |
| `GOOGLE_SERVICES_JSON_BASE64` | Base64-encoded Firebase Android `google-services.json` |
| `DEBUG_KEYSTORE_BASE64` | Stable debug keystore used only for the CI debug APK |

The signed release workflow additionally requires:

| Secret | Purpose |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded existing production upload keystore (do not generate a replacement if the app already has a production signing key) |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password for alias `upload` |

Keep the release keystore and passwords offline in a secure backup. Never reuse the debug keystore for production distribution. The current Gradle config expects alias `upload`; the CI workflow must receive all three release secrets under the exact names above. A signing configuration in Gradle alone does not make the key available to GitHub Actions. Never paste the keystore or passwords into issues, pull requests, or chat.

## Creating a signed release

The dedicated workflow `.github/workflows/android-release.yml` is designed to build a signed APK and AAB when a version tag is pushed. After completing every item in [the release checklist](docs/RELEASE_CHECKLIST.md), create a tag matching `versionName`, for example:

```bash
git tag v2.0.0
git push origin v2.0.0
```

The workflow verifies the tag/version match and that the tag is reachable from `main`, validates the existing upload key, runs tests and Lint, builds both distribution formats, verifies APK/AAB signatures, calculates SHA-256 checksums, and creates a GitHub Release. Do not trigger it until the Firebase deployment, production App Check, privacy/store disclosures, and device-level QA gates are complete.

A publication draft is available at [docs/PRIVACY_POLICY_DRAFT.md](docs/PRIVACY_POLICY_DRAFT.md). It is deliberately marked as a draft: the publisher must fill in controller/contact details, retention and deletion periods, minors/consent handling, provider agreements, and the final data-safety declarations before it is published.

## Permissions and privacy

Sync may request Usage Access, Accessibility Service, overlay, notification, exact-alarm, Do Not Disturb, foreground-service, and optional camera permissions. It no longer requests the direct `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` exemption; the battery screen opens Android's settings list so the user can decide manually. Each special permission must be explained in context and granted by the user in Android settings. The camera feature is optional and is declared as not required by the manifest.

The app's cloud data model includes account/profile data, connected devices, app-usage events and quotas, focus sessions, household requests, device-health state, and tamper/override logs. Before public distribution, publish a privacy policy that accurately describes collection, purpose, retention, deletion, sharing, and the optional Gemini integration. Complete the applicable Google Play Data safety declarations from the actual production data flows.

## Security

See [SECURITY.md](SECURITY.md) for credential handling and vulnerability reporting. The manifest disables Android backup and global cleartext traffic; local loopback is separately permitted in the network security configuration. These settings are useful safeguards, not a substitute for testing the full app and backend configuration.
