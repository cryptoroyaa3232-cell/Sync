# Security Policy

## Supported release

The repository is currently pre-release. Do not treat a green debug CI run as evidence that the signed production app or Firebase backend is ready for public use. Track all release gates in [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md).

## Reporting a vulnerability

Please do not publish exploitable details, credentials, personal data, or proof-of-concept attacks in a public issue. Use GitHub's private vulnerability reporting / Security Advisories for this repository when available. Include the affected version or commit, impact, and a minimal reproduction that does not expose real user data.

## Secrets and signing material

- Never commit `.env`, `.env.*`, `google-services.json`, Firebase Admin SDK service-account JSON, private keys, keystores, or signing properties.
- `google-services.json` is an Android client configuration file, not a Firebase Admin credential. Its presence does not secure Firebase resources. Security must be enforced by Authentication, restrictive Firestore/Storage rules, and appropriately configured App Check.
- Never embed Firebase Admin credentials, service-account private keys, or server-only API keys in the Android client.
- Use GitHub Actions **Secrets**, not repository variables, for CI credentials.
- Keep production signing material in a separate encrypted offline backup. Use the `upload` alias expected by `app/build.gradle.kts`.
- Do not use the stable debug keystore to sign a public release.
- Rotate any credential that is accidentally committed or exposed; deleting the file in a later commit does not remove it from Git history.

## Firebase production controls

Before enabling public accounts or cross-device sync:

1. Verify the deployed Firestore rules are the reviewed `firestore.rules` file and run the Firestore Emulator tests.
2. Enable Firebase App Check with Play Integrity for production Android traffic and enforce it for supported Firebase services only after validating legitimate release traffic. Use a debug provider only for local/emulator development.
3. Confirm Google Authentication is configured for the production package and the correct debug/release signing fingerprints.
4. Configure provider quotas, budget alerts, abuse monitoring, and data-retention/deletion procedures.
5. Confirm that household membership and role changes cannot be forged by a client, and test the pairing-token lifecycle under the emulator.

As inspected on 23 December 2026, App Check dependencies are commented out in the Android build file and no App Check initialization is present in the main activity. Treat App Check as a production hardening requirement, not an already completed control.

## Household invitation security

The current release candidate uses short 6-digit Firestore pairing document IDs. The Firestore rules permit authenticated users to read a document by an exact six-digit ID, and the current manual-code redemption path does not require the separate QR secret. This creates a guessing/enumeration risk for active invitations; App Check alone is not a substitute for rate limiting or high-entropy invite credentials.

Until this is redesigned and tested, do not enable public cross-account household pairing for production users. Use a server-side redemption endpoint with per-account/device/IP throttling and one-time atomic redemption, or require a high-entropy secret for every redemption path. Add emulator/integration tests proving invalid attempts are throttled and secrets cannot be omitted.

## Client-side security limits

Anything shipped in an APK can be inspected or extracted. Obfuscation and resource shrinking increase reverse-engineering effort but do not protect embedded API keys or secrets. Do not rely on client-side checks as the only authorization boundary for cloud data or privileged operations.
