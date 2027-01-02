# Changelog

All notable changes to Awd Store are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and versions follow [Semantic Versioning](https://semver.org/).

## [1.0.4] - 2027-01-02

### Security, Standards & Hygiene
- Added `CODE_OF_CONDUCT.md`, `.github/dependabot.yml`, and `.github/pull_request_template.md`.
- Bumped version to `1.0.4` (`versionCode` 13).

## [1.0.3] - 2026-12-30

### Added
- Background APK downloads with progress, completion, and failure
  notifications. Downloads keep running after leaving the app.

## [1.0.2] - 2026-12-30

### Fixed
- Detail Info rows stay tidy with long repository names: proportional
  label/value columns, right-aligned values that wrap cleanly.

### Added
- Disposable Mail and TeleScreen in the catalog.
- Real app logos in the catalog even before an app is installed.
- Screenshots shown in full without cropping; tighter detail spacing.

## [1.0.1] - 2026-12-30

### Fixed
- Screenshot viewer now swipes between images with a page counter and
  dot indicator, and adapts to portrait and landscape.
- Home cards no longer truncate text: two-line descriptions and a
  shorter version label.

## [1.0.0] - 2026-12-30

### Added
- Dynamic app catalog from `catalog.json`, with English and Indonesian
  descriptions that follow the selected language.
- Homepage links and Android screenshots for every app in the catalog.
- Update checks against GitHub Releases, including total download counts
  across all versions.
- In-app download, install, update (single or all), open, and uninstall
  through the Android system dialogs.
- System, light, and dark themes with a responsive phone and tablet layout.
- SHA-256, package name, and signing certificate verification before install.
