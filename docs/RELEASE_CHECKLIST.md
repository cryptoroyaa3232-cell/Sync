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

- [ ] **Android Lint:** the first PR run reported 19 errors and 112 warnings. Several targeted fixes are now committed on the release branch; confirm the latest CI Lint report shows zero errors and triage security/privacy-related warnings. Do not suppress checks just to turn CI green.
- [ ] **Production signing:** create and securely back up a dedicated production upload key. Add `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` as GitHub Actions secrets. Validate alias `upload`. Never use the debug key.
- [ ] **Firebase App Check:** integrate and initialize App Check, configure Play Integrity, and enforce it for production Firebase services after staging validation.
- [ ] **Pairing abuse protection (security blocker):** the current household invite uses a 6-digit document ID; Firestore permits any signed-in user to `get` any matching code, and the manual-code flow supplies no `tokenSecret` while client validation accepts a blank secret. Move redemption behind a server-side rate-limited endpoint or redesign the manual code to carry high entropy and require the secret; add negative/rate-limit tests before enabling cross-account household pairing in production.
- [ ] **Google sign-in:** confirm Google provider is enabled, Web OAuth client is correct, OAuth consent is ready, and SHA-1/SHA-256 fingerprints for the actual release signer are registered. Test fresh sign-in and account chooser on physical Google Play Services devices.
- [ ] **Firestore rules:** run `firestore.test.js` against the Firestore Emulator, review every collection and role transition, deploy the reviewed rules to the production project, and verify deployed rules/version.
- [ ] **CI coverage:** add the Firestore rules emulator test suite to a reproducible CI job with locked Node dependencies. It is not currently part of Android CI.
- [ ] **Privacy policy:** publish a reachable privacy policy describing usage data, app/package inventory, account identifiers, device/household data, telemetry/tamper logs, retention, deletion, sharing, and Gemini processing as applicable.
- [ ] **Google Play Data safety:** complete declarations from production data flows; accurately disclose Usage Access, Accessibility, overlay, notifications, camera (if used), and cloud sync.
- [ ] **Permission review:** verify each special permission is requested only when the related feature is enabled, has an in-app explanation, and degrades safely when denied.
- [ ] **Release QA:** test install, upgrade from previous builds, uninstall/data deletion, offline operation, LAN pairing, account sign-in/out, household roles, backup/restore, battery use, Android 7 through current Android, and major OEM background restrictions.
- [ ] **Release artifact:** inspect signed APK/AAB, verify signer fingerprints, run a malware scan, retain SHA-256 checksums, and test installation/update on a clean device.
- [ ] **Store readiness:** finalize app name, icon, screenshots, feature graphic, content rating, support contact, changelog, and staged rollout/rollback plan.

## Required GitHub Actions secrets

### Android CI
- `GOOGLE_SERVICES_JSON_BASE64`
- `DEBUG_KEYSTORE_BASE64`

### Signed release
- `RELEASE_KEYSTORE_BASE64`
- `STORE_PASSWORD`
- `KEY_PASSWORD`

The CI workflow's debug artifact is not a production deliverable. The signed release workflow must pass before publishing a version tag.

## Release go/no-go

A release is **GO** only when every blocking gate above is complete, the signed release workflow succeeds, Firebase production controls are verified, and the APK/AAB have passed device-level QA. Otherwise keep the version in internal testing.
