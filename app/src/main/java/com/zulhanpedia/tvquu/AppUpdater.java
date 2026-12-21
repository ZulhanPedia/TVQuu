package com.zulhanpedia.tvquu;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Pemeriksa pembaruan otomatis dari GitHub Releases (ZulhanPedia/TVQuu).
 * Menampilkan dialog update kustom bertema TVQuu dengan catatan rilis rapi,
 * progress bar unduhan inline (persen + MB), dan instalasi APK otomatis
 * tanpa menghapus aplikasi lama.
 */
public class AppUpdater {
    private static final String LATEST_RELEASE_API = "https://api.github.com/repos/ZulhanPedia/TVQuu/releases/latest";
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static void checkForUpdate(final Activity activity, final boolean silentIfLatest) {
        executor.execute(() -> {
            try {
                String json = ChannelRepository.fetchUrl(LATEST_RELEASE_API);
                JSONObject release = new JSONObject(json);
                String tag = release.optString("tag_name", "").replaceFirst("^[vV]", "").trim();
                String rawNotes = release.optString("body", "").trim();
                String currentVersion = BuildConfig.VERSION_NAME;

                String apkUrl = "";
                String apkName = "TVQuu-update.apk";
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "");
                        String lower = name.toLowerCase(Locale.US);
                        if (lower.endsWith(".apk")) {
                            if (lower.contains("release")) {
                                apkUrl = a.optString("browser_download_url", "");
                                apkName = name;
                                break;
                            } else if (apkUrl.isEmpty()) {
                                apkUrl = a.optString("browser_download_url", "");
                                apkName = name;
                            }
                        }
                    }
                }

                if (!tag.isEmpty() && !apkUrl.isEmpty() && isNewerVersion(tag, currentVersion)) {
                    final String fTag = tag;
                    final String fNotes = cleanReleaseNotes(rawNotes);
                    final String fUrl = apkUrl;
                    final String fName = apkName;
                    mainHandler.post(() -> {
                        if (!isActivityAlive(activity)) return;
                        showUpdateDialog(activity, currentVersion, fTag, fNotes, fUrl, fName);
                    });
                } else if (!silentIfLatest) {
                    mainHandler.post(() -> {
                        if (!isActivityAlive(activity)) return;
                        Toast.makeText(activity,
                                "TVQuu sudah versi terbaru (v" + currentVersion + ")", Toast.LENGTH_SHORT).show();
                    });
                }
            } catch (Exception e) {
                if (!silentIfLatest) {
                    mainHandler.post(() -> {
                        if (!isActivityAlive(activity)) return;
                        Toast.makeText(activity,
                                "Belum ada rilis pembaruan di GitHub (saat ini v" + BuildConfig.VERSION_NAME + ")", Toast.LENGTH_LONG).show();
                    });
                }
            }
        });
    }

    private static boolean isActivityAlive(Activity activity) {
        if (activity == null || activity.isFinishing()) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && activity.isDestroyed()) {
            return false;
        }
        return true;
    }

    private static String cleanReleaseNotes(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "• Peningkatan performa & stabilitas siaran TV Live\n• Penyempurnaan tampilan dan dukungan perangkat terbaru";
        }
        String[] lines = raw.replace("\r", "").split("\n");
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            String lower = t.toLowerCase(Locale.US);
            if (lower.startsWith("**full changelog**") || lower.startsWith("full changelog")) {
                continue;
            }
            if (t.matches("^https?://\\S+$")) {
                continue;
            }
            // Rapikan markdown sederhana agar enak dibaca di HP maupun TV tabung
            t = t.replaceAll("^#{1,6}\\s*", "");
            t = t.replace("**", "").replace("__", "").replace("`", "");
            t = t.replaceAll("\\s*https?://\\S+", "").trim();
            if (t.isEmpty()) continue;
            if (t.startsWith("- ") || t.startsWith("* ")) {
                t = "• " + t.substring(2).trim();
            } else if (!t.startsWith("• ")) {
                t = "• " + t;
            }
            if (sb.length() > 0) sb.append("\n");
            sb.append(t);
        }
        String cleaned = sb.toString().trim();
        if (cleaned.isEmpty()) {
            return "• Pembaruan fitur & perbaikan bug terbaru dari GitHub\n• Data dan saluran favorit tetap aman tersimpan";
        }
        return cleaned;
    }

    private static boolean isNewerVersion(String remote, String local) {
        String[] rParts = remote.split("[^0-9]+");
        String[] lParts = local.split("[^0-9]+");
        int max = Math.max(rParts.length, lParts.length);
        for (int i = 0; i < max; i++) {
            int rv = (i < rParts.length && !rParts[i].isEmpty()) ? safeParseInt(rParts[i]) : 0;
            int lv = (i < lParts.length && !lParts[i].isEmpty()) ? safeParseInt(lParts[i]) : 0;
            if (rv > lv) return true;
            if (rv < lv) return false;
        }
        return false;
    }

    private static int safeParseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }

    private static int dpToPx(Activity activity, int dp) {
        return Math.round(dp * activity.getResources().getDisplayMetrics().density);
    }

    private static String formatMb(long bytes) {
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static void showUpdateDialog(Activity activity, String currentVer, String newVer, String notes, String apkUrl, String fileName) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_update, null);
        dialog.setContentView(view);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int maxWidth = dpToPx(activity, 460);
            int width = Math.min(dm.widthPixels - dpToPx(activity, 32), maxWidth);
            win.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        }

        final TextView txtTitle = view.findViewById(R.id.txtUpdateTitle);
        final TextView txtSubtitle = view.findViewById(R.id.txtUpdateSubtitle);
        final TextView txtTransition = view.findViewById(R.id.txtVersionTransition);
        final TextView txtNotes = view.findViewById(R.id.txtReleaseNotes);
        final LinearLayout progressSection = view.findViewById(R.id.updateProgressSection);
        final ProgressBar progressBar = view.findViewById(R.id.updateProgressBar);
        final TextView txtProgressStatus = view.findViewById(R.id.txtProgressStatus);
        final TextView txtProgressPercent = view.findViewById(R.id.txtProgressPercent);
        final TextView txtProgressBytes = view.findViewById(R.id.txtProgressBytes);
        final LinearLayout actionsRow = view.findViewById(R.id.updateActionsRow);
        final LinearLayout cancelRow = view.findViewById(R.id.updateCancelRow);
        final Button btnLater = view.findViewById(R.id.btnUpdateLater);
        final Button btnNow = view.findViewById(R.id.btnUpdateNow);
        final Button btnCancel = view.findViewById(R.id.btnUpdateCancel);

        txtTitle.setText("Pembaruan Tersedia");
        txtSubtitle.setText("Versi baru siap dipasang tanpa menghapus app lama");
        txtTransition.setText("v" + currentVer + "  →  v" + newVer);
        txtNotes.setText(notes);

        final boolean[] cancelled = new boolean[]{false};

        btnLater.setOnClickListener(v -> dialog.dismiss());
        btnCancel.setOnClickListener(v -> {
            cancelled[0] = true;
            dialog.dismiss();
            Toast.makeText(activity, "Unduhan pembaruan dibatalkan", Toast.LENGTH_SHORT).show();
        });

        btnNow.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.getPackageManager().canRequestPackageInstalls()) {
                Toast.makeText(activity, "Aktifkan 'Izinkan dari sumber ini' lalu tekan Update lagi", Toast.LENGTH_LONG).show();
                try {
                    Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.getPackageName()));
                    activity.startActivity(perm);
                } catch (Exception ignored) {
                }
                return;
            }

            cancelled[0] = false;
            dialog.setCancelable(false);
            dialog.setCanceledOnTouchOutside(false);
            txtTitle.setText("Mengunduh TVQuu v" + newVer);
            txtSubtitle.setText("Jangan tutup aplikasi selama proses unduhan");
            actionsRow.setVisibility(View.GONE);
            progressSection.setVisibility(View.VISIBLE);
            cancelRow.setVisibility(View.VISIBLE);
            progressBar.setIndeterminate(true);
            txtProgressStatus.setText("Menghubungkan ke server...");
            txtProgressPercent.setText("0%");
            txtProgressBytes.setText("Menyiapkan file APK...");
            btnCancel.requestFocus();

            startInlineDownload(activity, dialog, apkUrl, fileName, cancelled,
                    progressBar, txtProgressStatus, txtProgressPercent, txtProgressBytes,
                    txtTitle, txtSubtitle, actionsRow, cancelRow, progressSection, btnNow);
        });

        dialog.show();
        btnNow.requestFocus();
    }

    private static void startInlineDownload(
            final Activity activity,
            final Dialog dialog,
            final String apkUrl,
            final String fileName,
            final boolean[] cancelled,
            final ProgressBar progressBar,
            final TextView txtProgressStatus,
            final TextView txtProgressPercent,
            final TextView txtProgressBytes,
            final TextView txtTitle,
            final TextView txtSubtitle,
            final LinearLayout actionsRow,
            final LinearLayout cancelRow,
            final LinearLayout progressSection,
            final Button btnNow) {

        executor.execute(() -> {
            Response response = null;
            File apkFile = null;
            try {
                File dir = new File(activity.getExternalFilesDir(null) != null ? activity.getExternalFilesDir(null) : activity.getCacheDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                apkFile = new File(dir, fileName.replaceAll("[^a-zA-Z0-9._-]", "_"));

                Request request = new Request.Builder()
                        .url(apkUrl)
                        .header("User-Agent", "TVQuu-Updater/2.0")
                        .build();
                response = AdGuardDns.getClient().newCall(request).execute();
                if (!response.isSuccessful() || response.body() == null) {
                    throw new Exception("HTTP " + response.code());
                }

                ResponseBody body = response.body();
                final long total = body.contentLength();
                InputStream in = body.byteStream();
                FileOutputStream out = new FileOutputStream(apkFile);

                mainHandler.post(() -> {
                    if (!isActivityAlive(activity) || !dialog.isShowing()) return;
                    progressBar.setIndeterminate(total <= 0);
                    txtProgressStatus.setText("Mengunduh pembaruan...");
                });

                byte[] buf = new byte[8192];
                int len;
                long downloaded = 0;
                long lastUiUpdate = 0;
                while ((len = in.read(buf)) != -1) {
                    if (cancelled[0]) {
                        out.close();
                        in.close();
                        if (apkFile.exists()) apkFile.delete();
                        return;
                    }
                    out.write(buf, 0, len);
                    downloaded += len;
                    long now = System.currentTimeMillis();
                    if (now - lastUiUpdate >= 90 || (total > 0 && downloaded >= total)) {
                        lastUiUpdate = now;
                        final long d = downloaded;
                        final int pct = total > 0 ? (int) Math.min(100L, (d * 100L) / total) : 0;
                        mainHandler.post(() -> {
                            if (!isActivityAlive(activity) || !dialog.isShowing()) return;
                            if (total > 0) {
                                progressBar.setProgress(pct);
                                txtProgressPercent.setText(pct + "%");
                                txtProgressBytes.setText(formatMb(d) + " / " + formatMb(total));
                            } else {
                                txtProgressPercent.setText("...");
                                txtProgressBytes.setText(formatMb(d) + " terunduh");
                            }
                        });
                    }
                }
                out.flush();
                out.close();
                in.close();

                if (cancelled[0]) {
                    if (apkFile.exists()) apkFile.delete();
                    return;
                }

                final File readyFile = apkFile;
                mainHandler.post(() -> {
                    if (!isActivityAlive(activity)) return;
                    if (dialog.isShowing()) dialog.dismiss();
                    installApkFile(activity, readyFile);
                });
            } catch (Exception e) {
                if (cancelled[0]) return;
                if (apkFile != null && apkFile.exists()) apkFile.delete();
                final String errMsg = e.getMessage() != null ? e.getMessage() : "Koneksi terputus";
                mainHandler.post(() -> {
                    if (!isActivityAlive(activity)) return;
                    if (dialog.isShowing()) {
                        dialog.setCancelable(true);
                        dialog.setCanceledOnTouchOutside(true);
                        txtTitle.setText("Unduhan Gagal");
                        txtSubtitle.setText(errMsg);
                        progressSection.setVisibility(View.GONE);
                        cancelRow.setVisibility(View.GONE);
                        actionsRow.setVisibility(View.VISIBLE);
                        btnNow.setText("Coba Lagi");
                        btnNow.requestFocus();
                    }
                    Toast.makeText(activity, "Gagal mengunduh update: " + errMsg, Toast.LENGTH_LONG).show();
                });
            } finally {
                if (response != null) response.close();
            }
        });
    }

    private static void installApkFile(Activity activity, File apkFile) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            Uri uri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", apkFile);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                uri = Uri.fromFile(apkFile);
            }
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, "Tidak dapat membuka pemasang APK: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
