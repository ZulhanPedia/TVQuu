# TVQuu v3.3 — TV Live + YouTube Web + Mode Mini (PiP) + Popup Update Baru

Aplikasi streaming TV Indonesia & olahraga + browser YouTube **100% Native Android (Java + ExoPlayer Media3)** — **tanpa login Google & tanpa API Key**.

## Fitur Baru v3.3
- **Tampilan Popup Update Baru (`dialog_update.xml`)**: Dialog kustom bertema navy gelap TVQuu lengkap dengan ikon aplikasi, badge transisi versi (`v3.2.0 → v3.3.0`), catatan rilis yang sudah dirapikan otomatis (tanpa teks mentah markdown/link changelog), serta **progress bar unduhan inline** (`%` dan `MB / MB`) + tombol **Batalkan Unduhan**.
- **Mode Mini / Minimize (Picture-in-Picture)**: Saat memutar **TV Live** maupun **YouTube**, tekan tombol Home / usap ke atas atau tekan tombol **`Mini`** untuk mengecilkan video ke jendela melayang (tersedia di **Android 8.0 ke atas**).

## Fitur Lengkap Lainnya
- **YouTube Langsung (Tanpa Login & Tanpa API Key)**: Mode HP (`m.youtube.com`) & Mode TV/STB (`www.youtube.com/tv`) lengkap dengan tombol **`← TV`**, **`Beranda`**, **`Muat`**, **`Mini`**, **`Mode TV / HP`**, dan video layar penuh.
- **DNS AdGuard Internal (`dns.adguard.com`)**: Aktif otomatis via DNS-over-HTTPS (DoH) + fallback DNS sistem + toggle ON/OFF di tombol **Menu**.
- **217+ Saluran TV Indonesia & Olahraga Bawaan**: Moji, Indosiar, SCTV, RCTI, Kompas TV, Metro TV, tvOne, TVRI Sport, Trans TV, Trans7, dan saluran daerah.
- **TLS 1.2, Mode TV Tabung (CRT) & Resolusi Video**: Mendukung Android 6.0+ & STB lama dengan fallback otomatis dan tombol **`Resolusi`**.
- **Popup Auto-Update dari GitHub Releases**: Mengecek `ZulhanPedia/TVQuu/releases/latest` otomatis saat aplikasi dibuka.

## Pengaturan Update Tanpa Hapus Aplikasi Lama
1. Buat keystore permanen di **Termux** (samakan password keystore dan key):
   ```bash
   pkg install openjdk-17 -y
   keytool -genkey -v -keystore ~/tvquu-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias tvquu
   base64 -w 0 ~/tvquu-release.jks > ~/tvquu-b64.txt
   cat ~/tvquu-b64.txt
   ```
2. Tambahkan 4 Secret di **`https://github.com/ZulhanPedia/TVQuu/settings/secrets/actions`**:
   - `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`tvquu`), `KEY_PASSWORD`
3. Untuk rilis selanjutnya cukup naikkan `versionCode`/`versionName` di `app/build.gradle` lalu push tag baru (contoh: `v3.4.0`). GitHub Actions hanya berjalan **1 kali** per tag.
