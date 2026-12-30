# Awd Store

<p align="center">
  <img src="branding/awd-store-logo.svg" width="128" height="128" alt="Awd Store Logo">
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg?style=flat-square" alt="MIT License"></a>
  <img src="https://img.shields.io/badge/Platform-Android-green?style=flat-square&logo=android" alt="Platform">
  <img src="https://img.shields.io/badge/Language-Kotlin-purple?style=flat-square&logo=kotlin" alt="Kotlin">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-blue?style=flat-square&logo=jetpackcompose" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Version-v1.0.0-0ea5e9?style=flat-square" alt="Version">
</p>

**Awd Store** is an open-source Android app store for apps by
[I Putu Agus Wahyu Dupayana](https://github.com/putuwahyu29). Browse the
catalog, check for updates, and install or update apps directly from their
official GitHub releases, without opening a browser.

---

## Language / Bahasa
* [English (Main)](README.md)
* [Bahasa Indonesia](README.id.md)

---

## Table of Contents
- [Features](#features)
- [Apps in the Catalog](#apps-in-the-catalog)
- [Installation (Signed APK)](#installation-signed-apk)
- [Dynamic Catalog](#dynamic-catalog)
- [Project Structure](#project-structure)
- [Build & Test Locally](#build--test-locally)
- [CI/CD & Release Standards](#cicd--release-standards)
- [Security & Privacy](#security--privacy)
- [Contributing & License](#contributing--license)

---

## Features
- **Dynamic Catalog** — The app list comes from [`catalog.json`](catalog.json)
  in this repository. Apps can be added, changed, or removed without
  rebuilding Awd Store.
- **Bilingual Catalog** — Categories and descriptions are available in
  English and Indonesian and follow the language selected in the app.
- **Homepage & Screenshots** — Every app links to its official homepage and
  shows its Android screenshots from that homepage.
- **Update Checker** — Latest versions are read from GitHub Releases and
  compared with the version installed on the phone, including total
  download counts across all versions.
- **Install & Update In-App** — Download APKs with progress, then install,
  update one by one or all at once, open, or uninstall through the Android
  system dialogs. No silent installs.
- **Verified Downloads** — SHA-256 checksum, package name, and signing
  certificate are checked before an APK is handed to the installer.
- **Lightweight** — About 2 MB. System, light, and dark themes, with a
  responsive layout for phones and tablets.

## Apps in the Catalog
| App | Category |
| --- | --- |
| [WristRoute](https://github.com/putuwahyu29/wristroute) | Huawei Watch |
| [WatchShutter](https://github.com/putuwahyu29/watchshutter) | Huawei Watch |
| [HuaFace Studio](https://github.com/putuwahyu29/huaface) | Huawei Watch |
| [TeleDrive](https://github.com/putuwahyu29/awd-teledrive-android) | Cloud & Files |
| [TelePhoto](https://github.com/putuwahyu29/awd-telephoto-android) | Cloud & Files |
| [DriveRouter](https://github.com/putuwahyu29/awd-driverouter-android) | Cloud & Files |
| [R2Cloud](https://github.com/putuwahyu29/awd-r2cloud-android) | Cloud & Files |
| Awd Store | System |

The built-in catalog contains only Awd Store itself. Everything else is
loaded from `catalog.json` and cached for offline use.

## Installation (Signed APK)
1. Open the **[GitHub Releases](https://github.com/putuwahyu29/awd-store/releases)** page.
2. Download **`AwdStore-v<version>.apk`**.
3. Allow installation from your browser/file manager if prompted
   (`minSdk 26` / Android 8.0+), then install.

> Only **signed release APKs** are published on GitHub Releases. Debug
> builds are never published as releases. Play Protect may warn about APKs
> installed from outside the Play Store; that is normal for direct GitHub
> distribution.

## Dynamic Catalog
On every update check, Awd Store reads
`https://raw.githubusercontent.com/putuwahyu29/awd-store/main/catalog.json`.
Each entry defines `name`, `repo`, `package`, `category`, `categoryEn`,
`tagline`, `taglineEn`, `description`, `descriptionEn`, `accent`,
`homepage`, and `screenshots` (HTTPS URLs of the app's Android screenshots
from its official homepage). Editing that file is enough to change the
catalog for every user. If the file cannot be reached, the last cached
catalog is used.

## Project Structure
```text
awd-store/
├── app/                     # Android app (Kotlin + Compose + Material 3)
│   └── src/main/java/com/awd/store/
│       ├── Catalog.kt       # Built-in catalog (Awd Store only) & version logic
│       ├── RemoteCatalog.kt # Dynamic catalog from catalog.json
│       ├── GitHubClient.kt  # GitHub Releases, downloads, SHA-256 checks
│       ├── DeviceApps.kt    # Installed apps, install/uninstall intents
│       ├── Screenshots.kt   # Homepage screenshot loading & cache
│       ├── Strings.kt       # English & Indonesian UI text
│       └── MainActivity.kt  # Store UI
├── catalog.json             # Dynamic catalog served to the app
├── docs/                    # Release notes per version
├── branding/                # Logo asset (SVG)
├── CHANGELOG.md
├── CONTRIBUTING.md
├── SECURITY.md
├── LICENSE                  # MIT License
└── .github/workflows/       # Android CI & signed release workflow
```

## Build & Test Locally
**Prerequisites:** JDK 17+, Android SDK 35 (`platforms;android-35`,
`build-tools;35.0.0`).

```bash
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

Release signing reads `ANDROID_KEYSTORE_PATH`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and
`ANDROID_KEY_PASSWORD` from the environment. Without them, the release
build falls back to the debug key for local testing only.

## CI/CD & Release Standards
- **Workflow:** [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)
  - On pushes/PRs to `main`: runs unit tests and verifies debug compilation.
  - On version tags (`v*`): **requires** all four signing secrets below
    (`apksigner verify` runs before upload; no debug fallback):
    - `ANDROID_KEYSTORE_BASE64`
    - `ANDROID_KEYSTORE_PASSWORD`
    - `ANDROID_KEY_ALIAS`
    - `ANDROID_KEY_PASSWORD`
  - **Release Title:** `Awd Store vX.Y.Z`
  - **Release Asset:** `AwdStore-vX.Y.Z.apk`
  - **Release Notes:** `docs/release-notes-vX.Y.Z.md`
- **Versioning:** Semantic Versioning (`MAJOR.MINOR.PATCH`). Update
  `versionCode` and `versionName` in `app/build.gradle.kts`, add the
  release notes file, then create the matching `vX.Y.Z` tag.

## Security & Privacy
- No account, no analytics, no tracking. The app only talks to GitHub and
  the official app homepages over HTTPS.
- Downloaded APKs are verified against the GitHub SHA-256 digest when
  available, and the package name and signing certificate must match the
  catalog and the installed app before an update is offered to the system
  installer.
- Backups are disabled (`allowBackup="false"`).

## Contributing & License
- **Author & Maintainer:** Agus Wahyu Dupayana ([@putuwahyu29](https://github.com/putuwahyu29))
- **License:** [MIT License](LICENSE)
- Contributions, bug reports, and pull requests are welcome. See
  [CONTRIBUTING.md](CONTRIBUTING.md). Please keep secrets, keystores, and
  compiled APKs out of Git commits.
