# Privacy and data flows

This document is a technical map of data categories and destinations visible in the current \`main\` source tree. It is **not a legal privacy policy** and does not replace the disclosures required for an app-store release.

## Privacy summary

Sync can operate with local data and can also use network-connected services. What leaves the device depends on the features the user enables and the Firebase/Gemini/external-feed configuration supplied by the operator.

The app handles potentially sensitive information, including app-usage activity, installed-app identifiers/labels, focus sessions, device relationships, enforcement events, and user-supplied AI requests. Do not describe the app as collecting no personal data or as processing all information only on-device.

## Data categories and where they are used

| Data category | Examples visible in source | Processing / destination |
|---|---|---|
| App and device metadata | Device ID, device name/model, app version, platform, connectivity, battery/charging state | Local storage; may be shared with connected devices through LAN or Firestore |
| Installed-app catalog | Package IDs, app labels, app categories | Used locally for selection/policy enforcement; household/device sync can share app catalog entries |
| Usage and quota data | Per-app minutes, daily/weekly quotas, launches, dates, usage snapshots/events | Queried locally via Android Usage Stats; some usage/quota events can be synchronized to Firestore or LAN peers |
| Policies and focus | App rules, schedules, focus-session title/duration/status, blocked/allowed package lists | Local Room/cache; optional Firestore and LAN synchronization |
| Household/device relationships | User UID, household membership, device roles, pairing metadata, groups | Firebase Authentication/Cloud Firestore and/or local pairing state |
| Governance records | Additional-time requests, manager decisions, time ledger, rule profiles | Local cache and household Firestore data |
| Security/diagnostic events | Tamper events, clock drift, override logs, command acknowledgements, device health state | Local cache and, where connected, Firestore/LAN |
| Preferences | Language, theme, goals, performance mode, haptics, motion, notification and bedtime choices | Primarily device-local DataStore; not every preference is a cloud-synchronized setting |
| AI requests | Prompt text, selected policies, installed-app information, connected child-device details, aggregate usage, tamper count, optional image | Sent to Google Gemini API when the user invokes the AI assistant |
| External-source credentials/data | Optional HTTPS feed URL, bearer token, imported JSON/CSV policy data | HTTPS feed provider; bearer token is encrypted with Android Keystore by the external-time module |
| Backups | User-selected backup sections, policy/preferences/selected data | Exported as a \`.syncbak\` file using encrypted backup modes |

This is a source-based inventory, not an exhaustive audit of every third-party SDK, OS event, or future change. Re-audit when new data fields, SDKs, endpoints, or services are added.

## Android usage and Accessibility data

The app uses \`UsageStatsManager\` to read usage statistics after the user grants Usage Access.

The Accessibility Service listens for window-state changes and identifies foreground/visible app packages for enforcement. The service is configured to retrieve window content. In the strict-protection/Tamper Guard path for Android Settings or installer screens, it can read text and content descriptions from up to 40 visible accessibility nodes to detect relevant settings or uninstall actions.

This is sensitive access. The product explanation and store declarations must say what the service is used for. Do not make a blanket statement that the Accessibility Service cannot access visible text.

## Firebase and cloud data

When connected features are used, Firebase Authentication and Cloud Firestore can process account identity and device/household data. The Firestore schema includes profiles, devices, groups, app policies, quotas, usage events, commands, focus sessions, goals, tamper/override records, recommendations, time requests, time ledger, rule profiles, device health, and extension state.

The app source and Firestore rules do not define a complete service-provider contract, retention schedule, deletion SLA, or region-transfer statement. These must be established by the Firebase project operator and disclosed before public distribution.

The current \`main\` branch has Firestore client/rules code but no checked-in Cloud Functions source and no App Check provider initialization. Do not imply those backend protections are active on \`main\` unless they are added, deployed, and verified separately.

## Gemini AI data

The AI assistant calls Google's Gemini API directly from the Android app using an API key the user supplies. A planning request can include:

- The user's message.
- Current app policies and selected installed-app information.
- Device/household mode and preferences.
- Connected child-device details.
- Aggregate usage minutes and tamper-event count.
- An optional image and MIME type.

This information leaves the device and is processed by Google under the applicable Google API terms and the user's account/configuration. Users should not include passwords, PINs, authentication tokens, private messages, or unrelated personal information in AI prompts or images. AI results may be inaccurate and must be reviewed before applying any proposed action.

The user-provided API key is stored in the app's local LAN/AI store through the app's secret-handling helper. Keep API keys out of source control and never publish them in screenshots, logs, backups, or issue reports.

## LAN synchronization

Local-network pairing and sync can transmit device IDs/names, pairing material, app policies, quotas, usage information, commands, acknowledgements, and relevant device state between paired peers.

The application protocol uses AES-256-GCM and freshness/nonce checks. This is application-layer encryption over a local network, not an end-to-end privacy guarantee against a compromised device or a guarantee about the surrounding Wi-Fi infrastructure.

Only pair devices you trust and revoke devices that should no longer have access.

## External time sources

The optional external-time module can read user-selected JSON/CSV files, receive shared/opened files, or fetch a configured HTTPS JSON feed. If the feed uses a bearer token, the token is encrypted using Android Keystore. Imported policy data is parsed and previewed before reconciliation with Sync policies.

The external provider may receive network requests and associated metadata such as IP address and request headers. Review the provider's privacy terms before connecting it.

## Backups and Android system backup

The app's encrypted backup engine supports a portable password mode and a local Android Keystore mode. It redacts selected sensitive field names and limits backup payload size. A local Keystore backup is device-bound; a portable backup is intended for transfer but relies on the password chosen by the user.

The current manifest sets \`allowBackup=false\`, and the Android backup/data-extraction rules exclude shared preferences, database, DataStore, and root files. This is separate from the app's explicit \`.syncbak\` export/import feature.

Keep backup passwords safe. Losing the password for a portable backup can make it unrecoverable.

## Retention, deletion, and user rights

The repository does not currently define a complete retention/deletion schedule for Firestore records, Gemini request data, or connected external providers. Cloud retention and deletion depend partly on the Firebase project and service configuration.

Before release, the operator must define:
- Which data is retained, and for how long.
- How users can delete accounts, household data, devices, and cloud records.
- What happens to records after a device is revoked or a household is deleted.
- How Gemini/API provider processing and external feed services are disclosed.
- Contact details for privacy requests and applicable user-rights requests.

## Before publishing

- Publish a complete privacy policy at a stable HTTPS URL.
- Complete Google Play Data safety and app-content declarations from actual production data flows.
- Disclose Usage Access, Accessibility, overlay, Device Admin, camera, notifications, exact alarms, DND, and battery-optimization behavior.
- Confirm data collection and processing with the production Firebase project and any external AI/provider accounts.
- Test account deletion, data export, backup/restore, and device removal.
- Remove credentials and personal data from logs, screenshots, issue reports, sample fixtures, and public repository history.