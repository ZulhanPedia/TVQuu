# TVQuu v3.7 — Fix PiP Macet/Zoom + Logo Asli + Moji HD

## Pembaruan v3.7
- **Fix PiP Patah-Patah/Macet & Full Zoom**: Mengembalikan `surface_view` pada ExoPlayer untuk rendering HWC 60fps mulus di PiP, menambahkan `RESIZE_MODE_FIT` & `setSourceRectHint`, mereset viewport YouTube ke `device-width` dengan CSS `100%` + `object-fit: contain` (tanpa `100vw` zoom & tanpa MutationObserver storm), serta `resumeTimers()` di PiP.
- **Logo Saluran Muncul Lengkap (Indosiar, Moji, SCTV, Trans TV, dll)**: Menyertakan `tvg-logo` ke dalam `assets/indonesia_channels.m3u`, auto-sync saat logo kosong, cooldown retry + header Wikimedia/Imgur + fallback OkHttp langsung.
- **Fix Moji Mengulang**: Mengutamakan playlist adaptif HD 720p50 (`index.m3u8` & `02.m3u8`) di depan `01.m3u8`, header anti-cache (`no-cache`), dan pemulihan otomatis `ERROR_CODE_BEHIND_LIVE_WINDOW`.
