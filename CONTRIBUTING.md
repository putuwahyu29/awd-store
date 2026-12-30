# Contributing

Thanks for your interest in Awd Store.

## Reporting bugs

Open an issue with the app version, your phone model and Android version,
the steps to reproduce the problem, and a screenshot if it helps.

## Pull requests

1. Fork the repository and create a branch from `main`.
2. Keep changes focused. Match the existing Kotlin and Compose style.
3. Run the unit tests before opening the pull request:

   ```bash
   ./gradlew testDebugUnitTest assembleDebug --no-daemon
   ```

4. Describe what changed and why in the pull request.

Please keep secrets, keystores, and compiled APKs out of Git commits.
Catalog changes belong in `catalog.json`; no app rebuild is needed for them.
