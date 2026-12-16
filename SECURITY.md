# Security Policy

## Scope

KYS Monitor is a client-only Android application that communicates directly with `https://t3kys.com` over HTTPS (TLS 1.3). It does not use any backend relay, analytics, crash reporting, or third-party tracking service.

## Credential & Data Storage

- Credentials are encrypted locally on-device using `AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit key) inside private app storage (`MODE_PRIVATE`).
- Cached application data, evaluation details, and change history are stored strictly inside the app's private `filesDir`.
- `android:allowBackup="false"` is configured in `AndroidManifest.xml` to prevent local app data from being backed up to external cloud storage.
- Logging out wipes stored credentials, session cookies, and all locally cached files.

## Sensitive Information

When opening issues or pull requests, never publish:

- T3 KYS passwords or session cookies;
- personal email addresses, team IDs, or private application records;
- signing keystores (`*.jks`, `*.keystore`) or `local.properties`.

## Reporting a Vulnerability

If you discover a security issue, please avoid posting sensitive exploit details publicly and contact the repository maintainer privately through GitHub.
