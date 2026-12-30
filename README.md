# Awd Store

Toko aplikasi Android untuk aplikasi buatan
[I Putu Agus Wahyu Dupayana](https://github.com/putuwahyu29).
Daftar aplikasi, pembaruan, unduhan, pemasangan, dan penghapusan
dikelola langsung di dalam aplikasi.

Kotlin, Jetpack Compose, Material 3. Package `com.awd.store`,
minSdk 26, targetSdk 35.

## Fitur

- Katalog dinamis dari `catalog.json` di repo ini. Tambah, ubah, atau
  hapus aplikasi cukup mengedit file tersebut, tanpa build ulang.
- Deskripsi Indonesia dan Inggris mengikuti bahasa yang dipilih.
- Homepage dan tangkapan layar versi Android tiap aplikasi.
- Cek pembaruan dari GitHub Releases, termasuk total unduhan semua versi.
- Unduh, pasang, perbarui (satu per satu atau semua), buka, dan hapus
  aplikasi lewat dialog sistem Android.
- Tema Sistem, Terang, dan Gelap. Tampilan responsif untuk HP dan tablet.
- Verifikasi checksum SHA-256, package name, dan sertifikat APK sebelum
  pemasangan.

Katalog bawaan aplikasi hanya berisi Awd Store. Aplikasi lain dimuat
dari `catalog.json`; hasil terakhir disimpan sebagai cache untuk
pemakaian offline.

## catalog.json

Setiap entri berisi `name`, `repo`, `package`, `category`,
`categoryEn`, `tagline`, `taglineEn`, `description`, `descriptionEn`,
`accent`, `homepage`, dan `screenshots` (URL HTTPS tangkapan layar
versi Android dari homepage resmi aplikasi).

## Izin

- `INTERNET` — katalog, cek rilis, tangkapan layar, dan unduh APK.
- `REQUEST_INSTALL_PACKAGES` — pasang dan perbarui aplikasi.
- `REQUEST_DELETE_PACKAGES` — hapus aplikasi.

Pemasangan dan penghapusan selalu melalui dialog sistem. Play Protect
mungkin memberi peringatan untuk APK dari luar Play Store; itu normal
untuk distribusi langsung dari GitHub.

## Build dan rilis

```bash
./gradlew assembleRelease
```

Signing release memakai environment variable `ANDROID_KEYSTORE_PATH`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, dan
`ANDROID_KEY_PASSWORD`. Tanpa secret tersebut, APK ditandatangani kunci
debug untuk pengujian.

Rilis: naikkan `versionName` dan `versionCode`, lalu buat tag
`v<versionName>`. GitHub Actions menerbitkan
`AwdStore-v<versionName>.apk` sebagai GitHub Release.
