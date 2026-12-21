# TVQuu v3.2 — TV Live + YouTube Web + AdGuard DNS + Auto-Update (Android 6.0+ & STB)

Aplikasi streaming TV Indonesia & olahraga + browser YouTube **100% Native Android (Java + ExoPlayer Media3)** — **tanpa login Google & tanpa API Key**.

## Fitur Lengkap v3.2
- **YouTube Langsung (Tanpa Login & Tanpa API Key)**: Tombol **YouTube** langsung membuka `m.youtube.com` (Mode HP) atau `www.youtube.com/tv` (Mode TV/STB), dilengkapi tombol **`← TV`**, **`Beranda`**, **`Muat`**, **`Mode TV / HP`**, dan video layar penuh.
- **DNS AdGuard Internal (`dns.adguard.com`)**: Aktif otomatis di dalam aplikasi via DNS-over-HTTPS (DoH) + fallback DNS sistem. Membantu melewati blokir DNS ISP / STB lama dan memblokir domain iklan/pelacak pihak ketiga. Tersedia toggle ON/OFF dan pintasan **DNS Pribadi Android** di tombol **Menu**.
- **217+ Saluran TV Indonesia & Olahraga Bawaan**: Moji, Indosiar, SCTV, RCTI, Kompas TV, Metro TV, tvOne, TVRI Sport, Trans TV, Trans7, dan saluran daerah langsung dibundel di `assets/indonesia_channels.m3u`.
- **TLS 1.2 & Multi-Mirror Auto-Sync**: Mendukung Android 6.0 Marshmallow & STB lama dengan fallback otomatis dan *self-healing*.
- **Mode TV Tabung (CRT) & Resolusi Video**: Otomatis membesar di TV/STB (2 kolom lebar, teks tebal, fokus kuning tebal `#FACC15`) + tombol **`Resolusi`** (`Auto / 1080p / 720p / 480p / 360p / 240p`).
- **Popup Auto-Update dari GitHub Releases**: Otomatis mengecek `ZulhanPedia/TVQuu/releases/latest` saat aplikasi dibuka, menampilkan popup pembaruan, mengunduh APK release, dan memasangnya.

## Pengaturan Update Tanpa Hapus Aplikasi Lama
1. Buat keystore permanen di **Termux** (gunakan password yang sama untuk keystore dan key):
   ```bash
   pkg install openjdk-17 -y
   keytool -genkey -v -keystore ~/tvquu-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias tvquu
   base64 -w 0 ~/tvquu-release.jks > ~/tvquu-b64.txt
   cat ~/tvquu-b64.txt
   ```
2. Tambahkan 4 Secret di **`https://github.com/ZulhanPedia/TVQuu/settings/secrets/actions`**:
   - `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`tvquu`), `KEY_PASSWORD`
3. Untuk rilis selanjutnya cukup naikkan `versionCode`/`versionName` di `app/build.gradle` lalu push tag baru (contoh: `v3.3.0`). GitHub Actions hanya berjalan **1 kali** per tag.
