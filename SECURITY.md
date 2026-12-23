# Security Policy

## Scope and support status

This repository is a developing Android application. A formal supported-version matrix and guaranteed response time are not currently defined. Report the exact commit or release under review.

## Reporting a vulnerability

Please do not publish exploitable details, credentials, personal data, pairing secrets, API keys, or proof-of-concept attacks in a public issue.

Use GitHub's private vulnerability reporting / Security Advisories for this repository when that feature is available. If private reporting is unavailable, contact the repository owner privately through the GitHub profile. Include:

- Affected commit, version, device, and Android version.
- Security impact and realistic preconditions.
- Minimal reproduction steps that do not expose real user data.
- Any suggested mitigation.

Allow the maintainer a reasonable opportunity to investigate before public disclosure.

## Sensitive material

Never commit or share:

- \`google-services.json\` from a private production project.
- Firebase service-account JSON or Admin SDK credentials.
- \`.env\` files containing real API keys.
- Gemini API keys or external feed bearer tokens.
- Android signing keystores, private keys, or signing passwords.
- User database exports, backup files, pairing QR codes, pairing secrets, PINs, or access tokens.

Use GitHub Actions Secrets for CI credentials. The current workflow expects \`GOOGLE_SERVICES_JSON_BASE64\`, \`DEBUG_KEYSTORE_BASE64\`, and optionally the three Release signing secrets. Do not put secret values in GitHub Actions variables or workflow source.

## Existing safeguards in source

The current main branch contains:

- A deny-by-default Firestore Rules fallback with field validation and user/household membership checks.
- Emulator tests for unauthenticated access, cross-user access, selected immutable records, focus-session terminal state, and time governance.
- LAN application messages using AES-256-GCM, timestamp/nonce freshness checks, and pairing-key derivation.
- Encrypted backup modes using AES-256-GCM; portable mode derives a key with PBKDF2-HMAC-SHA256, while local mode uses Android Keystore.
- Android network security configuration that blocks cleartext HTTP except loopback.
- Android backup/data-extraction rules that exclude app data stores.
- Local encrypted handling for selected secrets, including external HTTPS tokens.

These are implementation details, not a proof of complete security.

## Known limitations and review requirements

- Android client code is distributed to user-controlled devices and can be inspected, modified, or instrumented. Never rely only on client-side checks to authorize cloud operations.
- The current main branch has no Cloud Functions source directory and no App Check provider initialization. Do not assume backend callable-function or App Check protections from another branch are present here.
- The LAN protocol is a local-network application protocol, not an HTTPS transport.
- Pairing tokens and household authorization must be reviewed against the current Firestore Rules, not inferred from UI behavior.
- Android Accessibility, Device Admin, overlay, and battery-optimization access are sensitive platform capabilities and must be transparently explained.
- The app sends contextual information to Google Gemini when the user invokes AI features. Review [Privacy and data flows](docs/PRIVACY.md).
- Automated tests do not replace production Firebase review, penetration testing, physical-device testing, or legal/platform compliance checks.

## Security maintenance

- Keep Gradle dependencies and Android build plugins updated deliberately and test upgrades.
- Review Firestore Rules whenever data models or access paths change.
- Add negative tests when adding new roles, documents, commands, or pairing flows.
- Verify backup cryptography and migrations before changing the backup format.
- Never commit secrets, even temporarily. Deleting a secret in a later commit does not remove it from Git history.
- Rotate any credential that is exposed and review access logs where applicable.