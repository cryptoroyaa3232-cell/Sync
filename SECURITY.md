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

The release-preparation branch now includes the Play Integrity provider for Release builds and the debug provider for Debug builds, initialized by the application class before Firebase features are used. Callable functions for invitation create/revoke/redeem and extension grants enforce App Check in code. Firebase Console registration, release certificate SHA-256 association, debug-token registration, and production enforcement rollout are still deployment tasks.

## Household invitation security

The earlier client-side flow exposed short six-digit invitation documents to any authenticated account and accepted manual redemption without the separate QR secret. The release-preparation branch replaces that flow:

- Firestore clients are denied all direct reads and writes to `pairingTokens` and `pairingRateLimits`.
- Invite creation, revocation, and redemption use trusted callable Cloud Functions with Firebase Authentication and App Check enforcement.
- The backend stores only a SHA-256 hash of a randomly generated 256-bit secret, never the raw secret.
- Both QR and manual redemption require the full secret. A six-digit code alone is rejected.
- Redemption uses a Firestore transaction to mark the token used and add the member/manager role atomically.
- Failed redemption attempts are rate-limited per account and, when available, per request IP. Only hashes of those identifiers are stored.
- Shared extension grants are also server-authoritative: members cannot write the shared `extensionState/current` document directly. The callable verifies household membership and active device ownership, checks the manager-configured weekly tier limits and once-per-app-per-day rule, then derives and stores the expiry on the server.
- Weekly quota configuration remains manager-only. Strict focus sessions and command permissions are role-checked by Firestore Rules. Device usage, health, acknowledgements, tamper and override records are tied to the active device owner where applicable.

These controls are **implemented in the branch**, but must not be considered active in production until the updated Firestore rules and Cloud Functions are deployed to the correct Firebase project and tested there. App Check enforcement for callable functions is configured in source; console registration and Play Integrity rollout remain deployment steps.

## Client-side security limits

Anything shipped in an APK can be inspected or extracted. Obfuscation and resource shrinking increase reverse-engineering effort but do not protect embedded API keys or secrets. Do not rely on client-side checks as the only authorization boundary for cloud data or privileged operations.
