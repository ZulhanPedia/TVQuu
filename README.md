# TVQuu v3.5 — Pure-Video PiP + Background Play (ala Brave)

Aplikasi streaming TV Indonesia & olahraga + browser YouTube **100% Native Android (Java + ExoPlayer Media3)** — **tanpa login Google & tanpa API Key**.

## Perbaikan v3.5
- **PiP YouTube Murni Video (Fix Tampilan Rusak)**: Saat mengecilkan YouTube ke jendela pojok kanan bawah, seluruh tampilan web (header, tombol *Buka Aplikasi*, panel abu-abu) disembunyikan dan elemen `<video>` diperbesar penuh edge-to-edge dengan rasio video asli.
- **PiP TV Live Pakai `TextureView`**: Mengganti `SurfaceView` bawaan ExoPlayer agar video TV tidak hitam/kosong di jendela PiP (terutama di Xiaomi/HyperOS/MIUI).
- **Background Play ala Brave**: Saat video diputar lalu aplikasi di-minimize atau layar HP dikunci, audio tetap berjalan lewat `MediaPlaybackService` dengan notifikasi tombol **Berhenti**.
- **Popup Update Baru (`dialog_update.xml`)**: Dialog bertema TVQuu, catatan rilis rapi, dan progress bar unduhan inline (`%` + `MB / MB`).

## Update Tanpa Hapus Aplikasi Lama
Pastikan 4 Secret keystore permanen (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) terisi di GitHub Secrets.
