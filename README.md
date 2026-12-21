# TVQuu v3.6 — Preview UI + Logo Saluran + Fix Minimize/PiP

## Pembaruan v3.6
- **Tampilan Identik Web Preview**: Tema obsidian gelap (`#090C11`), kartu gradien dengan **logo saluran asli** (`LogoLoader` + cache LRU), tombol **Import M3U** merah crimson (`#E11D48`), tombol **Update Link** penuh, chip kategori aktif putih, dan navigasi bawah (**Beranda / Saluran / Olahraga / YouTube / M3U**).
- **Perbaikan Error Minimize & PiP**: Ikon notifikasi monokrom aman untuk HyperOS/Android 12–15, pemeriksaan `AppOpsManager` sebelum masuk PiP, penghapusan `LAYER_TYPE_HARDWARE` pada WebView, tidak lagi memanggil `startForegroundService` dari `onStop()`, serta penutupan bersih saat jendela PiP di-tutup (`X`).
