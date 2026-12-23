# Sync — Digital Wellbeing & Focus for Android

[![Android CI](https://github.com/cryptoroyaa3232-cell/Sync/actions/workflows/android-build.yml/badge.svg?branch=main)](https://github.com/cryptoroyaa3232-cell/Sync/actions/workflows/android-build.yml)
![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4)

**Make your screen time intentional. Protect your focus. Take control of your digital habits.**

Sync is a native Android digital-wellbeing application that combines app-usage monitoring, flexible screen-time rules, focus sessions, connected-device controls, and usage insights. It is designed to help people turn intentions such as “spend less time in this app” or “protect this study period” into practical, configurable rules.

Built with **Kotlin** and **Jetpack Compose**, Sync combines local on-device enforcement with optional Firebase and local-network synchronization.

**Languages:** [English](README.md) · [فارسی](README.fa.md)

---

## Product overview

Phones are essential tools, but unplanned app switching and endless scrolling can quietly take time away from study, work, rest, and relationships. Sync gives users a set of tools to understand their usage, define boundaries, and manage focus.

Sync does not replace personal discipline or make life decisions for the user. It provides visibility, rules, reminders, and connected-device features that can support healthier digital habits.

## Main capabilities

### Usage monitoring and app limits
- Read app-usage information through Android's Usage Stats APIs after the user grants Usage Access.
- Configure daily and weekly time quotas.
- Set launch-count limits, cooldown periods, break intervals, and day/time schedules.
- Choose limited, always-allowed, always-blocked, and focus-allowed app policies.
- Target selected devices and use shared quotas when connected-device features are configured.
- Evaluate cached rules locally so core enforcement can continue under the configured offline policy.

### Focus and wellbeing
- Create timed focus sessions with selected blocked and allowed apps.
- Configure strict focus behavior and bedtime windows.
- Track focus goals and usage goals.
- Review usage summaries, trends, and calendar-style activity views.
- Use performance modes to adjust local enforcement cadence and motion intensity.

### Connected devices and household controls
- Pair devices over a local network.
- Use Firebase Authentication and Cloud Firestore for optional account and household features.
- Manage connected devices, groups, policies, and shared app quotas.
- Use supported remote commands, device status, and shared focus workflows.
- Request additional time and review time-governance history.
- Work with reusable rule profiles and device-health information.

Connected features require a correctly configured Firebase project or a successful local-network pairing flow. They are not available merely because the source repository is public.

### Android integration and experience
- Native small and medium home-screen widgets.
- A Quick Settings tile for shared-time status.
- Notifications, enforcement shield, and Android scheduling integrations.
- Persian and English interface strings.
- Light and dark themes.
- Configurable haptic feedback and reduced-motion behavior.
- GitHub Releases update checking.

### Optional tools
- **Gemini assistant:** user-configured Google Gemini API keys, model selection, natural-language planning, and structured action proposals. Proposed changes require user confirmation in the controller.
- **External time management:** import JSON/CSV rules, receive shared files, or fetch a configured HTTPS JSON feed.
- **Encrypted backup:** portable password-based backups and device-local Android Keystore backups.

The Android Digital Wellbeing App Timer is **not** a supported external source. The Android public API does not expose that data, and the integration reports it as unsupported rather than claiming a false connection.

See the detailed [feature catalog](docs/FEATURES.md) for a capability-by-capability overview.

## Technology

| Area | Implementation |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose and Material 3 |
| Local database | Room (current schema version 5) |
| Preferences | AndroidX DataStore |
| Authentication | Firebase Authentication |
| Cloud data | Cloud Firestore |
| Local device sync | Android NSD/mDNS and the Sync LAN protocol |
| LAN message encryption | AES-256-GCM with freshness/nonce checks |
| Backup | AES-256-GCM; PBKDF2-HMAC-SHA256 in portable password mode |
| AI integration | Direct Google Gemini API calls using a user-supplied key |
| Build | Gradle Kotlin DSL and version catalog |

The project is a native Android application; its main interface is not rendered inside an embedded WebView.

## Project structure

\`\`\`text
.
├── app/
│   ├── src/main/java/com/example/
│   │   ├── ai/             # Gemini assistant
│   │   ├── data/           # Local stores, models, Firebase repositories
│   │   ├── domain/         # Policy, quota, time, dashboard and performance engines
│   │   ├── enforcement/    # Usage monitoring and app blocking
│   │   ├── externaltime/   # JSON/CSV and HTTPS policy sources
│   │   ├── network/        # LAN discovery, protocol and cryptography
│   │   ├── security/       # Backup, PIN and biometric helpers
│   │   ├── ui/             # Screens, components, theme, haptics, localization
│   │   ├── update/         # GitHub Releases update checks
│   │   ├── viewmodel/      # UI and workflow orchestration
│   │   └── widget/         # Home widget and Quick Settings tile
│   └── src/test/           # JVM and Robolectric tests
├── docs/                   # Architecture, feature, build, privacy and QA guides
├── .github/workflows/      # Android build, tests and lint
├── firestore.rules         # Firestore authorization rules
├── firestore.test.js       # Firestore Rules Emulator tests
├── firebase.json           # Firestore Emulator and rules configuration
└── gradle/libs.versions.toml
\`\`\`

For the full module map and data-flow diagrams, read [Architecture](docs/ARCHITECTURE.md).

## Current project status

<details>
<summary><strong>Development and release status — read before distributing an APK</strong></summary>

This repository is public for source-code inspection and development. The current \`main\` branch should be treated as a **development build**, not as a statement that a production release is ready.

Some advanced capabilities have automated domain tests but still require physical-device, launcher, OEM, or two-phone verification. Firebase-backed features also depend on a real Firebase project, the named Firestore database, correctly deployed rules, and verified Authentication settings.

The current \`main\` branch:
- Includes Firestore client/rules code and Firestore Rules Emulator tests.
- Does **not** include a checked-in \`functions/\` directory or Cloud Functions deployment configuration.
- Does **not** initialize a Firebase App Check provider.
- Does not include \`google-services.json\`, production credentials, or an npm lockfile for the Firestore test dependencies.
- Still needs a complete published privacy policy, final store declarations, and physical-device QA.

There is also a branding mismatch to resolve before release: the repository is branded **Sync**, while the Android app label and \`metadata.json\` currently use **Focus**.

See the [release checklist](docs/RELEASE_CHECKLIST.md) and [implementation status reports](docs/INDEX.md). A successful build or CI run alone does not establish production readiness.

</details>

## Quick start

### Requirements

- Android Studio with a compatible Android Gradle Plugin.
- JDK 21.
- Android SDK Platform 37 and Build Tools 37.0.0.
- Android 7.0 / API 24 or newer.

Current app metadata:

- Application ID: \`com.aistudio.focussync.kqxmpv\`
- Version name: \`2.0.0\`
- Version code: \`2\`

### Clone

\`\`\`bash
git clone https://github.com/cryptoroyaa3232-cell/Sync.git
cd Sync
\`\`\`

### Configure Firebase (optional for local-only development)

For Firebase-backed features, register an Android app with the exact application ID, configure Authentication, create the named Firestore database, and place the matching \`google-services.json\` at \`app/google-services.json\`.

The config file is intentionally not part of this repository. Do not commit it or any private credentials. Follow [Firebase setup](docs/FIREBASE_SETUP.md).

### Build a Debug APK

Linux/macOS:

\`\`\`bash
./gradlew :app:assembleDebug
\`\`\`

Windows:

\`\`\`bat
gradlew.bat :app:assembleDebug
\`\`\`

The Debug APK is generated at:

\`app/build/outputs/apk/debug/app-debug.apk\`

### Run automated checks

\`\`\`bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
\`\`\`

For Firestore Rules Emulator tests, connected-device tests, and physical-device QA, see [Testing](docs/TESTING.md).

## Permissions and privacy

Some Sync features require Android special access, including Usage Access, Accessibility, overlay, notifications, exact alarms, Do Not Disturb, foreground-service, camera, and battery-optimization settings. These are sensitive permissions and must be granted by the user where required.

The Accessibility Service listens for window-state changes to support app identification and enforcement. In the strict-protection Tamper Guard path for Android Settings/installer screens, it can read visible text and content descriptions from a limited number of accessibility nodes. The feature and its scope must be understood before enabling it.

When the AI assistant is used, request context can be sent to Google's Gemini API. That context may include the user's prompt, app policies, installed-app information, connected-device details, aggregate usage, tamper count, and an optional image. Review [Privacy and data flows](docs/PRIVACY.md) before enabling connected or AI features.

The repository does not yet contain a complete published privacy policy. Do not distribute the app publicly until the policy, data-retention/deletion practices, and applicable store disclosures are complete.

## Documentation

Start with the [documentation index](docs/INDEX.md).

| Guide | Description |
|---|---|
| [Feature catalog](docs/FEATURES.md) | Detailed app capabilities and known boundaries |
| [Architecture](docs/ARCHITECTURE.md) | Code layout, storage, synchronization, and data flow |
| [Building](docs/BUILDING.md) | Toolchain, build variants, signing, and CI secrets |
| [Firebase setup](docs/FIREBASE_SETUP.md) | Authentication, Firestore database, rules, and emulator |
| [Testing](docs/TESTING.md) | Unit, Robolectric, emulator, instrumentation, and hardware QA |
| [Android permissions](docs/ANDROID_PERMISSIONS.md) | Permission rationale and platform considerations |
| [Privacy](docs/PRIVACY.md) | Data categories, destinations, and disclosure requirements |
| [Security](SECURITY.md) | Credential handling and vulnerability reporting |
| [Contributing](CONTRIBUTING.md) | Development workflow and pull-request expectations |
| [Release checklist](docs/RELEASE_CHECKLIST.md) | Required gates before public distribution |

## Contributing

Issues, documentation improvements, device testing, and carefully scoped pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. Do not post passwords, API keys, pairing secrets, user exports, or security vulnerabilities in public issues.

## License

There is currently **no LICENSE file** in this repository. Public visibility on GitHub does not grant permission to reuse, modify, or redistribute the code. An explicit license must be added by the project owner before the repository can be presented as open-source software.
