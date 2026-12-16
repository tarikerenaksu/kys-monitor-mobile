# Contributing

Thanks for your interest in contributing to KYS Monitor!

## Guidelines

- Keep the app lightweight, clean, and free of unnecessary dependencies or tracking SDKs.
- Never include credentials, personal data, `local.properties`, or signing keystores in commits.
- Ensure all unit tests and debug builds pass before opening a pull request:

```bash
./gradlew testDebugUnitTest assembleDebug
```

## Pull Requests

Please include:

- A clear summary of what changed and why;
- Screenshots for any UI changes (with personal information redacted);
- Verification details (Android version / emulator or physical device).
