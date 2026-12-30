# Awd Store

<p align="center">
  <img src="branding/awd-store-logo.svg" width="128" height="128" alt="Logo Awd Store">
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg?style=flat-square" alt="Lisensi MIT"></a>
  <img src="https://img.shields.io/badge/Platform-Android-green?style=flat-square&logo=android" alt="Platform">
  <img src="https://img.shields.io/badge/Language-Kotlin-purple?style=flat-square&logo=kotlin" alt="Kotlin">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-blue?style=flat-square&logo=jetpackcompose" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Version-v1.0.3-0ea5e9?style=flat-square" alt="Versi">
</p>

**Awd Store** adalah toko aplikasi Android open-source untuk aplikasi buatan
[I Putu Agus Wahyu Dupayana](https://github.com/putuwahyu29). Jelajahi
katalog, cek pembaruan, lalu pasang atau perbarui aplikasi langsung dari
rilis GitHub resminya, tanpa membuka browser.

---

## Language / Bahasa
* [English (Main)](README.md)
* [Bahasa Indonesia](README.id.md)

---

## Daftar Isi
- [Fitur](#fitur)
- [Aplikasi di Katalog](#aplikasi-di-katalog)
- [Instalasi (APK Signed)](#instalasi-apk-signed)
- [Katalog Dinamis](#katalog-dinamis)
- [Struktur Proyek](#struktur-proyek)
- [Build & Test Lokal](#build--test-lokal)
- [Standar CI/CD & Rilis](#standar-cicd--rilis)
- [Keamanan & Privasi](#keamanan--privasi)
- [Kontribusi & Lisensi](#kontribusi--lisensi)

---

## Fitur
- **Katalog Dinamis** — Daftar aplikasi berasal dari
  [`catalog.json`](catalog.json) di repo ini. Aplikasi bisa ditambah,
  diubah, atau dihapus tanpa build ulang Awd Store.
- **Katalog Dua Bahasa** — Kategori dan deskripsi tersedia dalam bahasa
  Indonesia dan Inggris, mengikuti bahasa yang dipilih di aplikasi.
- **Homepage & Tangkapan Layar** — Setiap aplikasi terhubung ke homepage
  resminya dan menampilkan tangkapan layar versi Android dari homepage itu.
- **Cek Pembaruan** — Versi terbaru dibaca dari GitHub Releases dan
  dibandingkan dengan versi yang terpasang di HP, termasuk total unduhan
  semua versi.
- **Pasang & Perbarui di Aplikasi** — Unduh APK dengan indikator progres,
  lalu pasang, perbarui satu per satu atau semua sekaligus, buka, dan hapus
  lewat dialog sistem Android. Tidak ada pemasangan diam-diam.
- **Unduhan Terverifikasi** — Checksum SHA-256, package name, dan
  sertifikat penandatangan diperiksa sebelum APK diserahkan ke installer.
- **Ringan** — Sekitar 2 MB. Tema Sistem, Terang, dan Gelap, dengan
  tampilan responsif untuk HP dan tablet.

## Aplikasi di Katalog
| Aplikasi | Kategori |
| --- | --- |
| [WristRoute](https://github.com/putuwahyu29/wristroute) | Jam Huawei |
| [WatchShutter](https://github.com/putuwahyu29/watchshutter) | Jam Huawei |
| [HuaFace Studio](https://github.com/putuwahyu29/huaface) | Jam Huawei |
| [TeleDrive](https://github.com/putuwahyu29/awd-teledrive-android) | Cloud & File |
| [TelePhoto](https://github.com/putuwahyu29/awd-telephoto-android) | Cloud & File |
| [DriveRouter](https://github.com/putuwahyu29/awd-driverouter-android) | Cloud & File |
| [R2Cloud](https://github.com/putuwahyu29/awd-r2cloud-android) | Cloud & File |
| Awd Store | Sistem |

Katalog bawaan hanya berisi Awd Store. Aplikasi lain dimuat dari
`catalog.json` dan disimpan sebagai cache untuk pemakaian offline.

## Instalasi (APK Signed)
1. Buka halaman **[GitHub Releases](https://github.com/putuwahyu29/awd-store/releases)**.
2. Unduh **`AwdStore-v<versi>.apk`**.
3. Izinkan pemasangan dari browser/file manager bila diminta
   (`minSdk 26` / Android 8.0+), lalu pasang.

> Hanya **APK rilis signed** yang diterbitkan di GitHub Releases. Build
> debug tidak pernah diterbitkan sebagai rilis. Play Protect mungkin
> memberi peringatan untuk APK dari luar Play Store; itu normal untuk
> distribusi langsung dari GitHub.

## Katalog Dinamis
Setiap cek pembaruan, Awd Store membaca
`https://raw.githubusercontent.com/putuwahyu29/awd-store/main/catalog.json`.
Setiap entri berisi `name`, `repo`, `package`, `category`, `categoryEn`,
`tagline`, `taglineEn`, `description`, `descriptionEn`, `accent`,
`homepage`, dan `screenshots` (URL HTTPS tangkapan layar versi Android
dari homepage resmi aplikasi). Mengedit file itu cukup untuk mengubah
katalog semua pengguna. Bila file tidak terjangkau, katalog cache terakhir
yang dipakai.

## Struktur Proyek
```text
awd-store/
├── app/                     # Aplikasi Android (Kotlin + Compose + Material 3)
│   └── src/main/java/com/awd/store/
│       ├── Catalog.kt       # Katalog bawaan (hanya Awd Store) & logika versi
│       ├── RemoteCatalog.kt # Katalog dinamis dari catalog.json
│       ├── GitHubClient.kt  # GitHub Releases, unduhan, cek SHA-256
│       ├── DeviceApps.kt    # Aplikasi terpasang, intent pasang/hapus
│       ├── Screenshots.kt   # Muat & cache tangkapan layar homepage
│       ├── Strings.kt       # Teks UI Inggris & Indonesia
│       └── MainActivity.kt  # UI toko
├── catalog.json             # Katalog dinamis untuk aplikasi
├── docs/                    # Catatan rilis tiap versi
├── branding/                # Aset logo (SVG)
├── CHANGELOG.md
├── CONTRIBUTING.md
├── SECURITY.md
├── LICENSE                  # Lisensi MIT
└── .github/workflows/       # Workflow CI Android & rilis signed
```

## Build & Test Lokal
**Prasyarat:** JDK 17+, Android SDK 35 (`platforms;android-35`,
`build-tools;35.0.0`).

```bash
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

Signing release membaca `ANDROID_KEYSTORE_PATH`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, dan
`ANDROID_KEY_PASSWORD` dari environment. Tanpa secret itu, build release
memakai kunci debug hanya untuk pengujian lokal.

## Standar CI/CD & Rilis
- **Workflow:** [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)
  - Push/PR ke `main`: unit test dan verifikasi kompilasi debug.
  - Tag versi (`v*`): **wajib** empat secret signing berikut
    (`apksigner verify` jalan sebelum upload; tidak ada fallback debug):
    - `ANDROID_KEYSTORE_BASE64`
    - `ANDROID_KEYSTORE_PASSWORD`
    - `ANDROID_KEY_ALIAS`
    - `ANDROID_KEY_PASSWORD`
  - **Judul Rilis:** `Awd Store vX.Y.Z`
  - **Asset Rilis:** `AwdStore-vX.Y.Z.apk`
  - **Catatan Rilis:** `docs/release-notes-vX.Y.Z.md`
- **Versi:** Semantic Versioning (`MAJOR.MINOR.PATCH`). Naikkan
  `versionCode` dan `versionName` di `app/build.gradle.kts`, tambahkan
  file catatan rilis, lalu buat tag `vX.Y.Z` yang sama.

## Keamanan & Privasi
- Tanpa akun, tanpa analitik, tanpa pelacakan. Aplikasi hanya terhubung ke
  GitHub dan homepage resmi aplikasi lewat HTTPS.
- APK yang diunduh diverifikasi terhadap digest SHA-256 GitHub bila
  tersedia, dan package name serta sertifikat penandatangan harus cocok
  dengan katalog dan aplikasi terpasang sebelum pembaruan diserahkan ke
  installer sistem.
- Backup dinonaktifkan (`allowBackup="false"`).

## Kontribusi & Lisensi
- **Penulis & Maintainer:** Agus Wahyu Dupayana ([@putuwahyu29](https://github.com/putuwahyu29))
- **Lisensi:** [Lisensi MIT](LICENSE)
- Kontribusi, laporan bug, dan pull request diterima. Lihat
  [CONTRIBUTING.md](CONTRIBUTING.md). Jangan commit secret, keystore, dan
  APK hasil build.
