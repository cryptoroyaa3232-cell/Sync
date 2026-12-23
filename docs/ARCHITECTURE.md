# Sync architecture

This document describes the architecture visible in the current \`main\` branch. It is an implementation guide, not a claim that every optional backend or device-specific feature is deployed and verified.

## At a glance

Sync is a single-module native Android application. The Gradle module is \`:app\`; the Android package namespace is \`com.example\`, while the installable application ID is \`com.aistudio.focussync.kqxmpv\`.

The app follows a layered, feature-oriented structure:

\`\`\`mermaid
flowchart TD
    UI["Compose UI screens and components"] --> VM["ViewModels and coordinators"]
    VM --> DOMAIN["Domain engines and policy evaluators"]
    VM --> LOCAL["Local stores"]
    VM <--> FIREBASE["Firebase Authentication / Cloud Firestore"]
    VM <--> LAN["Local-network sync engine"]
    LOCAL --> ROOM["Room database"]
    LOCAL --> STORE["DataStore / local preferences"]
    DOMAIN --> ENFORCEMENT["Usage monitoring and enforcement services"]
    UI <--> GEMINI["Google Gemini API (optional, user-supplied key)"]
    UI --> BACKUP["Encrypted backup and restore"]
\`\`\`

The diagram is conceptual. Not every feature calls every layer, and optional integrations must be configured before they can work.

## Source layout

All primary application source is under \`app/src/main/java/com/example/\`.

| Package | Responsibility |
|---|---|
| \`MainActivity.kt\` | App entry point, Compose root, navigation shell, external file/share intents, and high-level observers |
| \`ai/\` | Gemini request planning, model discovery, response parsing, and structured action proposals |
| \`data/local/\` | Room database, local DataStore preferences, local LAN/AI state, limit timers, extension quota state, and widget snapshots |
| \`data/model/\` | Domain and transport data models for policies, devices, focus, governance, and shared quotas |
| \`data/remote/\` | Firebase-backed repositories and household synchronization |
| \`domain/\` | Platform-independent rules and calculations such as dashboard aggregation, focus score, performance modes, health evaluation, profiles, and time governance |
| \`enforcement/\` | Usage monitoring, app-blocking foreground service, Accessibility Service, overlay shield, schedules, boot recovery, notifications, and anti-tamper checks |
| \`externaltime/\` | Optional external policy sources, JSON/CSV parsing, source adapters, sync reconciliation, and encrypted HTTPS bearer-token handling |
| \`network/\` | LAN HTTP protocol, peer discovery, encryption, and local synchronization |
| \`security/\` | Encrypted backup/restore, biometric authentication helper, and parent PIN handling |
| \`ui/screens/\` | Dashboard, limits, focus, analytics, devices, household, authentication, settings, and AI assistant screens |
| \`ui/components/\` | Reusable cards, dialogs, charts, pairing UI, dashboard elements, widgets-related UI, and settings sections |
| \`ui/theme/\` | Colors, typography, theme, design-system tokens, and hardware-aware motion |
| \`ui/haptics/\` | Central haptic event model and Android feedback manager |
| \`ui/i18n/\` | Persian and English application strings |
| \`update/\` | GitHub Releases update checking |
| \`viewmodel/\` | UI state orchestration and family/AI/governance coordination |
| \`widget/\` | Android home-screen widget provider and Quick Settings tile |

Resources such as launcher icons, widget layouts, themes, accessibility-service metadata, network policy, and backup rules are under \`app/src/main/res/\`.

## Main application surfaces

The primary pager in \`MainActivity.kt\` contains four main destinations:

1. Dashboard
2. Limits
3. Focus
4. Analytics

Secondary routes include Devices, Settings, and the AI Assistant. Family and device-management flows are available from the connected-device and household areas.

## Local data and offline behavior

The app uses **Room database version 5** for local cached and pending data. Current Room entities include:

- \`cached_policies\`
- \`cached_quotas\`
- \`pending_usage_events\`
- \`local_tamper_events\`
- \`cached_focus_sessions\`
- \`pending_override_logs\`
- \`local_usage_snapshots\`
- \`sync_metadata\`
- \`cached_time_requests\`
- \`cached_time_ledger\`
- \`cached_rule_profiles\`
- \`health_alert_state\`

DataStore holds app preferences and device-local configuration. A separate local LAN/AI store holds pairing and assistant-related state. Do not assume all locally stored preferences are automatically synchronized to Firebase; some settings are intentionally device-local.

The enforcement path evaluates cached policies and quota state locally. Pending usage events and policy changes can be queued for later synchronization. The actual result while offline depends on the selected offline policy and the state already cached on the device.

## Domain and enforcement flow

The important separation is between calculation and Android-specific execution:

- Domain engines evaluate app policies, daily/weekly quotas, schedules, focus sessions, time requests, performance profiles, dashboard data, and device health.
- \`UsageMonitor\` reads Android usage information and checks special-permission availability.
- \`AppBlockingService\` runs the foreground monitoring loop.
- \`FocusAccessibilityService\` observes window-state changes and helps identify the foreground/visible app packages for enforcement.
- \`OfflineEnforcementEngine\` evaluates whether a given app should be blocked based on policy and cached state.
- \`OverlayShieldController\` and \`BlockShieldActivity\` show the blocking experience.
- Receivers and alarms help recover or schedule enforcement around reboot and time changes.

The exact timing and reliability of background behavior depend on Android version, OEM battery management, granted permissions, and the selected performance mode.

## Firebase data flow

Firebase Authentication identifies the signed-in user. Cloud Firestore stores account-scoped and household-scoped information through repositories in \`data/remote/\`.

The current rules reference collections including:

- User data: devices, device groups, policies, shared quotas, usage events, commands, focus sessions, goals, tamper events, override logs, and recommendations.
- Household data: devices and their app catalogs, policies, policy acknowledgements, quotas, commands, focus sessions, goals, tamper/override records, time requests, time ledger, rule profiles, device health, and extension state.
- Top-level pairing token documents.

The exact read/write constraints are defined by \`firestore.rules\`; review that file rather than inferring authorization from the UI. The test suite in \`firestore.test.js\` exercises selected security properties in the Firestore Emulator.

**Current-main limitation:** there is no checked-in \`functions/\` directory or Cloud Functions deployment configuration on \`main\`. Do not follow instructions written for another branch that assume server-side callable functions exist here. The current pairing implementation and Firestore rules must be reviewed together before production deployment.

## Local-network synchronization

\`LanSyncEngine\` uses Android Network Service Discovery (NSD/mDNS) to find peers and hosts a lightweight HTTP protocol on the local network. The default service port is \`47831\`.

The application protocol uses AES-256-GCM authenticated encryption and includes timestamp/nonce freshness checks. Pairing uses a short pairing code plus a separately generated shared secret. The QR payload does not embed the raw shared secret; the secret is exchanged through the pairing flow.

This is application-layer encryption over a local network, not a claim that the LAN transport itself is HTTPS. Use trusted private networks and review the protocol implementation before changing pairing or cryptographic behavior.

## External time sources

The optional external-time module is adapter-based:

- JSON/CSV file import using Android's Storage Access Framework.
- Shared/opened files through Android intents.
- An HTTPS JSON feed/API, with optional bearer authentication and ETag handling.
- An explicit unsupported adapter for Android Digital Wellbeing App Timers.

External rules are parsed, validated, reconciled, previewed, and then mapped into Sync policies. The integration does not silently assume missing source fields and protects manually managed policies from automatic replacement.

## Gemini assistant

The app can send a natural-language request and selected app/device context to the Google Gemini API using a key entered by the user. The assistant returns text, UI blocks, and structured action proposals. The controller's documented design requires explicit user confirmation before proposed changes are applied.

The request context can include policies, installed-app information, connected child-device details, aggregate usage, tamper count, and an optional image. See [Privacy and data flows](PRIVACY.md) before enabling the integration.

## Backup and restore

\`CryptoBackupEngine\` writes \`.syncbak\` backup envelopes using AES-256-GCM. It supports:

- Portable password mode using PBKDF2-HMAC-SHA256 and random salt/IV, intended for transfer between devices.
- Local Android Keystore mode, intended for a device-local encrypted snapshot and not portable to another device without the original key.

Sensitive fields such as authentication tokens, PINs, pairing secrets, and passwords are redacted; active sessions are not treated as ordinary portable backup data. Review the current backup implementation and test it before relying on backups as the only copy of important information.

## Security boundaries

- Client-side code runs on a device controlled by the user and can be inspected or modified.
- Firestore Rules are the cloud authorization boundary for client SDK access; the app UI is not an authorization boundary.
- The LAN protocol is a separate trust boundary from Firebase.
- A user-supplied Gemini API key is used to call Google's API directly from the app.
- A green build does not prove real-device enforcement, OEM compatibility, Firebase deployment, or store-policy compliance.

See [Security](../SECURITY.md), [Android permissions](ANDROID_PERMISSIONS.md), and [Privacy](PRIVACY.md) before changing any sensitive path.