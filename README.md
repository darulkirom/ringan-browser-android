# Ringan Browser (Android)

Browser Android super ringan berbasis **WebView** bawaan sistem (tanpa engine tambahan), dengan tab, bilah alamat, dan **pengambil cookie** per situs.

## Fitur cookie (menu ⋮)
- **Salin cookie situs ini** — menyalin header `Cookie` (`a=1; b=2`) untuk halaman yang sedang terbuka, termasuk cookie HttpOnly.
- **Simpan cookies.txt (Netscape)** — menyimpan format yang dibaca `curl -b`, `yt-dlp --cookies`, dll.
- **Hapus semua cookie**.

Catatan: Android hanya memberi pasangan `nama=nilai`, jadi path, kedaluwarsa, dan flag lain di `cookies.txt` diisi nilai standar. Cookie = sesi login Anda; jangan dibagikan ke orang lain.

## Build lewat GitHub Actions
1. Push ke branch `main` (atau jalankan manual dari tab Actions).
2. Workflow `.github/workflows/android.yml`: build release → zipalign → tanda tangan **testkey AOSP** → upload APK sebagai artifact.
3. Beri tag `v1.0` (dst.) untuk sekaligus membuat GitHub Release berisi APK.

Testkey diunduh saat build dari repo AOSP, jadi tidak perlu secret.

> Testkey AOSP itu **publik**: siapa pun bisa menandatangani APK dengan kunci yang sama. Cocok untuk uji coba / ROM `test-keys`, bukan untuk Play Store.

## Build lokal
```bash
gradle assembleRelease
```
