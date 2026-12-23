# Building Sync

This guide applies to the current \`main\` branch.

## Toolchain

The versions are defined in \`gradle/libs.versions.toml\` and the Gradle wrapper:

| Component | Current project setting |
|---|---|
| Android application plugin | 9.1.1 |
| Kotlin | 2.4.21 |
| Compose BOM | 2026.06.01 |
| JDK | 21 |
| Android compile SDK | 37 |
| Android Build Tools | 37.0.0 |
| Minimum Android version | Android 7.0 / API 24 |
| Application ID | \`com.aistudio.focussync.kqxmpv\` |
| Version name / code | \`2.0.0\` / \`2\` |

Install the matching Android SDK components and accept Android SDK licenses before building. Use the wrapper supplied by the repository rather than a globally installed Gradle version.

## Clone

\`\`\`bash
git clone https://github.com/cryptoroyaa3232-cell/Sync.git
cd Sync
\`\`\`

Open the root folder in Android Studio or build from a terminal.

## Firebase configuration

The Google Services Gradle plugin is configured to warn when \`app/google-services.json\` is missing, but Firebase-backed runtime features still require a matching configuration.

For connected builds:

1. Create/configure the Firebase project as described in [Firebase setup](FIREBASE_SETUP.md).
2. Download the Android \`google-services.json\` for application ID \`com.aistudio.focussync.kqxmpv\`.
3. Place it at \`app/google-services.json\`.
4. Keep the file out of Git and do not attach it to public issues or pull requests.

The file is not tracked in this repository.

## Debug build

Linux/macOS:

\`\`\`bash
./gradlew :app:assembleDebug
\`\`\`

Windows:

\`\`\`bat
gradlew.bat :app:assembleDebug
\`\`\`

Output:

\`app/build/outputs/apk/debug/app-debug.apk\`

## Tests and lint

\`\`\`bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
\`\`\`

See [Testing](TESTING.md) for Firestore Emulator and physical-device coverage.

## Release APK and AAB

The Release build is configured to use the existing upload key with alias \`upload\`. The signing config reads these environment variables:

| Variable | Purpose |
|---|---|
| \`KEYSTORE_PATH\` | Path to the existing upload keystore; defaults to \`<project-root>/my-upload-key.jks\` |
| \`STORE_PASSWORD\` | Keystore password |
| \`KEY_PASSWORD\` | Password for the \`upload\` key alias |

Do not create a replacement key for an application that already has an established signing identity. Back up the existing keystore and passwords securely and separately from the repository. Never paste them into chat, issues, pull requests, or source files.

Build both release formats:

\`\`\`bash
./gradlew :app:assembleRelease :app:bundleRelease
\`\`\`

Outputs:

- APK: \`app/build/outputs/apk/release/app-release.apk\`
- AAB: \`app/build/outputs/bundle/release/app-release.aab\`

The AAB is the Android App Bundle format commonly used for Google Play. A successful Gradle task is not, by itself, proof that the app is ready for store publication. Verify the signing certificate, install/upgrade behavior, permissions, and production backend before distribution.

## GitHub Actions

The workflow is \`.github/workflows/android-build.yml\`. It runs for pushes and pull requests targeting \`main\` or \`master\`, and for manual dispatch.

Current repository Actions secrets expected by the workflow:

| Secret | Required? | Purpose |
|---|---|---|
| \`GOOGLE_SERVICES_JSON_BASE64\` | Yes | Base64-encoded matching \`google-services.json\` |
| \`DEBUG_KEYSTORE_BASE64\` | Yes | Stable debug keystore matching the Debug signing configuration |
| \`RELEASE_KEYSTORE_BASE64\` | Optional | Existing production upload keystore, Base64-encoded |
| \`STORE_PASSWORD\` | Optional as a set | Release keystore password |
| \`KEY_PASSWORD\` | Optional as a set | Password for alias \`upload\` |

The three Release secrets must all be present for the workflow to build and upload signed Release APK/AAB artifacts. Without them, the workflow skips signed Release artifacts but still runs the Debug build, unit/Robolectric tests, and Android Lint.

Forked pull requests do not receive repository secrets by default. Because the current workflow requires Firebase and debug-keystore secrets at the beginning, CI for an external fork may stop before building. Maintainers should review this limitation before inviting external contributions.

## Signing and artifact handling

- Never commit \`.jks\`, \`.keystore\`, \`.p12\`, \`.pfx\`, private keys, or signing properties.
- Do not use the debug keystore to distribute production builds.
- Keep CI artifacts private to trusted maintainers until they have been reviewed.
- Verify artifact origin and signing certificate before installing a release build.
- Do not describe a workflow artifact as a public release unless a release has actually been published.

## Clean build

\`\`\`bash
./gradlew clean
./gradlew :app:assembleDebug
\`\`\`

On Windows replace \`./gradlew\` with \`gradlew.bat\`.