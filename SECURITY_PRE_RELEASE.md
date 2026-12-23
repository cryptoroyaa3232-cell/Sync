# Pre-release security review (Android / Firebase)

Review basis: Android Developers security guidance, Firebase App Check and Firestore Security Rules guidance, OWASP MASVS, and GitHub Actions secure-use guidance. This is a source review and hardening pass, not an external penetration test or a claim of security certification.

## Status

**Do not treat the first public release as security-complete yet.** The changes below reduce exposure, but the release blockers at the end of this document still need engineering and Firebase Console work.

## Changes applied in this branch

1. **Local secrets at rest**
   - Parent PIN hash/salt, LAN shared secret, active pairing code, and Gemini API key material are now encrypted with AES-GCM before being persisted in Preferences DataStore. New Parent PIN hashes use PBKDF2-HMAC-SHA256 with 600,000 iterations; legacy SHA-256 PINs are verified once and upgraded after a successful unlock.
   - The AES key is generated and retained by Android Keystore; it is not written to the DataStore or source tree.
   - The preference name is authenticated as AES-GCM additional authenticated data so an encrypted value cannot be moved to another preference slot and still decrypt.
   - Existing plaintext values are migrated on first store access before the config flow exposes them; subsequent writes go through the same encrypted path.
   - A Keystore loss or ciphertext authentication failure must fail closed; do not silently reset or overwrite data in such a case.

2. **Android backup and migration**
   - `android:allowBackup` is disabled.
   - Legacy backup rules and Android 12+ cloud/device-transfer rules exclude all app-private storage domains.
   - The app's own password-protected AES-GCM `.syncbak` export/import remains the supported backup path. New portable backups default to PBKDF2-HMAC-SHA256 with 600,000 iterations; older supported files remain importable, while imports are capped at 1,000,000 iterations and validated salt/IV sizes. Users must explicitly create and protect their own portable backup.

3. **Firebase App Check**
   - Release builds install the Play Integrity provider.
   - Debug builds install the App Check debug provider.
   - App Check is initialized in the Application class before app code uses Firebase.
   - The app's Gradle build now fails when `google-services.json` is missing instead of silently producing a Firebase-incomplete build.

4. **LAN pairing KDF**
   - LAN pairing now derives its AES-256 key with PBKDF2-HMAC-SHA256 at 600,000 iterations (up from 12,000).
   - LAN protocol version was bumped to v3 and its session-key domain separator changed. Both devices must install the same protocol version before LAN pairing; mixed v2/v3 devices are intentionally rejected.

5. **External import boundary**
   - Shared/imported payloads are restricted to the supported JSON/CSV/plain-text MIME types.
   - Both text extras and content-provider streams are capped at `ExternalTimeSyncEngine.MAX_PAYLOAD_BYTES` (512,000 bytes).
   - URI imports must use `content://`; the display filename is sanitized before it is passed into UI state.

6. **Firestore pairing-token lifetime**
   - New pairing-token documents are constrained by Rules to a future expiry no more than six minutes after server request time to tolerate up to one minute of client clock skew; the app's normal token TTL remains five minutes.
   - Non-creator reads are limited to active, unused tokens inside that short window. Creators can still inspect their own tokens and check missing IDs for collision handling.
   - Emulator test cases were added for expired and used token reads.

7. **Build pipeline**
   - GitHub Actions now requests only `contents: read`.
   - Third-party actions used by the build workflow are pinned to full commit SHAs.
   - Release signing secrets must be either all present or all absent; when present, the upload keystore is decoded, checked for the expected `upload` alias, and given restrictive file permissions.
   - Build artifacts expire after seven days.

## Release blockers / required follow-up

### P0 — Pairing token secret is still readable during its active window

The current client pairing protocol reads `pairingTokens/{sixDigitCode}` directly from Firestore. The document still contains `tokenSecret`. Therefore, any signed-in client able to guess a valid six-digit code during its five-minute window can read the stored secret. Short TTL and App Check reduce the attack window and automated abuse; they do **not** make this protocol safe against a determined authenticated attacker.

**Required before public family-pairing release:** move redemption to a trusted callable Cloud Function/backend that validates the full secret, performs atomic single-use redemption, and never returns the stored secret to a client that only knows the six-digit code. Alternatively redesign the document ID around a high-entropy secret-derived token and update the complete client/rules/test flow. Do not solve this by simply hiding the field in the UI.

### P0 — LAN transport still opts into cleartext HTTP

`LanSyncEngine` currently connects to dynamically discovered local IP addresses using `http://`. The app uses an application-level encrypted message protocol, but the Android manifest still has `usesCleartextTraffic="true"` globally because restricting cleartext to a fixed hostname would break the dynamic LAN endpoints.

**Required before calling LAN sync transport hardened:** migrate the LAN transport to authenticated TLS (with a deliberate certificate/key lifecycle and peer verification), then set cleartext traffic to false and test pairing, sync, command delivery, and reconnect behavior on supported Android versions. Do not flip the manifest flag before that migration: it would break the current LAN sync feature.

### P1 — Complete Firebase App Check setup in the Console

The provider code is in the app, but enforcement is a Firebase project setting and was not changed by this repository update.

1. In Google Play Console, link the Play Integrity API to the same Google Cloud project used by Firebase (for a Play distribution).
2. In Firebase Console, register the Android app under **App Check → Apps → Play Integrity** using the SHA-256 fingerprint for the actual signing certificate. For Play releases, use the Play App Signing certificate fingerprint; for local debug, register only trusted debug tokens as appropriate.
3. Ship a build that sends App Check tokens and inspect App Check metrics.
4. Enable enforcement for Firestore only after legitimate traffic is confirmed and the debug/release signing paths are registered. App Check supplements; it does not replace Authentication or Firestore Rules.

### P1 — Confirm PIN KDF latency on supported devices

New PIN derivation and verification now use 600,000 PBKDF2-HMAC-SHA256 iterations and are dispatched away from the UI thread. Benchmark first unlock and failed unlock on the lowest supported Android devices, including sustained failure/lockout behavior. The implementation accepts the legacy SHA-256 format only for successful migration; new PINs never use the legacy fast hash.

### P1 — Verify the encrypted DataStore migration on real devices

The migration is implemented in code, but it must be tested with:
- an install containing existing plaintext PIN/LAN/Gemini values;
- app update without data loss;
- process death/restart after migration;
- a wrong-purpose or corrupted ciphertext (must fail closed);
- uninstall/reinstall behavior (Keystore-bound data must not be expected to survive).

### P1 — Run Firestore Rules tests against the configured emulator

`firestore.test.js` exists and now includes pairing-token expiry cases. The repository currently has no Node package manifest/lockfile, so these tests are not yet part of the Android Gradle workflow. Before deployment, run the rules tests with `@firebase/rules-unit-testing` against the Firestore emulator and add a reproducible locked Node test setup to CI.

### P2 — Verify all exported Android entry points and release signing

- Keep the launcher/import Activity exported because Android launcher/share entry points require it, but maintain strict intent validation.
- Device Admin, Quick Settings Tile and AppWidget exports are platform integration points; verify their required platform permissions and test on real devices.
- Configure a dedicated release upload key via repository secrets. Never use the debug keystore for release signing and never commit a keystore or service-account JSON.
- If distributing through Google Play, confirm Play App Signing and recovery of the upload key before the first production upload.

## Verification to run before merging/releasing

- `./gradlew :app:testDebugUnitTest`
- `./gradlew :app:lintDebug`
- `./gradlew :app:assembleDebug`
- `./gradlew :app:assembleRelease` (only after release signing secrets are configured)
- Firestore Emulator Rules tests from `firestore.test.js`
- A real-device test matrix covering Google sign-in, App Check, backup/export/import, LAN pairing, LAN sync, command delivery, notification actions, accessibility enforcement, boot recovery, and external imports.

## References

- Android app security best practices: https://developer.android.com/privacy-and-security/security-best-practices
- Android Keystore / cryptography: https://developer.android.com/privacy-and-security/cryptography
- Android network security configuration: https://developer.android.com/privacy-and-security/security-config
- Android Auto Backup and data-extraction rules: https://developer.android.com/identity/data/autobackup
- Firebase App Check with Play Integrity: https://firebase.google.com/docs/app-check/android/play-integrity-provider
- Firebase Firestore Rules testing: https://firebase.google.com/docs/firestore/security/test-rules-emulator
- Firebase security checklist: https://firebase.google.com/support/guides/security-checklist
- OWASP MASVS: https://mas.owasp.org/MASVS/
- GitHub Actions secure use: https://docs.github.com/en/actions/reference/security/secure-use
