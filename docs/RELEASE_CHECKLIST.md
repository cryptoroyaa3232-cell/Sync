# Public release checklist

This is a go/no-go checklist for distributing Sync beyond source-code review. It reflects the current \`main\` branch and should be updated whenever the implementation or backend changes.

A source repository can be public while the Android application is still a development build. Do not describe the app as production-ready until the required gates below are complete.

## 1. Product identity and repository

- [ ] Confirm the canonical product name. The repository/README use **Sync**, while the current Android resource \`app_name\` and \`metadata.json\` still use **Focus**.
- [ ] Confirm final application ID: \`com.aistudio.focussync.kqxmpv\`.
- [ ] Confirm version name/code and release notes.
- [ ] Decide and add an explicit repository license if open-source reuse is intended. A public GitHub repository without a LICENSE file does not grant an open-source license.
- [ ] Add a final screenshot set and store graphics that correspond to the actual release build.
- [ ] Remove development-only assets or sample data that should not ship, and review the large media files in \`public/assets/aistudio/\`.

## 2. Build and CI

- [ ] Confirm a clean Debug build.
- [ ] Run JVM/Robolectric tests and resolve relevant failures.
- [ ] Run Android Lint and review all warnings; do not hide policy/security warnings without justification.
- [ ] Run connected instrumentation tests on at least one supported emulator/device.
- [ ] Confirm CI succeeds on the exact commit intended for release.
- [ ] Verify signed APK and AAB certificates against the existing production upload key.
- [ ] Verify install, upgrade, and rollback behavior using production-like builds.
- [ ] Keep the existing signing key and passwords securely backed up; do not replace the upload key casually.
- [ ] Commit a package manifest and lockfile for the Firestore Rules Emulator test dependencies before relying on them as a reproducible test workflow.

## 3. Firebase production configuration

- [ ] Create/register the production Firebase Android app with the exact application ID.
- [ ] Enable and test Google Authentication and required OAuth settings.
- [ ] Register correct SHA-1/SHA-256 fingerprints for debug and production certificates.
- [ ] Create the named Firestore database whose ID matches \`firebase_applet_config.xml\`.
- [ ] Review and deploy the checked-in Firestore Rules to the correct Firebase project/database.
- [ ] Run Firestore Rules Emulator tests and verify actual production access paths.
- [ ] Configure budgets, quotas, monitoring, backups, retention, and deletion procedures.
- [ ] Confirm that only intended user/household members can access each document class.
- [ ] Test signup, pairing, revocation, offline recovery, device removal, and deletion with real accounts.
- [ ] Decide whether App Check is required; the current main branch does not initialize an App Check provider.
- [ ] Do not assume Cloud Functions exist on main; the current branch has no \`functions/\` source directory.

## 4. Android permission and policy review

- [ ] Review Usage Access and Accessibility disclosures and ensure user-facing text matches actual behavior.
- [ ] Specifically disclose that the Accessibility Service can inspect visible text/content descriptions in a limited Settings/installer Tamper Guard path.
- [ ] Confirm Google Play eligibility and justification for \`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS\` and the direct exemption request flow; remove or redesign it if it does not qualify.
- [ ] Review overlay, Device Admin, exact alarm, Do Not Disturb, foreground-service, notification, and camera use against current platform/store policy.
- [ ] Ensure each special permission is requested in context and can be revoked safely.
- [ ] Test restricted-permission states and OEM background restrictions.

## 5. Privacy and data protection

- [ ] Publish a complete privacy policy with publisher identity and contact details.
- [ ] Define retention and deletion periods for all local/cloud data and third-party integrations.
- [ ] Complete Google Play Data safety, app access, and app-content declarations.
- [ ] Disclose usage data, installed-app identifiers, device/household metadata, commands, tamper/override logs, and focus/governance data.
- [ ] Disclose that Gemini requests can include prompts, app policies, installed-app information, device details, usage totals, tamper counts, and optional images.
- [ ] Disclose connected Firebase and external HTTPS provider processing.
- [ ] Verify backup/export/import behavior and explain the difference between portable password backups and device-local Keystore backups.
- [ ] Test account/data deletion and household/device removal paths.

## 6. Physical-device QA

- [ ] Test on multiple Android versions and OEM skins.
- [ ] Test all permission flows, denial/revocation, reboot, Doze, Power Saver, and screen-off operation.
- [ ] Test app blocking and shield fallbacks on real devices.
- [ ] Test LAN pairing, sync, device revocation, and replay/freshness protections with two physical phones.
- [ ] Test Firebase multi-device sync against the deployed production rules.
- [ ] Test quotas, time requests, manager decisions, ledger, profiles, and focus-session transitions.
- [ ] Test camera/QR scanning, widgets, Quick Settings, backup restore, biometric flows, and external-time imports.
- [ ] Test Persian RTL, English LTR, TalkBack, large text, narrow phones, and tablets.
- [ ] Measure battery usage, CPU, wakeups, and frame timing instead of publishing unmeasured savings claims.

## 7. Store and distribution

- [ ] Prepare store listing, screenshots, icon, feature graphic, app access instructions, and support contact.
- [ ] Complete content rating and target-audience disclosures.
- [ ] Confirm target SDK and all policy requirements for the submission date.
- [ ] Scan final APK/AAB and review dependency/security advisories.
- [ ] Publish a versioned release with source commit, changelog, and checksums.
- [ ] Start with a staged rollout and document monitoring and rollback steps.

## Current known blockers on main

- App branding is inconsistent: repository name is Sync, while app label and metadata still say Focus.
- There is no LICENSE file.
- There is no complete published privacy policy.
- There is no \`package.json\` or lockfile for the Firestore Rules Emulator tests.
- The main branch has no Firebase Cloud Functions source and no App Check initialization.
- Accessibility and direct battery-optimization exemption permissions require explicit platform/store-policy review.
- Several advanced features are marked implemented but not fully verified on physical devices in the implementation reports.
- The repository contains large development/AI Studio media assets that should be reviewed before shipping or cloning into a public release package.

Do not mark this checklist complete based solely on a successful Gradle build or a green CI run.