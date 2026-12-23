# Contributing to Sync

Thank you for taking the time to improve Sync. Bug reports, careful testing, documentation corrections, accessibility feedback, and code contributions are welcome.

## Before opening an issue

- Search existing issues and pull requests.
- Use the Bug Report or Feature Request template.
- Include Android version, device model, app version/commit, reproduction steps, and expected versus actual behavior.
- Remove email addresses, account identifiers, API keys, tokens, pairing QR codes, backup contents, and other private data from logs and screenshots.

Do not report a suspected security vulnerability in a public issue. Follow [SECURITY.md](SECURITY.md).

## Development setup

Follow [Building](docs/BUILDING.md) to install the Android toolchain, configure a development Firebase project if needed, build the app, and run tests.

The app uses Kotlin, Jetpack Compose, Room, DataStore, Firebase Android libraries, and Gradle. Dependency versions are managed in \`gradle/libs.versions.toml\`.

## Before submitting a pull request

Run the checks relevant to your change:

\`\`\`bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
\`\`\`

For changes to Firestore Rules, also run the Rules Emulator tests described in [Testing](docs/TESTING.md).

If a behavior needs hardware, launcher, permission, or two-device validation, say so explicitly in the pull request. Do not label it verified based only on compilation.

## Engineering expectations

- Keep domain calculations independent of Android APIs where practical.
- Preserve offline behavior and queued synchronization semantics.
- Do not remove existing functionality unless the change explicitly targets it and the impact is documented.
- Treat Room migrations, Firestore schema/rules, LAN protocol, backup envelope, DataStore keys, and app permissions as compatibility-sensitive.
- Add or update tests for policy evaluation, quota calculations, parsing, cryptography, and state transitions.
- Keep Firebase, Gemini, and external-provider credentials out of source code.
- Explain new permissions and network destinations in the user experience and privacy documentation.
- Keep Persian RTL and English LTR behavior in mind.
- Respect reduced-motion and performance-mode settings.
- Avoid claims about battery savings, security, or compatibility unless they have been measured or verified.

## Pull request content

A good pull request should include:
- The user problem and proposed change.
- A concise implementation summary.
- Tests and devices actually used.
- Screenshots or recordings for visible UI changes, after removing private information.
- Data, permissions, backend, and migration impact.
- Known limitations and follow-up work.

## Project license

No LICENSE file is currently present. Until a license is added by the project owner, do not assume that contributions or existing source code are available for unrestricted reuse, modification, or redistribution.