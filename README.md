# Sync — Digital Wellbeing & Focus for Android

**Take back control of your time. Build healthier digital habits.**

Sync is a native Android application designed to help people understand and manage how they use their devices. It brings app-usage awareness, configurable limits, focus sessions, and bedtime controls into one focused experience.

Built with **Kotlin** and **Jetpack Compose**, Sync uses a local-first approach for core usage controls, while optional Firebase services provide account, household, and cross-device features.

**Languages:** [English](README.md) · [فارسی](README.fa.md)

---

## Why Sync?

Phones are useful, but endless notifications, unplanned scrolling, and habitual app opening can quietly take time away from study, work, rest, and the people around us.

Sync is built to make digital habits more visible and easier to manage. Instead of being just another usage dashboard, it combines awareness with practical tools: set boundaries for selected apps, plan when limits apply, create focused periods, and configure bedtime controls.

The goal is not to remove technology from everyday life. It is to help people use it intentionally.

## Key features

- **App-usage monitoring:** See app-usage activity and use it as a basis for more intentional habits.
- **Configurable app limits:** Set usage quotas and schedules for the apps you want to manage.
- **Focus sessions:** Create dedicated focus periods and manage distraction-related controls.
- **Bedtime controls:** Configure controls that support a more deliberate nighttime routine.
- **Local-first foundation:** Core usage-enforcement data is backed by a local Room database, so the app is not designed around cloud availability alone.
- **Optional account and cross-device features:** Firebase Authentication and Cloud Firestore support connected accounts, household features, and synchronization when configured.
- **Local-network pairing:** Pair and synchronize devices over a local network.
- **Encrypted backup:** Use the app's encrypted backup functionality to protect backup data.
- **Android system integration:** Includes native widgets and a Quick Settings tile.
- **Designed for accessibility of use:** Persian and English interfaces, plus light and dark themes.
- **Native Android experience:** The interface is built with Jetpack Compose; the app does not rely on an embedded WebView.

## A local-first app with optional connected features

Sync is designed around two complementary parts:

1. **On-device experience:** Usage controls and local application data use Android-native components and a local Room database.
2. **Connected experience:** When Firebase is configured, account, household, and cross-device features can use Firebase Authentication, Cloud Firestore, and server-side Cloud Functions.

Cloud functionality is optional at the architecture level and requires the project owner or developer to configure the relevant Firebase services. The repository does not include a production Firebase configuration file or private credentials.

## Privacy and security

Privacy and security are important design considerations in Sync. The codebase includes measures such as local storage for core data, encrypted backup functionality, device-protected secret storage, restrictive Firestore rules, App Check integration points, and server-side handling for sensitive household invitation operations.

A few important clarifications:

- Sync needs certain Android special permissions to perform features such as app-usage monitoring and focus controls. Android displays these permissions through system settings, and users must grant them.
- Optional cloud features process data through the Firebase project configured by the app operator.
- The presence of security controls in source code does not, by itself, prove that a production Firebase project is configured or deployed correctly.
- No application can honestly promise absolute security. Review the [security policy](SECURITY.md) and the [privacy-policy draft](docs/PRIVACY_POLICY_DRAFT.md) before deploying or distributing the app.
- The privacy policy is still a draft and must be completed with the publisher's real contact details, data-retention practices, service-provider information, and applicable disclosures before public distribution.

## Project status

**Development preview — not yet announced as a production-ready public release.**

This repository is public for source-code inspection and development. The release-preparation work is tracked in the [release checklist](docs/RELEASE_CHECKLIST.md). Firebase deployment, production App Check verification, final privacy and store disclosures, and physical-device quality assurance must be completed before the app is presented as a production release.

The source branch used for release preparation may contain changes that have not yet been merged into the default `main` branch. Check the branch and pull-request status before building or distributing an APK.

## For developers

Sync is an Android-native project using Kotlin, Jetpack Compose, Room, Firebase, and Gradle. The sections below document the Android requirements, Firebase setup, local build and test commands, GitHub Actions configuration, and signed-release process.

Contributions, testing, issue reports, and constructive feedback are welcome. Before opening an issue, please read [SECURITY.md](SECURITY.md) and avoid posting credentials, private data, or exploitable vulnerability details publicly.

---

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
