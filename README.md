# Ringan Browser (Android)

Browser Android ringan berbasis **GeckoView** (engine Firefox), dengan dukungan **ekstensi** (WebExtensions), tab, dan bisa dijadikan browser default.

## Build lewat GitHub Actions
1. Push ke branch `main` (atau jalankan manual dari tab Actions).
2. Workflow `.github/workflows/android.yml` otomatis: build release → zipalign → tanda tangan dengan **testkey AOSP** → upload APK sebagai artifact.
3. Beri tag `v1.0` (dst.) untuk sekaligus membuat GitHub Release berisi APK.

Testkey (`testkey.pk8` + `testkey.x509.pem`) diunduh saat build dari repo AOSP, jadi tidak perlu menyimpan secret apa pun.

> Testkey AOSP itu **publik**: siapa pun bisa menandatangani APK dengan kunci yang sama. Cocok untuk uji coba dan ROM `test-keys`, tidak untuk Play Store atau distribusi yang perlu jaminan keaslian.

## Build lokal
```bash
gradle assembleRelease
```
APK unsigned ada di `app/build/outputs/apk/release/`. Tanda tangani manual dengan `apksigner sign --key testkey.pk8 --cert testkey.x509.pem`.

## Ekstensi
Menu ⋮ → **Pasang ekstensi**: tempel alamat `.xpi` atau tautan halaman addons.mozilla.org (mis. uBlock Origin), atau pilih file `.xpi` dari penyimpanan. Izin ekstensi ditampilkan sebelum dipasang. Menu **Ekstensi terpasang** untuk menghapus.

Belum ada: popup ikon ekstensi (ekstensi seperti uBlock Origin tetap bekerja di latar belakang), bookmark, riwayat, mode privat.

## Konfigurasi (`gradle.properties`)
- `geckoview.version` — versi engine. Naikkan berkala; engine lama tidak mendapat patch keamanan. Jika API GeckoView berubah di versi baru, `MainActivity.kt` perlu disesuaikan.
- `abis` — ABI yang disertakan (`arm64-v8a` default; tambah `armeabi-v7a,x86_64` bila perlu, APK jadi lebih besar).
