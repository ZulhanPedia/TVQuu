# TVQuu v3.4 — TV Live + YouTube Background Play (ala Brave) + Mode Mini (PiP)

Aplikasi streaming TV Indonesia & olahraga + browser YouTube **100% Native Android (Java + ExoPlayer Media3)** — **tanpa login Google & tanpa API Key**.

## Fitur Baru v3.4
- **Background Playback ala Brave (Minimize & Layar Mati)**:
  - `BackgroundWebView` mengabaikan status tersembunyi (`GONE/INVISIBLE`).
  - Injeksi JS anti-`visibilitychange` agar YouTube tidak mem-pause video sendiri saat keluar aplikasi.
  - `MediaPlaybackService` (Foreground Service `mediaPlayback` + `WakeLock`) menjaga suara/video **YouTube** dan **TV Live** tetap hidup saat pindah aplikasi atau layar HP dikunci, lengkap dengan notifikasi tombol **Berhenti**.
- **Tampilan Popup Update Baru (`dialog_update.xml`)**: Dialog kustom bertema navy gelap TVQuu dengan ikon aplikasi, badge transisi versi, catatan rilis rapi, dan progress bar unduhan inline (`%` + `MB / MB`). *(Catatan: popup baru tampil setelah APK v3.4.0 terpasang; jika HP masih menjalankan v3.2.0, popup yang muncul masih milik v3.2.0.)*
- **Mode Mini / PiP**: Tekan tombol Home / usap ke atas atau tombol **`Mini`** untuk jendela melayang (Android 8.0+).

## Pengaturan Update Tanpa Hapus Aplikasi Lama
1. Pastikan 4 Secret keystore permanen sudah terisi di **`https://github.com/ZulhanPedia/TVQuu/settings/secrets/actions`**:
   - `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`tvquu`), `KEY_PASSWORD`
2. Setiap rilis baru cukup naikkan `versionCode`/`versionName` di `app/build.gradle` lalu push tag baru (contoh: `v3.5.0`). GitHub Actions berjalan **1 kali** per tag.
