# Android permissions and special access

Sync requests several Android permissions because app-usage monitoring and enforcement require operating-system access that ordinary applications do not receive by default. This guide reflects the current \`AndroidManifest.xml\` and related source files on \`main\`.

A declaration in the manifest does not mean permission is already granted. Some permissions require the user to open Android Settings and enable access manually. Android and device manufacturers may also restrict background behavior.

## Permissions declared by the app

| Permission / component | Why it is present | User / platform considerations |
|---|---|---|
| \`INTERNET\` | Firebase, Gemini, update checks, and optional HTTPS sources | Network traffic depends on which optional features are used |
| \`ACCESS_NETWORK_STATE\` | Detect online/offline connectivity | Used to adapt synchronization and enforcement behavior |
| \`ACCESS_WIFI_STATE\` | Inspect Wi-Fi state for local-network pairing | LAN discovery requires a suitable local network |
| \`CHANGE_WIFI_MULTICAST_STATE\` | Support multicast-based NSD/mDNS discovery | Used by local-network device discovery |
| \`RECEIVE_BOOT_COMPLETED\` | Recover eligible scheduled/enforcement state after reboot | Android background execution limits still apply |
| \`VIBRATE\` | Haptic feedback | Can be disabled in app settings or system settings |
| \`PACKAGE_USAGE_STATS\` | Read app-usage statistics and related usage history | Requires the user to grant Usage Access in system settings |
| \`POST_NOTIFICATIONS\` | Show status, reminders, enforcement, and service notifications on supported Android versions | Runtime permission on Android 13+ |
| \`SYSTEM_ALERT_WINDOW\` | Display the blocking shield above other apps | Requires special “Display over other apps” access |
| \`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS\` | Support the app's user-directed battery-optimization settings flow | The source also opens the direct exemption-request action; review current Google Play policy and Android eligibility before distribution |
| \`SCHEDULE_EXACT_ALARM\` | Support time-critical schedules and enforcement alarms | Special access is subject to Android version and user/system controls |
| \`ACCESS_NOTIFICATION_POLICY\` | Support optional Do Not Disturb/bedtime behavior | User must grant notification-policy access |
| \`FOREGROUND_SERVICE\` and \`FOREGROUND_SERVICE_SPECIAL_USE\` | Run the app-usage enforcement foreground service | Android requires a visible, correctly typed foreground-service experience and policy justification |
| \`CAMERA\` | Scan QR codes in supported pairing flows | Camera hardware is declared optional; permission should only be requested when the user enters the scan flow |

The app does not declare \`QUERY_ALL_PACKAGES\`; it declares an intent query for launcher activities instead. The visible app catalog is therefore tied to Android package-visibility rules and the implemented discovery logic.

## Accessibility Service

The app declares \`FocusAccessibilityService\` with:

- Event type: \`TYPE_WINDOW_STATE_CHANGED\`.
- Ability to retrieve window content.
- Ability to inspect interactive windows.
- Gesture capability disabled (\`canPerformGestures=false\`).

The service observes window changes to determine which app package is in the foreground and which packages are visible in split-screen or floating-window scenarios. This supports immediate policy evaluation and app blocking.

When strict protection / Child mode / app lock is active and the Tamper Guard checks a Settings or installer screen, the service can traverse up to 40 visible accessibility nodes and read their text and content descriptions to detect relevant settings/uninstall actions. This means the service has access to some visible UI text in that specific anti-tamper path. Do not describe the service as incapable of accessing screen text.

The service is not configured to perform gestures. Users must explicitly enable it through Android Accessibility Settings. The in-app explanation and privacy disclosures must accurately describe its purpose and scope.

## Device Administrator

The manifest declares a device-admin receiver with the \`force-lock\` policy. This is separate from the Accessibility Service. The app can use the administrator capability for the device-lock behavior described in its UI.

Device-admin activation must be explicit and revocation/uninstall implications must be explained clearly. Do not claim that it makes the app impossible to uninstall.

## Overlay shield

The \`SYSTEM_ALERT_WINDOW\` access supports displaying the blocking shield above another app. Without overlay access, the app may need to fall back to an Activity or notification path. Test both granted and denied states.

## Battery and exact alarms

Android Doze, App Standby, OEM task managers, and battery optimization can delay background work. The app exposes performance modes and a battery settings flow, but cannot guarantee a fixed polling latency or battery reduction on all devices.

The current source declares \`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS\` and uses \`Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS\`. This is a sensitive Play-policy area. Before Play submission, confirm that the app qualifies under current policy, that the request is core to the app's function, and that disclosure/consent are implemented correctly. If it does not qualify, remove the direct exemption request and use the standard system battery settings flow instead.

Exact-alarm and Do Not Disturb permissions also require explicit user-facing explanation and testing on the supported Android versions.

## Network cleartext policy

\`res/xml/network_security_config.xml\` blocks cleartext HTTP traffic globally while permitting loopback traffic for \`127.0.0.1\` and \`localhost\`. The app's local-network protocol has its own AES-GCM application-layer encryption. Do not confuse this with a blanket HTTPS requirement for every LAN packet.

## Permission UX requirements before release

- Ask for each special permission only when the related feature is introduced.
- Explain the exact feature that will stop working when access is denied.
- Provide a path back to the relevant Android Settings page.
- Handle permission revocation while the app is running.
- Do not repeatedly prompt or make misleading claims about what the permission can access.
- Recheck Google Play's current policy for Accessibility, Device Admin, overlays, exact alarms, foreground services, and battery-optimization exemptions.
- Test permission flows on Android 7 through the supported target versions and major OEM skins.