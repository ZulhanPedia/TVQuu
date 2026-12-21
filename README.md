# TVQuu v3.0 — TV Live + Video + Auto-Update (Android 6.0+ & STB)

Aplikasi streaming TV Indonesia & olahraga + pencarian video **100% Native Android (Java + ExoPlayer Media3)** — **tanpa login Google**.

## Fitur Lengkap v3.0
- **217+ Saluran TV Indonesia & Olahraga Bawaan**: Moji, Indosiar, SCTV, RCTI, Kompas TV, Metro TV, tvOne, TVRI Sport, Trans TV, Trans7, dan saluran daerah langsung dibundel di `assets/indonesia_channels.m3u`.
- **TLS 1.2 & Multi-Mirror Auto-Sync**: Mendukung Android 6.0 Marshmallow & STB lama dengan fallback otomatis dan *self-healing* (link aktif otomatis naik ke urutan 1).
- **Mode TV Tabung (CRT) & Resolusi Video**: Otomatis membesar di TV/STB (2 kolom lebar, teks tebal, fokus kuning tebal `#FACC15`) + tombol **`Resolusi`** (`Auto / 1080p / 720p / 480p / 360p / 240p`).
- **Tab `Cari Video`**:
  - **Bebas Iklan** (PeerTube Sepia Search & Internet Archive, tanpa API Key, langsung ExoPlayer).
  - **YouTube Embed Resmi** (`youtube-nocookie.com`, API Key opsional disimpan lokal atau tempel link/ID video langsung).
- **Popup Auto-Update dari GitHub Releases**: Otomatis mengecek `ZulhanPedia/TVQuu/releases/latest` saat aplikasi dibuka, menampilkan popup pembaruan, mengunduh APK, dan memasangnya.

## Pengaturan Update Tanpa Hapus Aplikasi Lama (WAJIB SEKALI DI GITHUB)
Supaya Android bisa menimpa APK lama **tanpa uninstall** (semua favorit, playlist M3U, resolusi, & API key tetap tersimpan), tandatangani APK Release dengan **1 keystore tetap** di GitHub Secrets:

1. Buat keystore permanen di **Termux** (simpan baik-baik password-nya!):
   ```bash
   pkg install openjdk-17 -y
   keytool -genkey -v -keystore ~/tvquu-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias tvquu
   base64 -w 0 ~/tvquu-release.jks > ~/tvquu-b64.txt
   cat ~/tvquu-b64.txt
   ```
2. Buka GitHub: **`https://github.com/ZulhanPedia/TVQuu/settings/secrets/actions`** lalu tambahkan **4 Secret** ini:
   - `KEYSTORE_BASE64` → isi teks hasil `cat ~/tvquu-b64.txt`
   - `KEYSTORE_PASSWORD` → password keystore Anda
   - `KEY_ALIAS` → `tvquu`
   - `KEY_PASSWORD` → password key Anda
3. Untuk merilis pembaruan baru di masa depan:
   - Naikkan `versionCode` dan `versionName` di `app/build.gradle` (contoh: `versionCode 5`, `versionName "3.1.0"`).
   - Push dengan tag baru: `git tag v3.1.0 && git push origin v3.1.0`.
   - GitHub Actions otomatis membuat **Release `v3.1.0`** lengkap dengan APK tertandatangani — dan HP/STB pengguna akan otomatis memunculkan **popup Update**!
