# Feature catalog

This catalog describes what is represented in the current \`main\` source tree. It groups capabilities by user workflow and links to the deeper engineering reports where available.

**Important:** source implementation, automated unit-test coverage, physical-device verification, and production deployment are four different statuses. Check the linked implementation report for the exact state of newer or device-dependent capabilities.

## 1. Dashboard and daily overview

- Usage and focus summaries.
- Dashboard cards, status information, goals, progress, and insights.
- Adaptive dashboard layouts and chart/data aggregation.
- Daily tips and goal-related celebration UI.
- Performance-mode state and connected-device indicators.

Relevant code: \`ui/screens/DashboardScreen.kt\`, \`ui/components/DynamicDashboardSection.kt\`, \`domain/DynamicDashboardEngine.kt\`, \`domain/CalendarAggregator.kt\`, \`domain/FocusScoreCalculator.kt\`.

## 2. Usage monitoring and app limits

- Android app-usage monitoring through \`UsageStatsManager\`.
- Daily and weekly minute quotas.
- Launch-count caps and cooldown rules.
- Break interval/duration policies.
- Day-of-week and time-of-day schedules.
- Always-allowed, always-blocked, and limited app policy types.
- Per-device targeting and optional shared quotas.
- Local policy caching and offline enforcement.
- Bedtime-window controls.

Relevant code: \`enforcement/UsageMonitor.kt\`, \`enforcement/OfflineEnforcementEngine.kt\`, \`enforcement/AppBlockingService.kt\`, \`ui/screens/limits/\`, \`data/model/LimitsModels.kt\`.

## 3. Focus sessions

- Timed focus sessions.
- Selected blocked and allowed apps.
- Optional strict mode.
- Optional cross-device focus sessions.
- Session lifecycle and usage-goal accounting.
- Local and connected focus-session state.

Relevant code: \`ui/screens/FocusScreen.kt\`, \`data/model/Models.kt\`, \`data/remote/FocusSyncRepository.kt\`, \`data/remote/HouseholdSyncService.kt\`.

## 4. Household and connected devices

- Personal, parent, and child device modes.
- Device pairing over local network and cloud-backed household flows.
- Device groups and per-device metadata.
- Installed-app catalog synchronization.
- Remote commands and command acknowledgements.
- Device lock state and device revocation/removal.
- Heartbeats, device health, and connectivity state.
- Shared policies and quota accounting.

Relevant code: \`ui/screens/DevicesScreen.kt\`, \`ui/screens/DevicesHubScreen.kt\`, \`ui/screens/FamilySpaceScreen.kt\`, \`data/remote/HouseholdSyncService.kt\`, \`network/LanSyncEngine.kt\`.

## 5. Time governance

- Requests for additional time.
- Manager decisions and recorded decision notes.
- Request expiration and validation rules.
- Shared time ledger.
- Append-only ledger event design with compensating correction events.
- Filtering, search, and pagination helpers.

Relevant code: \`domain/TimeGovernanceEngine.kt\`, \`ui/components/TimeGovernanceSheet.kt\`, \`viewmodel/GovernanceCoordinator.kt\`, Firestore rules for \`timeRequests\` and \`timeLedger\`.

## 6. Rule profiles

- Reusable policy profiles.
- Presets and profile editing.
- Merge and replace workflows.
- Rename, clone, and delete confirmation.
- Profile diff calculations.

Relevant code: \`domain/ProfileDiffEngine.kt\`, \`ui/components/RuleProfilesSheet.kt\`, local cached rule-profile entities.

## 7. Analytics and usage calendar

- Usage summary and KPI cards.
- Usage calendar heatmap.
- 7-day, 30-day, and 90-day range handling where supported.
- Trend/delta calculations and usage aggregation.

Relevant code: \`ui/screens/AnalyticsScreen.kt\`, \`ui/components/UsageCalendarHeatmapCard.kt\`, \`domain/CalendarAggregator.kt\`.

## 8. Performance and battery modes

The source defines four device-local modes:

- \`MAXIMUM_ENFORCEMENT\`
- \`BALANCED\`
- \`OPTIMIZED\`
- \`ULTRA_BATTERY_SAVER\`

The resolver can consider manual override, user consent, schedules, battery thresholds, charging state, and Android Power Saver state. The mode changes polling/refresh cadence and motion intensity; it is not intended to silently change household-wide policy.

No battery-savings percentage is guaranteed. Real drain, wakeups, CPU use, and enforcement latency require measurements on physical devices.

Detailed report: [Performance modes implementation status](PERFORMANCE_MODES_IMPLEMENTATION_STATUS.md).

## 9. Security, locking, and tamper controls

- App PIN and optional biometric authentication helper.
- Parent PIN flows.
- Strict focus/lock states and blocking shield.
- Anti-tamper checks for selected settings and installer flows.
- Clock-drift detection and local/cloud/LAN event logging.
- Device administrator receiver with the \`force-lock\` policy.
- Encrypted backup and restore.

These are layered deterrents and controls, not a guarantee that a determined device owner cannot bypass or uninstall the app. See [Android permissions](ANDROID_PERMISSIONS.md) and [Security](../SECURITY.md).

## 10. Encrypted backup

- Portable password-protected backup mode.
- Local Android Keystore backup mode.
- AES-256-GCM authenticated encryption.
- PBKDF2-HMAC-SHA256 key derivation in portable mode.
- Sensitive-field redaction and backup payload size limits.
- Section selection and restore-diff support.

A Keystore-encrypted local backup is tied to the device's Keystore key; it is not a substitute for a portable password-protected backup when moving to another phone.

## 11. Optional Gemini assistant

- User-configured Google Gemini API key.
- Multiple-key management and failover/cooldown handling.
- Model discovery and selection.
- Persian/English natural-language planning.
- Structured UI blocks and proposed app actions.
- Optional image input.
- Proposed app changes require an explicit confirmation step in the controller.

AI output can be wrong. Review every proposed action before applying it. Requests may include app policies, installed-app information, connected-device details, usage totals, tamper counts, and optionally an image. Refer to [Privacy](PRIVACY.md).

## 12. External time management

- JSON and CSV import.
- Android share/open intent ingestion.
- HTTPS JSON feed/API with optional bearer token.
- ETag-aware fetching.
- Reconciliation, conflict detection, stale-version protection, and user preview.
- Bearer token encryption using Android Keystore.

**Not supported:** reading the Android Digital Wellbeing App Timer database. Android does not expose a public API for that data, and this project intentionally reports the source as unsupported instead of pretending to integrate with it.

Detailed report: [External time management integration](../app/docs/EXTERNAL_TIME_MANAGEMENT.md).

## 13. Widgets, Quick Settings, updates, and interaction

- Native small and medium home-screen widgets.
- Shared-time Quick Settings tile.
- GitHub Releases update checking.
- Centralized haptic feedback categories and intensity.
- Reduce-motion preferences and motion tiers.
- Light/dark theme and Persian/English localization.

Visual layout, frame timing, tactile feel, TalkBack, launcher behavior, and OEM-specific behavior need physical-device verification. See the [haptic](HAPTIC_IMPLEMENTATION_STATUS.md), [visual motion](VISUAL_MOTION_IMPLEMENTATION_STATUS.md), and [UI refactor](UI_ALIGNMENT_SETTINGS_REFACTOR_STATUS.md) reports.