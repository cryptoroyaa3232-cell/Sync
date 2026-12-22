# Performance & Battery Modes Implementation Status

Last Updated: 2026-12-22  
Project: `Focus` (`com.aistudio.focussync.kqxmpv` / `cryptoroyaa3232-cell/Sync`)

> **Verification Honesty Note:** This cloud build environment has no physical Android device, ADB, or emulator attached. All code compilation and JVM/Robolectric unit tests are executed directly; real hardware metrics (actual battery drain %, CPU %, RAM, wakeups, frame times, Doze behavior, and live 2-phone sync) are explicitly marked `IMPLEMENTED_NOT_VERIFIED`.

---

## 1. The 4 Independent Performance Modes (Per-Device)

| Mode | Battery Cost (Qualitative) | Expected Response | Poll (No A11y / A11y) | Screen-Off Idle | Usage / Weekly Scan | Heartbeat (Active / Idle) | Prev-Week Scan | Motion Policy |
|---|---|---|---|---|---|---|---|---|
| **Maximum Enforcement** (`MAXIMUM_ENFORCEMENT`) | High | Fastest (~1–3s) | 1.0s / 3.0s | 20s | 15s / 5m | 30s / 90s | Enabled | `FULL` |
| **Balanced** (`BALANCED`, default) | Medium | Fast (~1.5–6s) | 1.5s / 6.0s | 30s | 30s / 10m | 60s / 180s | Enabled | `BALANCED` |
| **Optimized** (`OPTIMIZED`) | Low | Moderate (~3–12s) | 3.0s / 12.0s | 60s | 60s / 20m | 120s / 300s | Enabled | `BALANCED_LITE` |
| **Ultra Battery Saver** (`ULTRA_BATTERY_SAVER`) | Very Low | Delayed (~5–20s) | 5.0s / 20.0s | 120s | 120s / 60m | 240s / 600s | Deferred | `LITE` |

Backward compatibility with legacy 3-tier `BatteryProfile`:
- `ECO` → `OPTIMIZED`
- `BALANCED` → `BALANCED`
- `ULTRA` → `ULTRA_BATTERY_SAVER`
- Unknown / null → `BALANCED`

Priority resolution order (enforced strictly by `PerformanceModeResolver`):
1. **Manual Override** (highest — never overwritten automatically)
2. **Active Time Schedule** (default template `07:00–23:00` Balanced / `23:00–07:00` Optimized, **disabled by default**)
3. **Battery / Charging Rule** (thresholds default `≤30%` Optimized, `≤15%` Ultra Saver, OS Power Saver while discharging → Ultra Saver; charging rule optional)
4. **Default (`BALANCED`)**

Automation consent gate:
- Auto-switching never happens silently. When a rule qualifies while `perfAutoConsent == false`, the app preserves the current mode and surfaces a transparent suggestion banner with **Allow auto-switch** / **Apply once** actions.

---

## 2. 15 Audited Subsystems

| # | Subsystem | Finding / Change | Status |
|---|---|---|---|
| 1 | `AppBlockingService` polling loop | Replaced hardcoded constants (`POLL_INTERVAL_MS`, `SCREEN_OFF_IDLE_MS`, `USAGE_SCAN_INTERVAL_MS`, `WEEKLY_SCAN_INTERVAL_MS`) with dynamic `activePerfConfig` refreshed on every tick. | `IMPLEMENTED_VERIFIED_UNIT` |
| 2 | `BackgroundCrossDeviceAgent` DataStore subscription | **Fixed real bug:** `preferencesFlow.combine(prefsStore.preferencesFlow)` subscribed to DataStore twice. Replaced with `.map { it.activeHouseholdId to it.deviceId }.distinctUntilChanged()`. | `IMPLEMENTED_VERIFIED_UNIT` |
| 3 | `BackgroundCrossDeviceAgent` heartbeat cadence | Scaled heartbeat interval dynamically using resolved `PerformanceModeConfig.heartbeatIntervalMs` / `heartbeatIdleMs`. | `IMPLEMENTED_NOT_VERIFIED` (live 2-phone) |
| 4 | `DeviceTelemetryHelper` | Added centralized `isSystemPowerSaveMode()` and `resolvePerformanceState()` so services and UI share one resolver path. | `IMPLEMENTED_VERIFIED_UNIT` |
| 5 | `LocalPreferencesStore` | Upgraded legacy `BatteryProfile` while keeping backward compatibility; added device-local keys, setters, and `resetPerformanceSettingsToDefaults()`. | `IMPLEMENTED_VERIFIED_UNIT` |
| 6 | `FocusSyncViewModel` usage refresh | Replaced legacy `batteryProfile` check with `resolvedPerformanceState.value.config` (`uiRefreshIntervalMs`, `includePreviousWeek`); added setters + immediate `AppBlockingService.refreshIfRunning()` trigger. | `IMPLEMENTED_VERIFIED_UNIT` |
| 7 | `SettingsScreen` (`BATTERY_SYNC`) | Replaced 3-pill selector with dedicated 4-card `PerformanceModesSection`, consent dialog, threshold sliders, charging selector, day/night schedule editor, OS limitations note, and Reset button. | `IMPLEMENTED_NOT_VERIFIED` (visual emulator) |
| 8 | `DashboardScreen` status row | Added clickable `ActivePerformanceModePill` showing active mode, auto/suggestion/OS-limit status, deep-linking to Performance & Battery Modes. | `IMPLEMENTED_NOT_VERIFIED` (visual emulator) |
| 9 | `DevicesHubScreen` banner | Added `DeviceLocalPerformanceBanner` explicitly clarifying mode is device-local and never overrides linked phones or splits shared time balance. | `IMPLEMENTED_NOT_VERIFIED` (visual emulator) |
| 10 | Motion / Glass rendering tier | Wired `resolvedPerfState.config.motionPolicy.forcesReducedMotion` into `MainActivity`'s `effectiveReduceMotion` so `OPTIMIZED` / `ULTRA_BATTERY_SAVER` cut decorative GPU work. | `IMPLEMENTED_NOT_VERIFIED` (frame timing) |
| 11 | Focus / Shield / Rules / Tamper Guard | Preserved 100%; no rules are weakened or disabled in any mode, including `ULTRA_BATTERY_SAVER`. | `IMPLEMENTED_VERIFIED_UNIT` |
| 12 | Shared time balance & Ledger | Strictly untouched by per-device performance modes; mode preferences are never synced across household devices. | `IMPLEMENTED_VERIFIED_UNIT` |
| 13 | Haptics & Audio feedback | Existing centralized `HapticFeedbackManager` wired into all new mode controls (`SELECTION`, `LIGHT_TAP`, `WARNING`, `SUCCESS`, `MEDIUM_IMPACT`). | `IMPLEMENTED_VERIFIED_UNIT` |
| 14 | Release shrinking / ProGuard | Existing `isMinifyEnabled = true` and `isShrinkResources = true` preserved intact. | `VERIFIED_BUILD_CONFIG` |
| 15 | Display refresh rate / fake battery claims | Zero forced refresh-rate calls, zero infinite loops, zero unverified battery-savings percentage claims. | `VERIFIED_STATIC` |

---

## 3. 20 Test Scenarios Matrix

| # | Scenario | Result |
|---|---|---|
| 1 | 4 modes have strictly monotonic safe bounded intervals (`MAX < BAL < OPT < ULTRA`) | `PASS` (unit test) |
| 2 | Zero / unbounded interval configuration rejected | `PASS` (unit test) |
| 3 | Legacy `BatteryProfile.ECO` migrates to `OPTIMIZED` | `PASS` (unit test) |
| 4 | Legacy `BatteryProfile.BALANCED` migrates to `BALANCED` | `PASS` (unit test) |
| 5 | Legacy `BatteryProfile.ULTRA` migrates to `ULTRA_BATTERY_SAVER` | `PASS` (unit test) |
| 6 | Unknown/null raw mode falls back safely to `BALANCED` | `PASS` (unit test) |
| 7 | Manual override beats active schedule, battery threshold, charging, and OS Power Saver | `PASS` (unit test) |
| 8 | Consent gate blocks silent auto-switch and exposes `suggestedMode` | `PASS` (unit test) |
| 9 | Schedule beats battery threshold when both active and consent granted | `PASS` (unit test) |
| 10 | Overnight schedule wrap-around (`23:00–07:00`) evaluates accurately at `23:30`, `02:00`, `10:00` | `PASS` (unit test) |
| 11 | Battery threshold edge cases (`31%`, `30%`, `15%`) switch accurately | `PASS` (unit test) |
| 12 | Charging rule overrides low-battery rule while plugged in and records revert target | `PASS` (unit test) |
| 13 | OS Power Saver while discharging switches to `ULTRA_BATTERY_SAVER` when battery rules enabled | `PASS` (unit test) |
| 14 | Inverted user thresholds (`ultra > optimized`) normalized safely | `PASS` (unit test) |
| 15 | DataStore round-trips all mode & automation fields and resets cleanly | `PASS` (Robolectric test) |
| 16 | Live `AppBlockingService` latency under Doze / screen-off | `IMPLEMENTED_NOT_VERIFIED` (requires physical phone) |
| 17 | Real battery drain delta (mAh/%) across 24h per mode | `IMPLEMENTED_NOT_VERIFIED` (requires physical phone) |
| 18 | CPU, RAM, and AlarmManager/JobScheduler wakeup counts in Android Studio Profiler | `IMPLEMENTED_NOT_VERIFIED` (requires physical phone/ADB) |
| 19 | Two physical phones syncing policies/commands under mismatched local modes (`MAX` vs `ULTRA`) | `IMPLEMENTED_NOT_VERIFIED` (requires 2 physical phones) |
| 20 | UI visual/RTL/TalkBack/48dp check on compact & tablet screens | `IMPLEMENTED_NOT_VERIFIED` (requires emulator/device) |

---

## 4. Changed Files
- `app/src/main/java/com/example/domain/PerformanceModeEngine.kt` (new)
- `app/src/main/java/com/example/data/local/LocalPreferencesStore.kt`
- `app/src/main/java/com/example/enforcement/DeviceTelemetryHelper.kt`
- `app/src/main/java/com/example/enforcement/BackgroundCrossDeviceAgent.kt`
- `app/src/main/java/com/example/enforcement/AppBlockingService.kt`
- `app/src/main/java/com/example/viewmodel/FocusSyncViewModel.kt`
- `app/src/main/java/com/example/ui/components/PerformanceModesSection.kt` (new)
- `app/src/main/java/com/example/ui/screens/SettingsScreen.kt`
- `app/src/main/java/com/example/ui/screens/DashboardScreen.kt`
- `app/src/main/java/com/example/ui/screens/DevicesHubScreen.kt`
- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/test/java/com/example/PerformanceModesEngineTest.kt` (new)
- `docs/PERFORMANCE_MODES_IMPLEMENTATION_STATUS.md` (new)
