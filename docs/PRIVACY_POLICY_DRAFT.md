# Sync Privacy Policy — Publication Draft

> **DRAFT — NOT READY TO PUBLISH.** This document describes the current code paths observed in the release-preparation branch. It contains placeholders and requires review by the product owner and qualified privacy counsel. Do not link it from Google Play or ship it as the final privacy policy until every placeholder, retention period, controller identity, legal basis, and vendor arrangement has been verified.

**Effective date:** [DATE]  
**App publisher / data controller:** [LEGAL ENTITY OR INDIVIDUAL NAME]  
**Contact:** [PRIVACY CONTACT EMAIL]  
**Postal address:** [BUSINESS / CONTROLLER ADDRESS]  
**Public policy URL:** [HTTPS URL]

## 1. Scope and choices

Sync is an Android digital-wellbeing and focus application. Some features work locally on the device. Account, household, cross-device, optional AI, and external time-source features transmit data to third parties only when the corresponding feature is configured and used.

You can use offline/local features without signing in. Google account sign-in and cloud synchronization are optional features, but are required for household and cross-account synchronization.

This policy must be updated before release to identify the actual publisher, supported regions, age limits, legal bases, vendor contracts, and final retention/deletion periods.

## 2. Information processed

Depending on which features you enable, Sync may process:

### Account and profile information
- Firebase Authentication user identifier and Google account information returned by the selected sign-in flow, such as display name and email address.
- App preferences such as language, theme, focus goals, notification preferences, and the active household identifier.

### Device and app-use information
- Device name, manufacturer/model, Android app version, device role, online/last-seen state, and optional battery percentage/charging status.
- App package identifiers, app labels/categories, usage duration, daily/hourly summaries, launch counts, and whether an app is blocked.
- App limits, schedules, focus-session settings, device groups, shared quotas, and synchronization acknowledgements.

Usage Access is used to calculate app-use information locally. When cloud sync or household sharing is enabled, selected summaries, policy state, and device inventory may be uploaded to the configured Firebase project and shared with authorized members of the household.

### Focus, household, and safety records
- Focus sessions, goals, household names and membership/manager roles.
- Household requests for extra time, decisions, shared-time ledger entries, device health, remote commands, policy acknowledgements, override records, and tamper/security events.
- Pairing invitation metadata. The current server-side invitation flow returns a one-time 256-bit secret to the inviter, stores only its SHA-256 hash in Firestore, and requires the secret for both QR and manual redemption. Do not include raw invitation secrets in support logs or analytics.

### Local-only information
- Some preferences, enforcement state, cached usage summaries, pairing material, parent PIN verifier/salt, and diagnostic state are kept in the app's local Room database or DataStore.
- Local secret values such as user-provided Gemini API keys and LAN pairing secrets are encrypted through Android Keystore before persistence. If Keystore encryption fails, the current release candidate now fails closed rather than writing a new plaintext value. Previously stored legacy plaintext values are migrated when the local configuration flow first loads; if migration fails, those values are not used and may need to be re-entered.
- The manifest currently disables Android backup. This does not replace a clear user-facing explanation of local storage and uninstall/data-loss consequences.

### Optional Gemini AI features
If you configure a Gemini API key and use AI features, Sync sends the prompt and the information included in that prompt to the Google Gemini API using your configured key. The current recommender flow can include usage summaries and app labels/package context to generate recommendations. Review the exact prompts and all AI screens before publishing this section. Google processes requests under its own applicable terms and privacy disclosures.

A Gemini API key is stored locally with Android Keystore-backed encryption. A key placed in build-time configuration may still be recoverable from a distributed APK; the publisher must not embed a private/server-side key in a client build. The app should use a user-provided key or a properly secured server-side proxy with appropriate controls.

### Optional external time-source integrations
If you configure an external HTTPS time-management source, Sync may send the policy/rule data needed to reconcile that source with local app policies. Access tokens configured for supported sources are encrypted locally with Android Keystore. The exact supported providers, endpoints, fields, and recipient organizations must be listed here before publication.

### Local-network synchronization
If you enable parent/child or personal LAN synchronization, paired devices exchange encrypted messages over the local network. Pairing metadata, device identifiers, command state, and the policy data selected for synchronization may be processed by the peer device. Confirm the LAN protocol, network metadata, and whether any diagnostics leave the device before finalizing this section.

## 3. Permissions and why they are used

The app may request Android special permissions or capabilities for features you choose to use:

- **Usage Access:** calculate app usage, limits, and focus enforcement.
- **Accessibility Service:** detect foreground/app transitions and enforce user-configured focus policies.
- **Display over other apps:** display the app-blocking shield where supported.
- **Notifications:** deliver focus, quota, security, and protection notices.
- **Do Not Disturb access:** synchronize optional bedtime/focus DND behavior.
- **Exact alarms / foreground service:** schedule time-sensitive enforcement and maintain the active protection service where supported by Android.
- **Camera:** optional QR invitation scanning. The camera feature is not required for basic app use.

Users grant special permissions through Android system settings. The app should explain the purpose before opening each system permission screen and should degrade gracefully if a permission is denied.

## 4. Purposes

The app processes information to:
- Provide local app-use summaries, focus sessions, schedules, and app limits.
- Synchronize selected policies, usage summaries, device presence, and household state across devices.
- Authenticate users and protect household invitations and remote device actions.
- Provide notifications and local security/anti-tamper diagnostics.
- Generate optional AI recommendations and connect optional external time sources when expressly configured.
- Diagnose errors, maintain service reliability, prevent invitation abuse, and support user-requested troubleshooting.

The publisher must confirm the lawful basis for each purpose in each region and remove any purpose that is not actually used.

## 5. Recipients and service providers

Current code integrates with or may communicate with:
- **Google Firebase Authentication and Cloud Firestore** for sign-in and optional cloud synchronization.
- **Firebase Cloud Functions** for household invitation creation, revocation, and redemption, protected by App Check.
- **Google Play Integrity / Firebase App Check** for app attestation on supported calls.
- **Google Gemini API** only when a user configures and invokes Gemini features.
- **User-configured external HTTPS time sources** when that optional integration is enabled.

Before publication, list the specific Firebase project/data region, service-provider legal names, data-processing agreements, and any additional analytics/crash-reporting SDKs after scanning the final release artifact and build dependencies.

Sync does not need to upload local-only usage information when cloud synchronization is disabled. Verify this claim against the final code paths and network traffic before publication.

## 6. Retention and deletion

**Do not publish this section until the publisher sets actual retention periods.** The current repository does not establish a complete, user-facing retention schedule for all cloud collections.

The publisher must specify:
- Account/profile deletion process and completion time.
- Retention periods for usage events, shared quotas, device inventory, focus sessions, logs, requests, and recommendations.
- Household member removal and orphaned device/document cleanup behavior.
- Retention and expiry of one-time invitation records and hashed rate-limit counters. The backend sets an `expireAt` field, but Firestore TTL policies must be configured in the Firebase project for automatic cleanup.
- How users can export, correct, or request deletion of data and what backup/legal exceptions apply.

Uninstalling the app removes local app data according to Android behavior, but does not automatically delete cloud records associated with an account or household.

## 7. Security

The app uses local-first storage, Android Keystore-backed encryption for supported local secrets, HTTPS for remote API traffic, Firestore Security Rules, Firebase Authentication, callable-function App Check enforcement, one-time pairing invitations, secret hashing, and rate limiting.

Security is not absolute. A rooted or compromised device, a user sharing their account or invitation secret, exposed API keys, or misconfigured Firebase project may create risks. The publisher must deploy the reviewed Firestore rules and Cloud Functions, configure App Check/Play Integrity, protect the production signing key, monitor abuse, and maintain an incident response process before public launch.

## 8. Children and family features

Sync includes family and parent/child features but this draft does not establish the publisher's minimum age or legal basis for processing children's data. Before publication, decide whether children may create accounts or only use managed devices, obtain any legally required parental consent, and implement jurisdiction-specific protections. Do not claim compliance with child privacy laws until reviewed and verified.

## 9. International transfers

Firebase, Google Gemini, and any external provider may process information in locations outside the user's country. The publisher must identify the actual service regions, transfer mechanisms, and any required notices/agreements before publication.

## 10. Your rights and contact

Depending on your location, you may have rights to access, correct, delete, restrict, object to, or export personal information. The publisher must provide a working process and response deadline.

Contact: [PRIVACY CONTACT EMAIL]  
Controller: [LEGAL ENTITY OR INDIVIDUAL NAME]  
Address: [POSTAL ADDRESS]

## 11. Changes to this policy

The publisher will update this policy when data flows, providers, features, or legal requirements change. The final policy must include a version/effective date and a way to review prior versions where legally required.

---

## Publisher completion checklist

- [ ] Replace all placeholders with verified legal/contact information.
- [ ] Confirm the publisher/controller and regions where the app is offered.
- [ ] Audit the final APK/AAB and network behavior for every data field and SDK.
- [ ] Confirm exact Gemini prompt data and external time-source data recipients.
- [ ] Set actual retention/deletion schedules and implement user-facing cloud account/household deletion.
- [ ] Configure Firestore TTL policies and test expiry.
- [ ] Document minors/parental consent handling for family features.
- [ ] Verify service-provider agreements, Firebase/Gemini terms, and international transfer mechanisms.
- [ ] Obtain qualified legal/privacy review.
- [ ] Publish at a stable HTTPS URL and use the same URL in Google Play Console and in-app disclosures.
- [ ] Complete the Google Play Data safety form from the production build and actual SDK/network flows.
