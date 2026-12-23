# Sync documentation

This directory contains engineering and operating documentation for the **current \`main\` branch**. Read the project README first, then use the guides below for the area you are changing.

## Project overview

| Document | What it covers |
|---|---|
| [Feature catalog](FEATURES.md) | User-facing capabilities, current implementation boundaries, and feature limitations |
| [Architecture](ARCHITECTURE.md) | App layers, modules, data flow, local storage, Firebase, LAN, AI, and backup boundaries |
| [Building the app](BUILDING.md) | Toolchain, local setup, Debug/Release builds, signing, and GitHub Actions |
| [Firebase setup](FIREBASE_SETUP.md) | Firebase project, named Firestore database, Authentication, rules, emulator, and deployment |
| [Testing](TESTING.md) | JVM/Robolectric tests, Firestore Rules Emulator tests, CI coverage, and hardware QA |
| [Android permissions](ANDROID_PERMISSIONS.md) | Every declared permission and why the app requests it |
| [Privacy and data flows](PRIVACY.md) | Data categories, local/cloud/AI/LAN processing, backup, and outstanding disclosures |
| [Release checklist](RELEASE_CHECKLIST.md) | A practical go/no-go checklist before public distribution |

## Existing implementation reports

These reports document focused engineering work and verification boundaries:

- [Feature implementation status](FEATURE_IMPLEMENTATION_STATUS.md)
- [Haptic implementation status](HAPTIC_IMPLEMENTATION_STATUS.md)
- [Performance modes implementation status](PERFORMANCE_MODES_IMPLEMENTATION_STATUS.md)
- [Visual identity and motion implementation status](VISUAL_MOTION_IMPLEMENTATION_STATUS.md)
- [UI alignment and settings refactor status](UI_ALIGNMENT_SETTINGS_REFACTOR_STATUS.md)
- [External time management integration](../app/docs/EXTERNAL_TIME_MANAGEMENT.md)

## Important branch and status rule

Unless a document explicitly says otherwise, it describes files present on \`main\`. Do not assume code or backend changes from another branch are part of \`main\`.

A feature can be present in source code without being fully verified on physical phones, deployed to a Firebase project, or approved for store distribution. Status reports distinguish implementation from verification.