# TVQuu v3.1 — TV Live + Video + AdGuard DNS + Auto-Update (Android 6.0+ & STB)

Aplikasi streaming TV Indonesia & olahraga + pencarian video **100% Native Android (Java + ExoPlayer Media3)** — **tanpa login Google**.

## Fitur Lengkap v3.1
- **DNS AdGuard Internal (`dns.adguard.com`)**: Aktif otomatis di dalam aplikasi via DNS-over-HTTPS (DoH) + fallback DNS sistem. Membantu melewati blokir DNS ISP / STB lama dan memblokir domain iklan/pelacak. Tersedia toggle ON/OFF dan pintasan **DNS Pribadi Android** di tombol **Menu**.
- **217+ Saluran TV Indonesia & Olahraga Bawaan**: Moji, Indosiar, SCTV, RCTI, Kompas TV, Metro TV, tvOne, TVRI Sport, Trans TV, Trans7, dan saluran daerah langsung dibundel di `assets/indonesia_channels.m3u`.
- **TLS 1.2 & Multi-Mirror Auto-Sync**: Mendukung Android 6.0 Marshmallow & STB lama dengan fallback otomatis dan *self-healing*.
- **Mode TV Tabung (CRT) & Resolusi Video**: Otomatis membesar di TV/STB (2 kolom lebar, teks tebal, fokus kuning tebal `#FACC15`) + tombol **`Resolusi`** (`Auto / 1080p / 720p / 480p / 360p / 240p`).
- **Tab `Cari Video`**:
  - **Bebas Iklan** (PeerTube Sepia Search & Internet Archive, tanpa API Key, langsung ExoPlayer).
  - **YouTube Embed Resmi** (`youtube-nocookie.com`, API Key opsional disimpan lokal atau tempel link/ID video langsung).
- **Popup Auto-Update dari GitHub Releases**: Otomatis mengecek `ZulhanPedia/TVQuu/releases/latest` saat aplikasi dibuka, menampilkan popup pembaruan, mengunduh APK release, dan memasangnya.

## Pengaturan Update Tanpa Hapus Aplikasi Lama (WAJIB SEKALI DI GITHUB)
Supaya Android bisa menimpa APK lama **tanpa uninstall**, tandatangani APK Release dengan **1 keystore tetap** di GitHub Secrets:

1. Buat keystore permanen di **Termux** (gunakan **password yang sama** untuk keystore dan key, tanpa spasi/enter ekstra!):
   ```bash
   pkg install openjdk-17 -y
   keytool -genkey -v -keystore ~/tvquu-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias tvquu
   base64 -w 0 ~/tvquu-release.jks > ~/tvquu-b64.txt
   cat ~/tvquu-b64.txt
   ```
2. Buka GitHub: **`https://github.com/ZulhanPedia/TVQuu/settings/secrets/actions`** lalu tambahkan **4 Secret**:
   - `KEYSTORE_BASE64` → isi teks hasil `cat ~/tvquu-b64.txt`
   - `KEYSTORE_PASSWORD` → password keystore Anda (sama dengan `KEY_PASSWORD` untuk format PKCS12 Java 17)
   - `KEY_ALIAS` → `tvquu`
   - `KEY_PASSWORD` → samakan dengan `KEYSTORE_PASSWORD`
3. Untuk merilis pembaruan baru di masa depan:
   - Naikkan `versionCode` dan `versionName` di `app/build.gradle`.
   - Push dengan tag baru: `git tag v3.2.0 && git push origin v3.2.0`.
