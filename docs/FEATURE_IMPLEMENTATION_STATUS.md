# Sync — Feature Implementation Status

Honest engineering status tracker for the 7 production capabilities and baseline performance/motion fixes.

Status definitions:
- `NOT_STARTED`
- `IN_PROGRESS`
- `IMPLEMENTED_NOT_VERIFIED` — Code implemented and compiles; requires physical Android hardware, launcher, or two live phones for final verification.
- `TESTING`
- `BLOCKED`
- `VERIFIED_COMPLETE` — Verified in this environment by automated JVM/Robolectric/Firestore rules tests and clean compilation.

## Baseline Stabilization (Phase 0)
- Build stabilization (missing imports fix): `VERIFIED_COMPLETE` (`compile_applet` succeeded)
- Performance & motion unit tests (`PerformanceAndMotionEngineTest`): `VERIFIED_COMPLETE` (`./gradlew :app:testDebugUnitTest` passed)
- Room migrations (`migration1To2` v1→v4 & `migration3To4` v3→v4): `VERIFIED_COMPLETE` (Robolectric passed)

## 7 Capabilities
| # | Capability | Code Status | Verification Notes |
|---|---|---|---|
| 1 | Extra Time Requests (10/15/30m + custom ≤120m, atomic approval + manager note) | `IMPLEMENTED_NOT_VERIFIED` | Pure engine (`TimeGovernanceEngine`), threshold/exhausted helpers, and manager decision note dialog verified by JVM/Robolectric tests (`SevenCapabilitiesUnitTest`, `RemainingGapsUnitTest`); real 2-phone live approval sync requires physical devices. |
| 2 | Immutable Shared-Time Ledger ("تاریخچه زمان" + compensating correction dialog) | `IMPLEMENTED_NOT_VERIFIED` | Filtering, search, cursor pagination, and append-only manager compensating corrections (`TIME_CORRECTION`) verified by unit tests; UI dialog & repository compiled; live multi-device server timestamp verification requires deployed rules & devices. |
| 3 | Native `RemoteViews` Home Widget (S/M) & Quick Settings `TileService` | `IMPLEMENTED_NOT_VERIFIED` | Zero-dependency native XML layouts, `AppWidgetProvider`, `TileService`, and event-driven `WidgetSnapshotStore` compiled; launcher pinning/resizing/reboot refresh require physical hardware. |
| 4 | Reusable Rule Profiles (presets + CRUD + rename + delete confirm + Diff Merge/Replace) | `IMPLEMENTED_NOT_VERIFIED` | 6 system presets, JSON round-trip, `MERGE`/`REPLACE` diff counts, rename/edit dialog, warn-then-confirm delete, and version increments verified by unit tests; multi-device sync requires physical devices. |
| 5 | Device Health Center (local + remote linked devices + deduped alerts) | `IMPLEMENTED_NOT_VERIFIED` | Freshness, severity scoring, offline/revoked/low-battery handling for both local and remote devices (`evaluateRemoteDevice`), and cooldown dedupe verified by unit tests; Android Settings deep links require physical device. |
| 6 | Visual Usage Calendar Heatmap (Analytics integration) | `IMPLEMENTED_NOT_VERIFIED` | 5-tier intensity math, 7/30/90d ranges, deltas, and shared vs device time separation verified by unit tests; visual RTL/LTR layout QA requires physical device. |
| 7 | Dual-Mode AES-256-GCM Encrypted Backup & Restore (SAF + Keystore) | `IMPLEMENTED_NOT_VERIFIED` | Portable PBKDF2 AES-256-GCM round-trip, wrong password, tampered ciphertext, weak password, Keystore provider, and sensitive-key redaction verified by unit tests; SAF file picker UX & real Android Keystore require physical device. |

## Environment Limitations (Brutally Honest)
This cloud build container has **no physical Android hardware, no ADB, no emulator, and no two live phones**. Therefore:
- Battery % reduction figures are **not claimed** as measured.
- 60Hz / 120Hz `Perfetto` / `Macrobenchmark` frame traces are **not claimed**.
- Real two-device simultaneous usage sync, launcher widget rendering, Quick Settings tile interaction, real Android Keystore hardware attestation, and Android Settings deep links remain `IMPLEMENTED_NOT_VERIFIED` until verified on physical hardware.
