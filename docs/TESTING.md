# Testing and verification

Sync has JVM/unit tests, Robolectric tests, a small Android instrumentation-test source set, and Firestore Rules Emulator tests. These test layers cover different boundaries and must not be treated as interchangeable.

## 1. JVM and Robolectric tests

Run:

\`\`\`bash
./gradlew :app:testDebugUnitTest
\`\`\`

This is the main automated test task used by the current Android GitHub Actions workflow. The test source tree includes coverage for:

- Authentication and diagnostics helpers.
- Cross-device domain behavior.
- Dashboard aggregation.
- Enforcement and quota calculations.
- Extension and personal-LAN synchronization.
- External time import and reconciliation.
- Haptic-feedback rules.
- LAN cryptography and protocol parsing.
- Offline behavior using Robolectric.
- Performance and motion engines.
- Security hardening helpers.
- Time governance and the seven capability implementations.
- Visual-motion/theme calculations.

Review the test source itself for exact assertions and fixtures.

## 2. Android Lint

Run:

\`\`\`bash
./gradlew :app:lintDebug
\`\`\`

Review the generated report under:

\`app/build/reports/lint-results-debug.html\`

A zero-error lint result does not mean there are no warnings, runtime issues, or Play policy concerns. Triage warnings rather than hiding them indiscriminately.

## 3. Instrumented tests

The repository includes an Android instrumentation test source set under \`app/src/androidTest/\`. To run connected instrumentation tests, attach a compatible device or emulator and use:

\`\`\`bash
./gradlew :app:connectedDebugAndroidTest
\`\`\`

The current instrumentation source set is small; most existing automated logic coverage is in local JVM/Robolectric tests. Do not imply that the full UI has been validated across Android devices solely because this task passes.

## 4. Firestore Rules Emulator tests

The root file \`firestore.test.js\` uses Node's built-in test runner and \`@firebase/rules-unit-testing\`. It currently exercises these high-level cases:

1. Unauthenticated users are denied.
2. An owner can manage permitted profile/device/policy/quota data.
3. Cross-user access is blocked and append-only event data cannot be modified.
4. Completed focus sessions cannot be reopened/modified through the tested path.
5. Time requests, manager decisions, and append-only time-ledger behavior are constrained.

The repository does not currently include a Node \`package.json\` or lockfile for this test file. For a local one-off test setup, install Node.js, the Firebase CLI, and the two JavaScript packages used by the test:

\`\`\`bash
npm install --no-save firebase firebase-tools @firebase/rules-unit-testing
npx firebase-tools emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
\`\`\`

The test file defaults to \`127.0.0.1:8085\`, matching the checked-in Firebase Emulator configuration. If you change the emulator host/port, set \`FIRESTORE_EMULATOR_HOST\` accordingly.

Because package versions are not pinned in a manifest, this is not yet a reproducible dependency installation. A committed package manifest and lockfile should be added before treating this test setup as production-grade CI.

## 5. Current GitHub Actions coverage

Workflow: \`.github/workflows/android-build.yml\`

The current workflow:
- Restores Firebase Android configuration from a GitHub Actions secret.
- Restores the stable Debug keystore from a secret.
- Builds the Debug APK.
- Builds and uploads Release APK/AAB only when all three Release signing secrets are available.
- Runs unit/Robolectric tests.
- Runs Android Lint.

The current workflow does **not** run the Firestore Emulator test file, does not run connected Android instrumentation tests, and does not provide physical-device QA. Fork PRs also do not receive repository secrets by default; see [Building](BUILDING.md).

## 6. Physical-device verification checklist

Before public release, test on multiple physical Android devices and Android versions, not just one emulator.

- Permission onboarding, permission revocation, and returning from Android Settings.
- Usage Access data correctness and app category matching.
- Accessibility Service enable/disable, background restrictions, and split-screen/multi-window behavior.
- App blocking under screen-off, Doze, battery saver, reboot, time change, and OEM task-killer settings.
- Overlay and notification fallbacks.
- Exact alarms and Do Not Disturb behavior.
- Daily/weekly quota boundary and timezone/date rollover behavior.
- Offline mode, reconnect, event queue flush, duplicate/replayed events, and clock changes.
- Two-device pairing and revocation over LAN.
- Two-device/household Firebase synchronization using the real deployed rules.
- Shared time requests, manager approval, ledger and rule-profile consistency.
- Backup export/import, incorrect password, tampered backup, and device-local Keystore behavior.
- Camera/QR pairing on supported and unsupported devices.
- Small/medium widget pinning, resizing, stale-state display, and Quick Settings tile.
- Persian RTL, English LTR, large font scale, TalkBack, compact screens, and tablets.
- Battery and frame measurements using Android Studio Profiler / Perfetto.

Record device model, Android version, test steps, expected result, actual result, and relevant sanitized logs for each issue.