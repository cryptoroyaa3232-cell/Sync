# Sync

**Take control of your screen time. Protect your focus. Build healthier digital habits.**

Sync is a native Android digital-wellbeing app that helps you understand app usage, set practical limits, run focus sessions, and manage connected devices. It brings everyday screen-time controls and more advanced multi-device tools into one Kotlin and Jetpack Compose application.

> **Project status:** The public repository is currently a development project. There is no official GitHub Release listed yet. A successful build or CI run does not mean every feature has been verified on physical devices or is ready for production distribution.

[فارسی](README.fa.md) · [Documentation index](docs/INDEX.md) · [Security policy](SECURITY.md) · [Release checklist](docs/RELEASE_CHECKLIST.md)

![Android CI](https://github.com/cryptoroyaa3232-cell/Sync/actions/workflows/android-build.yml/badge.svg?branch=main)
![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4)

---

## Contents

- [Why Sync](#why-sync)
- [Main features](#main-features)
- [Connected devices and synchronization](#connected-devices-and-synchronization)
- [Privacy and security](#privacy-and-security)
- [Technology](#technology)
- [Project status and limitations](#project-status-and-limitations)
- [Build from source](#build-from-source)
- [Testing](#testing)
- [Documentation](#documentation)
- [Contributing](#contributing)
- [License](#license)

## Why Sync

Phones are useful, but unplanned app switching and endless scrolling can take time away from study, work, rest, and relationships. Sync is designed to turn intentions such as “spend less time in this app” or “protect this study session” into visible, configurable rules.

Sync is a tool—not a substitute for personal judgment or self-discipline. It provides usage visibility, boundaries, reminders, and connected-device workflows that users can configure around their own needs.

## Screenshots

<p align="center">
  <img src="docs/assets/readme/home-dashboard.webp" width="300" alt="Sync home dashboard and local-device overview" />
</p>
<p align="center"><sub>Home dashboard and local-device overview</sub></p>

<p align="center">
  <img src="docs/assets/readme/weekly-usage-and-top-apps.webp" width="300" alt="Weekly usage chart and most-used apps" />
</p>
<p align="center"><sub>Weekly usage chart and top apps</sub></p>

<p align="center">
  <img src="docs/assets/readme/usage-calendar-fa-dark.webp" width="300" alt="Usage calendar in Persian with dark theme" />
</p>
<p align="center"><sub>Usage calendar · Persian interface · Dark theme</sub></p>

### At a glance

| Need | What Sync provides |
|---|---|
| Understand usage | App-usage summaries, trends, goals, and calendar views |
| Set boundaries | Daily and weekly quotas, launch limits, cooldowns, breaks, and schedules |
| Focus deliberately | Timed focus sessions, allowed/blocked app lists, and bedtime windows |
| Coordinate devices | Local-network pairing and optional Firebase-backed household features |
| Keep control | Rule profiles, additional-time requests, and a time-governance ledger |
| Preserve data | Encrypted backup and restore options |

## Main features

### 1. App-usage monitoring and limits

- Read app-usage information through Android's Usage Stats APIs after the user grants Usage Access.
- Set daily and weekly time quotas.
- Configure launch-count limits, cooldown periods, break intervals, and day/time schedules.
- Assign app policies such as limited, always allowed, always blocked, or allowed during focus.
- Target policies at selected devices and use shared quotas when connected-device features are configured.
- Evaluate cached policies locally so supported enforcement can continue offline, according to the configured offline behavior.

### 2. Focus and digital wellbeing

- Create timed focus sessions with selected allowed and blocked apps.
- Configure strict-focus behavior and bedtime windows.
- Track focus goals and usage goals.
- Review usage summaries, trends, and calendar-style activity views.
- Choose device-local performance modes that adjust enforcement refresh cadence and interface motion.

### 3. Dashboard, analytics, and goals

- Review usage and focus summaries from the dashboard.
- Track goals, progress, status information, and connected-device indicators.
- Explore calendar heatmaps and aggregated usage trends.
- Use supported 7-day, 30-day, and 90-day analysis ranges.

### 4. Connected devices and household controls

- Pair supported devices over a local network.
- Configure optional Firebase Authentication and Cloud Firestore features.
- Organize devices into groups and manage per-device metadata.
- Synchronize supported app catalogs, policies, quotas, focus sessions, and device state.
- Use supported remote commands and command acknowledgements.
- Request additional time and review manager decisions and time-governance history.
- Reuse policies through editable rule profiles.

Connected features require a correctly configured Firebase project or a successful local-network pairing flow. They are optional and are not activated simply by installing the app.

### 5. Android integration and personalization

- Native small and medium home-screen widgets.
- A Quick Settings tile for shared-time status.
- Notifications and Android scheduling integrations.
- Persian and English interface strings.
- Light and dark themes.
- Configurable haptic feedback and reduced-motion behavior.
- GitHub Releases update checking.

### 6. Optional Gemini assistant

- Use a Google Gemini API key supplied by the user.
- Select supported models and manage configured keys.
- Describe a plan in natural language and receive structured suggestions.
- Review proposed app-policy changes before applying them; the controller requires user confirmation.

AI output can be inaccurate. Review every proposed action. When the assistant is used, request context may be sent to Google's Gemini API. Depending on the request and enabled context, this can include the prompt, app policies, installed-app information, connected-device details, aggregate usage, tamper-event counts, and an optional image. Do not submit passwords, PINs, authentication tokens, private messages, or unrelated personal information.

### 7. External time sources

- Import policy data from JSON and CSV files.
- Receive supported files through Android share/open intents.
- Fetch a configured HTTPS JSON feed, including optional bearer-token authentication.
- Preview and reconcile imported rules before applying them.

**Not supported:** Reading the Android Digital Wellbeing App Timer database. Android does not expose a public API for that data, so Sync reports this source as unsupported rather than claiming an integration.

### 8. Encrypted backup and restore

- Portable password-protected backup mode.
- Device-local Android Keystore backup mode.
- AES-256-GCM authenticated encryption.
- PBKDF2-HMAC-SHA256 key derivation in portable-password mode.
- Backup section selection and restore-diff support.

A Keystore-protected local backup is tied to the device's Keystore key. Use the portable password-protected mode when you need to move a backup to another phone. Keep the portable backup password safe; losing it may make the backup unrecoverable.

See the [feature catalog](docs/FEATURES.md) for a more detailed list of implemented capabilities and known boundaries.

## Connected devices and synchronization

Sync has two optional connected-device paths:

- **Local network:** Android NSD/mDNS discovery and the app's LAN pairing and synchronization protocol.
- **Firebase:** Firebase Authentication and Cloud Firestore for supported account and household workflows.

The app also caches supported policies locally for offline behavior. The exact data available across devices depends on the selected connection method, feature configuration, and current implementation.

The LAN message layer uses AES-256-GCM with freshness/nonce checks. This is application-layer protection between paired app instances; it is not a guarantee against a compromised endpoint, nor does it make the surrounding Wi-Fi network inherently trusted.

For configuration details, see [Firebase setup](docs/FIREBASE_SETUP.md) and [Architecture](docs/ARCHITECTURE.md).

## Privacy and security

Sync handles information that can be sensitive. The app should not be described as collecting no personal data or as processing every category exclusively on the device.

### Data and permissions

Depending on the features enabled, Sync may process:

- App-usage statistics, installed-app identifiers and labels, quotas, and usage events.
- Focus sessions, schedules, policies, and goals.
- Device identifiers and metadata, household membership, and pairing information.
- Additional-time requests, manager decisions, device-health information, and selected security events.
- Optional AI prompts and context sent to Google Gemini.
- Imported policy data and requests to a user-configured external HTTPS provider.

Some features require special Android access, including Usage Access, Accessibility, overlay, notifications, exact alarms, Do Not Disturb, foreground-service, camera, or battery-optimization settings. Android may require the user to grant these accesses manually.

### Accessibility disclosure

The Accessibility Service listens for window-state changes to support app identification and enforcement. In the strict-protection/Tamper Guard path for Android Settings or installer screens, it can also read visible text and content descriptions from up to 40 accessibility nodes to detect relevant settings or uninstall actions. This limited behavior must be understood before enabling the service.

### Security safeguards and their limits

The current source includes measures such as AES-GCM protection for LAN messages and encrypted backups, selected local secret handling, Android network security configuration, and Firestore security rules with emulator tests.

These are safeguards, not proof of complete security. Android client code runs on user-controlled devices and can be inspected or modified. Automated tests do not replace production backend review, physical-device testing, or independent security assessment.

The current `main` branch does not include a checked-in Firebase Cloud Functions source directory and does not initialize a Firebase App Check provider. Do not assume those protections are active on this branch.

### Privacy policy status

[docs/PRIVACY.md](docs/PRIVACY.md) is a technical map of data categories and data flows. It is **not** a complete legal privacy policy. A complete, publicly accessible privacy policy, data-retention and deletion practices, and applicable store disclosures are still required before public consumer distribution.

Read [Privacy and data flows](docs/PRIVACY.md), [Android permissions](docs/ANDROID_PERMISSIONS.md), and [Security policy](SECURITY.md) before enabling connected or AI features.

## Technology

| Area | Implementation |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose and Material 3 |
| Local database | Room (current schema version 5) |
| Preferences | AndroidX DataStore |
| Authentication | Firebase Authentication |
| Cloud data | Cloud Firestore |
| Local discovery | Android NSD/mDNS |
| LAN message protection | AES-256-GCM with freshness/nonce checks |
| Backup protection | AES-256-GCM; PBKDF2-HMAC-SHA256 for portable password mode |
| AI integration | Direct Google Gemini API calls using a user-supplied key |
| Build system | Gradle Kotlin DSL and version catalog |

Sync is a native Android application. Its main interface is not rendered inside an embedded WebView.

## Project status and limitations

The current `main` branch should be treated as a development branch, not as confirmation of production readiness.

Known items to resolve or verify:

- The repository is named **Sync**, but the current Android app label and `metadata.json` still use **Focus**. Product branding should be made consistent.
- No `LICENSE` file is currently present. Public visibility on GitHub does not grant permission to reuse, modify, or redistribute the code.
- No official GitHub Release is currently listed.
- A complete published privacy policy and final store disclosures are not yet present.
- The main branch has Firestore client/rules code but no checked-in Cloud Functions source and no App Check initialization.
- Firestore Rules Emulator tests exist, but the repository does not yet include a committed Node package manifest and lockfile for their dependencies.
- Some advanced features still require physical-device, launcher, OEM, or two-phone verification.
- Battery use, CPU use, wakeups, and frame timing must be measured on physical devices before publishing performance claims.
- Sensitive Android permission and Google Play policy eligibility must be reviewed before store submission.

See the [release checklist](docs/RELEASE_CHECKLIST.md) and [implementation reports](docs/INDEX.md). A green CI badge or successful Gradle build alone is not a release-readiness certification.

## Build from source

### Requirements

The current project configuration uses:

| Component | Version / setting |
|---|---|
| Android minimum | Android 7.0 / API 24 |
| Android compile SDK | 37 |
| Android Build Tools | 37.0.0 |
| JDK | 21 |
| Android Gradle Plugin | 9.1.1 |
| Kotlin | 2.4.21 |
| Application ID | `com.aistudio.focussync.kqxmpv` |
| Version name / code | `2.0.0` / `2` |

These values describe the current source configuration and may change as the project evolves. See [Building the app](docs/BUILDING.md) for the full toolchain and signing instructions.

### 1. Clone the repository

```bash
git clone https://github.com/cryptoroyaa3232-cell/Sync.git
cd Sync
```

### 2. Configure Firebase when needed

Firebase is optional for local-only development. To use Firebase-backed features:

1. Create and configure a Firebase project.
2. Register an Android app with the exact application ID: `com.aistudio.focussync.kqxmpv`.
3. Configure the required Authentication providers and Firestore database.
4. Place the matching `google-services.json` at `app/google-services.json`.

The configuration file is intentionally not tracked in this repository. Never commit production credentials, service-account keys, API keys, or private signing material. Follow [Firebase setup](docs/FIREBASE_SETUP.md).

### 3. Build a Debug APK

Linux/macOS:

```bash
./gradlew :app:assembleDebug
```

Windows:

```bat
gradlew.bat :app:assembleDebug
```

The Debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

A Debug APK is intended for development and testing, not as a substitute for a reviewed, signed public release.

### 4. Run automated checks

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

For instrumentation tests, Firestore Rules Emulator setup, and physical-device verification, see [Testing](docs/TESTING.md).

## Download

There is currently no official GitHub Release listed for this repository. Do not treat CI artifacts or a locally built Debug APK as an official stable release.

When a release is published, use the repository's [Releases page](https://github.com/cryptoroyaa3232-cell/Sync/releases) and verify the release notes, signing identity, and checksum before installation.

## Documentation

| Guide | Description |
|---|---|
| [Feature catalog](docs/FEATURES.md) | Detailed capabilities and known feature boundaries |
| [Architecture](docs/ARCHITECTURE.md) | Modules, storage, synchronization, and data flow |
| [Building](docs/BUILDING.md) | Toolchain, Debug/Release builds, signing, and CI |
| [Firebase setup](docs/FIREBASE_SETUP.md) | Authentication, Firestore, rules, and emulator |
| [Testing](docs/TESTING.md) | Unit, Robolectric, emulator, instrumentation, and hardware QA |
| [Android permissions](docs/ANDROID_PERMISSIONS.md) | Declared permissions and special-access rationale |
| [Privacy](docs/PRIVACY.md) | Data categories, destinations, and disclosure requirements |
| [Security](SECURITY.md) | Credential handling and vulnerability reporting |
| [Contributing](CONTRIBUTING.md) | Development workflow and pull-request expectations |
| [Release checklist](docs/RELEASE_CHECKLIST.md) | Required gates before public distribution |

## Contributing

Issues, documentation improvements, device testing, accessibility feedback, and carefully scoped pull requests are welcome.

Before contributing:

1. Read [CONTRIBUTING.md](CONTRIBUTING.md).
2. Search existing issues and pull requests.
3. Include the Android version, device model, app version or commit, and clear reproduction steps.
4. Remove personal data, tokens, API keys, pairing secrets, and backup contents from logs and screenshots.
5. Never report suspected vulnerabilities in public issues; follow [SECURITY.md](SECURITY.md).

## License

There is currently **no LICENSE file** in this repository. Until the project owner adds an explicit license, the code must not be presented as open-source software with unrestricted reuse, modification, or redistribution rights.

---

<p align="center">
  <strong>Sync — Make your screen time intentional.</strong><br>
  <sub>Built with Kotlin and Jetpack Compose.</sub>
</p>
