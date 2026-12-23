# Production Release Checklist

**Status at inspection (23 December 2026):** The release candidate now produces signed APK/AAB artifacts with the existing custom upload key and has passed the full baseline CI. It is still **not approved for public production release** until backend deployment, Firebase Console setup, privacy/store disclosures, and physical-device QA are complete.

## Verified from the repository / latest CI run

- [x] Native Android application using Kotlin and Jetpack Compose.
- [x] Application ID and current version recorded: `com.aistudio.focussync.kqxmpv`, `2.0.0 (2)`.
- [x] Google Play target API policy baseline: the app targets API 37; Google Play's requirement for new apps and updates from 31 August 2026 is API 36 or higher. Re-check the Play Console policy when submitting.
- [x] Manifest declares `allowBackup=false`.
- [x] Global cleartext traffic is disabled; loopback HTTP is separately scoped in `network_security_config.xml`.
- [x] Release build enables R8/ProGuard minification and resource shrinking.
- [x] Firestore rules include a deny-by-default fallback and owner/household-scoped matches.
- [x] CI restored and validated Firebase Android configuration on the latest run.
- [x] CI debug APK build passed on 23 December 2026.
- [x] Unit and Robolectric tests passed on 23 December 2026.
- [x] Firebase Cloud Functions unit tests and Firestore Rules Emulator tests passed in CI (run #98).
- [x] Release signing secrets are available to CI; the existing keystore passed validation for alias `upload`.
- [x] CI produced Release APK and Google Play AAB artifacts using the existing custom upload key (run #98).
- [x] Android Lint reported 0 errors, 112 warnings, and 1 hint in run #98. Warnings remain for triage; they were not suppressed.
- [x] Household invite create/revoke/redeem moved to authenticated, App Check-enforced Cloud Functions; manual redemption requires the 256-bit secret.
- [x] Direct Firestore access to `pairingTokens` and `pairingRateLimits` is denied; invite secrets are stored only as SHA-256 hashes.
- [x] Direct client requests to bypass Android battery optimization are removed; the app now opens Android's user-controlled battery-optimization settings list.

## Blocking gates

- [ ] **Android Lint:** run #98 passed with 0 errors, 112 warnings, and 1 hint. Latest run #102 is rechecking the membership-rule tests, battery-settings change, and APK/AAB signature-verification step; its Android job is still in the Debug APK build stage at the latest status check. Confirm the full current run passes and review remaining warnings (especially dependency drift and Compose style) before store submission; do not suppress checks just to turn CI green.
- [ ] **Production signing custody:** the existing dedicated upload key is already configured in GitHub Actions and CI has built signed APK/AAB artifacts with alias `upload`. Keep an encrypted offline backup of the same key and credentials, verify its SHA-256 certificate fingerprint matches the Firebase/Play Console configuration, and never rotate or regenerate it casually.
- [ ] **Firebase App Check console setup:** code now initializes Play Integrity in Release and a debug-only provider in Debug; callable invite functions enforce App Check. Register the production app/certificate with Firebase App Check, configure Play Integrity and the debug token securely, validate traffic metrics, then enable enforcement for the intended Firebase services.
- [ ] **Deploy and verify hardened household pairing:** the code now uses App Check-protected create/revoke/redeem callable Functions; the raw 256-bit secret is never stored, manual redemption requires it, direct client access to token/rate-limit collections is denied, and membership is updated atomically on the server. Deploy Functions and Firestore rules to staging/production, then test abuse, expiry, wrong secret, replay, rate limits, and manager membership changes. These code changes are not active in production until deployed.
- [ ] **Google sign-in:** confirm Google provider is enabled, Web OAuth client is correct, OAuth consent is ready, and SHA-1/SHA-256 fingerprints for the actual release signer are registered. Test fresh sign-in and account chooser on physical Google Play Services devices.
- [ ] **Firestore rules:** the emulator suite is part of CI and passed on run #98 and again in the security job of run #102. Run #102 includes tests preventing managers from adding/promoting arbitrary UIDs by direct writes. Deploy the reviewed rules to the intended named Firestore database and verify the deployed rules/version.
- [ ] **CI reproducibility:** direct root/Functions npm dependencies are pinned and tested in CI. Commit an npm lockfile and switch CI to `npm ci` before production so transitive dependencies are locked as well.
- [ ] **Privacy policy:** a code-informed publication draft now exists at `docs/PRIVACY_POLICY_DRAFT.md`, but it is not publishable yet. Fill all controller/contact, retention/deletion, minors/consent, vendor/transfer placeholders, obtain qualified review, publish at a stable HTTPS URL, and link it in Google Play and the app.
- [ ] **Google Play Data safety:** complete declarations from production data flows; accurately disclose Usage Access, Accessibility, overlay, notifications, camera (if used), and cloud sync.
- [ ] **Permission review:** verify each special permission is requested only when the related feature is enabled, has an in-app explanation, and degrades safely when denied.
- [ ] **Release QA:** test install, upgrade from previous builds, uninstall/data deletion, offline operation, LAN pairing, account sign-in/out, household roles, backup/restore, battery use, Android 7 through current Android, and major OEM background restrictions.
- [ ] **Release artifact:** run #101 now verifies the APK with `apksigner`, the AAB with `jarsigner`, and uploads SHA-256 checksums plus certificate evidence. Confirm this job passes, retain the evidence securely, compare the signer fingerprints with Firebase/Play Console, run a malware scan, and test install/update on a clean device.
- [ ] **Store readiness:** finalize app name, icon, screenshots, feature graphic, content rating, support contact, changelog, and staged rollout/rollback plan.

## Required GitHub Actions secrets

The existing production signing configuration in `app/build.gradle.kts` uses alias `upload`; the configured GitHub Actions secrets were validated in run #98. Do not create a replacement keystore. Preserve the existing values and keep a separate secure offline backup.

### Android CI
- `GOOGLE_SERVICES_JSON_BASE64`
- `DEBUG_KEYSTORE_BASE64`

### Signed release
- `RELEASE_KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

The debug artifact is not a production deliverable. The release workflow must pass signature verification and all remaining deployment/QA gates before publishing a version tag.

## Release go/no-go

A release is **GO** only when every blocking gate above is complete, the signed release workflow succeeds using the existing upload key, Firebase production controls and deployed callable functions are verified, and the APK/AAB have passed device-level QA. Otherwise keep the version in internal testing.
