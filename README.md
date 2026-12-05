# Ringan Browser (Android)

Browser Android super ringan berbasis **WebView** bawaan sistem (tanpa engine tambahan), dengan tab, bilah alamat, dan **pengambil cookie** per situs.

## Fitur cookie (menu ⋮)
Untuk halaman yang sedang terbuka (termasuk cookie HttpOnly):
- **Salin cookie (header)** — `a=1; b=2`, siap ditempel ke header `Cookie`.
- **Simpan cookies.txt (Netscape)** — dibaca `curl -b`, `yt-dlp --cookies`, dll.
- **Simpan / Salin cookie JSON** — array JSON gaya Cookie-Editor / EditThisCookie (`name`, `value`, `domain`, `path`, `secure`, `expirationDate`, …).
- **Hapus semua cookie**.

Contoh JSON:
```json
[
  {
    "name": "sessionid",
    "value": "abc123",
    "domain": ".example.com",
    "hostOnly": false,
    "path": "/",
    "secure": true,
    "session": false,
    "expirationDate": 2147483647
  }
]
```

Catatan: Android hanya memberi pasangan `nama=nilai`, jadi path, kedaluwarsa, HttpOnly, dan SameSite tidak diketahui dan diisi nilai standar. Cookie = sesi login Anda; jangan dibagikan ke orang lain.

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
