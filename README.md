# Sync — Digital Wellbeing & Focus for Android

**Make your screen time intentional. Protect your focus. Take control of your digital habits.**

Sync is a native Android digital-wellbeing application that helps you understand and manage how you use your phone. It brings app-usage limits, shared time quotas, focus sessions, device controls, and usage insights into one Android experience.

Built with **Kotlin** and **Jetpack Compose**, Sync combines on-device enforcement with optional Firebase-powered services for connected devices and shared experiences.

[فارسی](README.fa.md)

---

## What Sync is designed to do

Phones make it easy to stay connected, but they can also make it easy to lose time. Sync is designed to help turn screen-time intentions into practical rules: choose the apps you want to manage, define limits and schedules, create focus sessions, and review how your time is spent.

Sync is not intended to replace personal discipline or make decisions on your behalf. It provides tools that help make digital habits more visible and manageable.

## Features

### App usage and limits
- Monitor app usage and review usage information.
- Configure daily and weekly app quotas.
- Set app policies, schedules, and allowed or blocked app lists.
- Apply rules locally, with support for shared quotas and connected devices where configured.
- Use focus sessions to create dedicated time for work, study, or rest.

### Shared devices and household controls
- Connect Android devices to shared experiences.
- Manage shared app policies and device groups.
- Request additional time and review time-related activity.
- Use device-health information and remote-device status where connected features are enabled.

### Insights and Android integration
- Review usage trends through analytics and calendar-style usage views.
- Use the native Android home-screen widget.
- Access supported controls through the Android Quick Settings tile.
- Configure the app with Persian or English interface language.
- Choose light or dark appearance.

### Backup and data handling
- The project includes encrypted backup and restore functionality.
- Local application data uses Android's Room database.
- Connected and synchronization features use Firebase services when configured.

> **Implementation note:** Some advanced capabilities are implemented in the source but still require verification on physical Android devices, launchers, or multiple phones. See [Feature Implementation Status](docs/FEATURE_IMPLEMENTATION_STATUS.md) for the current engineering status. Do not interpret a listed implementation as a claim that every device-specific behavior has been fully verified.

## Built with

- **Kotlin** — application language
- **Jetpack Compose** — native Android UI
- **Room** — local database
- **Firebase Authentication & Cloud Firestore** — optional account and synchronization infrastructure
- **Gradle** — build system

Sync is a native Android application. Its main interface is built with Jetpack Compose rather than an embedded WebView.

## Project status

<details>
<summary><strong>Development status and release notes</strong></summary>

This repository is public for source-code review and development. The current default branch should be treated as a **development build**, not as a statement that a production release is ready.

Some advanced functionality still requires physical-device testing. Firebase-backed functionality also depends on the Firebase project configuration and deployed backend rules. Build success alone does not verify real-world multi-device behavior, permission flows, data handling, or production service configuration.

Before distributing a production build, complete device testing, Firebase configuration and security review, privacy disclosures, and the release checklist maintained by the project.

</details>

## Getting started

### Requirements

- Android Studio with a compatible Android Gradle Plugin
- JDK 21
- Android SDK Platform 37 / Build Tools 37.0.0
- An Android device or emulator running **Android 7.0 (API 24) or newer**

The current application ID is:

`com.aistudio.focussync.kqxmpv`

The current version metadata is **2.0.0 (versionCode 2)**.

### Clone the repository

```bash
git clone https://github.com/cryptoroyaa3232-cell/Sync.git
cd Sync
```

### Configure Firebase (for connected features)

The repository does not include a project's private Firebase configuration. To use Firebase-backed features:

1. Create a Firebase project.
2. Register an Android app with the application ID shown above.
3. Enable and configure the Firebase services used by the app.
4. Download the matching `google-services.json` and place it in `app/google-services.json`.
5. Review the Firebase configuration and Firestore rules for your own project before deploying.

Keep private credentials and signing materials out of source control. Never commit service-account keys, keystores, passwords, or local `.env` files.

### Build

On macOS or Linux:

```bash
./gradlew :app:assembleDebug
```

On Windows:

```bat
gradlew.bat :app:assembleDebug
```

The generated Debug APK is placed under:

`app/build/outputs/apk/debug/`

### Run tests

```bash
./gradlew :app:testDebugUnitTest
```

To run Android Lint:

```bash
./gradlew :app:lintDebug
```

## Permissions and privacy

Some Sync features need Android special permissions, such as Usage Access, Accessibility, notifications, overlay, exact alarms, or Do Not Disturb access. These permissions are used for their corresponding app functionality and must be granted by the user through Android settings where required.

Usage-related information can be sensitive. Review the app's data flows and Firebase configuration before using connected features with real user data. The project still needs a complete, published privacy policy and final distribution disclosures before a public production release. Do not assume that publishing the source repository alone completes those obligations.

## Documentation

- [Feature implementation and verification status](docs/FEATURE_IMPLEMENTATION_STATUS.md)
- [Haptic implementation status](docs/HAPTIC_IMPLEMENTATION_STATUS.md)
- [Performance modes implementation status](docs/PERFORMANCE_MODES_IMPLEMENTATION_STATUS.md)
- [Visual motion implementation status](docs/VISUAL_MOTION_IMPLEMENTATION_STATUS.md)
- [UI alignment and settings refactor status](docs/UI_ALIGNMENT_SETTINGS_REFACTOR_STATUS.md)

## Contributing

Issues, testing feedback, and constructive contributions are welcome.

When reporting a bug, include:
- The Android version and device model.
- The steps needed to reproduce the issue.
- What you expected to happen and what actually happened.
- Relevant logs, after removing account details, tokens, and other private information.

Please do not publish exploitable vulnerability details or credentials in public issues.

## Security

Do not commit passwords, API secrets, signing keys, keystores, Firebase service-account files, or personal data. Treat client-side application code as inspectable: never embed server-only credentials in the APK.

If you discover a security issue, report it privately to the repository owner instead of posting exploit instructions or sensitive details publicly.

## License

No license file is currently included in this repository. Until a license is added, do not assume that the source code is available for unrestricted reuse, modification, or redistribution.
