# Production Release Checklist

**Status at inspection:** Not ready for public production release (23 December 2026). This checklist is intentionally conservative; do not mark a gate complete based only on a successful debug APK.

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

## Blocking gates

- [ ] **Android Lint:** the first PR run reported 19 errors and 112 warnings. A later CI run on 23 December 2026 passed Lint after targeted fixes; confirm the latest commit's run remains green and review any new warnings. Do not suppress checks just to turn CI green.
- [ ] **Production signing:** retain and securely back up the existing dedicated production upload key. Add/map it to GitHub Actions as `RELEASE_KEYSTORE_BASE64`, with `STORE_PASSWORD` and `KEY_PASSWORD`. Validate that its alias is `upload`. Do not generate or substitute a new signing key, and never use the debug key. The current CI run reported these expected secret variables as incomplete, so no signed release APK/AAB has been produced.
- [ ] **Firebase App Check console setup:** code now initializes Play Integrity in Release and a debug-only provider in Debug; callable invite functions enforce App Check. Register the production app/certificate with Firebase App Check, configure Play Integrity and the debug token securely, validate traffic metrics, then enable enforcement for the intended Firebase services.
- [ ] **Deploy and verify hardened household pairing:** create/revoke/redeem now run through App Check protected callable Functions; the raw 256-bit secret is never stored, manual redemption requires it, direct client access to token/rate-limit collections is denied, and membership is updated atomically on the server. Deploy the new Functions and Firestore rules to staging/production and test abuse, expiry, wrong secret, replay, and rate-limit paths.
- [ ] **Google sign-in:** confirm Google provider is enabled, Web OAuth client is correct, OAuth consent is ready, and SHA-1/SHA-256 fingerprints for the actual release signer are registered. Test fresh sign-in and account chooser on physical Google Play Services devices.
- [ ] **Firestore rules:** the emulator test suite is now part of a separate Firebase security CI job and passed once on 23 December 2026; re-confirm on the latest commit, review every collection and role transition, deploy the reviewed rules to staging/production, and verify deployed rules/version.
- [ ] **CI reproducibility:** direct root/Functions npm dependencies are pinned and tested in CI. Commit an npm lockfile and switch CI to `npm ci` before production so transitive dependencies are locked as well.
- [ ] **Privacy policy:** a code-informed publication draft now exists at `docs/PRIVACY_POLICY_DRAFT.md`, but it is not publishable yet. Fill all controller/contact, retention/deletion, minors/consent, vendor/transfer placeholders, obtain qualified review, publish at a stable HTTPS URL, and link it in Google Play and the app.
- [ ] **Google Play Data safety:** complete declarations from production data flows; accurately disclose Usage Access, Accessibility, overlay, notifications, camera (if used), and cloud sync.
- [ ] **Permission review:** verify each special permission is requested only when the related feature is enabled, has an in-app explanation, and degrades safely when denied.
- [ ] **Release QA:** test install, upgrade from previous builds, uninstall/data deletion, offline operation, LAN pairing, account sign-in/out, household roles, backup/restore, battery use, Android 7 through current Android, and major OEM background restrictions.
- [ ] **Release artifact:** inspect signed APK/AAB, verify signer fingerprints, run a malware scan, retain SHA-256 checksums, and test installation/update on a clean device.
- [ ] **Store readiness:** finalize app name, icon, screenshots, feature graphic, content rating, support contact, changelog, and staged rollout/rollback plan.

## Required GitHub Actions secrets

The existing production signing configuration in `app/build.gradle.kts` uses alias `upload`. It is not necessary to create another keystore. The failed CI check means the exact environment names below were not all supplied to the workflow; map the already existing key and its credentials to those names.

### Android CI
- `GOOGLE_SERVICES_JSON_BASE64`
- `DEBUG_KEYSTORE_BASE64`

### Signed release
- `RELEASE_KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

The CI workflow's debug artifact is not a production deliverable. The signed release workflow must pass before publishing a version tag.

## Release go/no-go

A release is **GO** only when every blocking gate above is complete, the signed release workflow succeeds using the existing upload key, Firebase production controls and deployed callable functions are verified, and the APK/AAB have passed device-level QA. Otherwise keep the version in internal testing.
