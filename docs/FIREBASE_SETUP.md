# Firebase and Firestore setup

This guide documents the Firebase integration present on the current \`main\` branch. It does not describe backend code that may exist on other branches.

## What Firebase is used for

The Android app uses:

- Firebase Authentication for signed-in identity and Google sign-in integration.
- Cloud Firestore for user-scoped and household-scoped device data, policies, quotas, events, commands, focus sessions, and governance records.

The source uses a **named Firestore database**. The configured database ID is stored in:

- \`app/src/main/res/values/firebase_applet_config.xml\`
- \`firebase.json\`

Both currently refer to:

\`ai-studio-android-sync-a8fc4c6b-918a-4d47-a37d-95965b2bb026\`

The Firebase project ID is not declared in \`firebase.json\`; select the intended Firebase project explicitly with the Firebase CLI.

## Create and configure a Firebase project

1. Create a Firebase project that you control.
2. Register an Android application with package/application ID \`com.aistudio.focussync.kqxmpv\`.
3. Enable the Google sign-in provider in Firebase Authentication if Google sign-in is required.
4. Configure the OAuth client/consent settings required by Google Identity and Credential Manager.
5. Register the SHA-1 and SHA-256 fingerprints of the debug and production signing certificates as appropriate for the app you are testing.
6. Create the named Firestore database whose ID matches the value above, in the intended region.
7. Download the matching Android \`google-services.json\` and put it at \`app/google-services.json\`.
8. Keep the downloaded file out of source control. The repository should not contain a production Firebase config or service-account key.

Firebase configuration values identify a project; they are not substitutes for secure Authentication and Firestore Rules.

## Deploy Firestore Rules

The root \`firebase.json\` maps the configured Firestore database to \`firestore.rules\`.

After selecting the correct Firebase project, review the rules and deploy them:

\`\`\`bash
firebase login
firebase use --add
firebase deploy --only firestore --project <YOUR_FIREBASE_PROJECT_ID>
\`\`\`

Confirm in Firebase Console that the rules were deployed to the intended project and named database. Never deploy permissive test rules to production.

The rules use a deny-by-default fallback and then add explicit access conditions for user and household data. They validate document fields, authenticated identity, household membership, manager roles, selected append-only records, and cross-user boundaries. These policies are security-critical: test rule changes in the Emulator before deploying.

## Firestore data layout

The current rules define a top-level user data tree and a household data tree.

Representative user-scoped subcollections:

- \`devices\`
- \`deviceGroups\`
- \`policies\`
- \`sharedQuotas\`
- \`usageEvents\`
- \`commands\`
- \`focusSessions\`
- \`goals\`
- \`tamperEvents\`
- \`overrideLogs\`
- \`recommendations\`
- \`extensionState\`

Representative household-scoped subcollections:

- \`devices\` (with nested \`apps\`)
- \`deviceGroups\`
- \`policies\`
- \`policyAcks\`
- \`sharedQuotas\`
- \`usageEvents\`
- \`commands\`
- \`focusSessions\`
- \`goals\`
- \`tamperEvents\`
- \`overrideLogs\`
- \`recommendations\`
- \`timeRequests\`
- \`timeLedger\`
- \`ruleProfiles\`
- \`deviceHealth\`
- \`extensionState\`

There is also a top-level \`pairingTokens\` collection. Read/write behavior is determined by the specific match blocks in \`firestore.rules\`; do not infer permissions from this inventory.

## Firebase Emulator

The Firestore Emulator is configured at \`127.0.0.1:8085\` in the repository's \`firebase.json\`.

See [Testing](TESTING.md) for the exact rule-test command and test limitations. The emulator tests use a demo project ID and do not connect to production data.

## Important current-main limitations

- There is no checked-in \`functions/\` directory on \`main\`.
- There is no Firebase Cloud Functions deployment configuration on \`main\`.
- There is no checked-in \`.firebaserc\`; Firebase CLI project selection is a maintainer responsibility.
- There is no Firebase App Check provider initialization in the current \`main\` app build configuration.
- The repository contains Firestore Rules and emulator tests, but these tests do not prove that the correct rules are deployed to your production project.
- The presence of a Firebase config file does not configure billing, quotas, backups, retention, access monitoring, or abuse alerting.

Do not deploy instructions or callable function names copied from a different branch unless those source files have first been merged and reviewed on \`main\`.

## Operations to complete before production

- Confirm Google Authentication works with the exact production application ID and signing certificate.
- Confirm named Firestore database ID and region.
- Run the Firestore Rules Emulator tests.
- Review every collection's access policy and data-retention requirements.
- Configure billing limits, budget alerts, monitoring, and operational ownership.
- Test new-user onboarding, pairing, revocation, offline recovery, and account deletion against the actual Firebase project.
- Complete the privacy policy and Google Play Data safety declarations.