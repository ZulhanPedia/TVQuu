package com.zulhanpedia.tvquu;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

/**
 * Pemeriksa pembaruan otomatis dari GitHub Releases (ZulhanPedia/TVQuu).
 * Jika ada tag/release baru dengan file .apk, menampilkan popup Update dan
 * mengunduh serta memasang pembaruan langsung tanpa menghapus aplikasi lama
 * (selama Release APK ditandatangani dengan keystore tetap di GitHub Secrets).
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
                String notes = release.optString("body", "Peningkatan stabilitas dan daftar saluran terbaru.").trim();
                String currentVersion = BuildConfig.VERSION_NAME;

                String apkUrl = "";
                String apkName = "TVQuu-update.apk";
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "");
                        String lower = name.toLowerCase();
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
                    final String fNotes = notes;
                    final String fUrl = apkUrl;
                    final String fName = apkName;
                    mainHandler.post(() -> {
                        if (activity.isFinishing()) return;
                        showUpdateDialog(activity, currentVersion, fTag, fNotes, fUrl, fName);
                    });
                } else if (!silentIfLatest) {
                    mainHandler.post(() -> Toast.makeText(activity,
                            "TVQuu sudah versi terbaru (v" + currentVersion + ")", Toast.LENGTH_SHORT).show());
                }
            } catch (Exception e) {
                if (!silentIfLatest) {
                    mainHandler.post(() -> Toast.makeText(activity,
                            "Belum ada rilis pembaruan di GitHub (saat ini v" + BuildConfig.VERSION_NAME + ")", Toast.LENGTH_LONG).show());
                }
            }
        });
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

    private static void showUpdateDialog(Activity activity, String currentVer, String newVer, String notes, String apkUrl, String fileName) {
        new AlertDialog.Builder(activity)
                .setTitle("Pembaruan Tersedia: v" + newVer)
                .setMessage("Versi terpasang: v" + currentVer + "\nVersi terbaru: v" + newVer + "\n\nCatatan rilis:\n" + notes)
                .setPositiveButton("Update Sekarang", (d, w) -> downloadAndInstall(activity, apkUrl, fileName))
                .setNegativeButton("Nanti", null)
                .show();
    }

    private static void downloadAndInstall(Activity activity, String apkUrl, String fileName) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "Aktifkan 'Izinkan dari sumber ini' lalu ulangi Update", Toast.LENGTH_LONG).show();
            try {
                Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(perm);
            } catch (Exception ignored) {
            }
            return;
        }

        final ProgressDialog progress = new ProgressDialog(activity);
        progress.setTitle("Mengunduh TVQuu...");
        progress.setMessage("Menyiapkan pembaruan...");
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setMax(100);
        progress.setCancelable(false);
        progress.show();

        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                File dir = new File(activity.getExternalFilesDir(null) != null ? activity.getExternalFilesDir(null) : activity.getCacheDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                File apkFile = new File(dir, fileName.replaceAll("[^a-zA-Z0-9._-]", "_"));

                URL url = new URL(apkUrl);
                conn = (HttpURLConnection) url.openConnection();
                if (conn instanceof HttpsURLConnection && Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
                    try {
                        ((HttpsURLConnection) conn).setSSLSocketFactory(new Tls12SocketFactory());
                    } catch (Exception ignored) {
                    }
                }
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "TVQuu-Updater/1.0");
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new Exception("HTTP " + code);
                }
                int total = conn.getContentLength();
                InputStream in = conn.getInputStream();
                FileOutputStream out = new FileOutputStream(apkFile);
                byte[] buf = new byte[8192];
                int len;
                long downloaded = 0;
                while ((len = in.read(buf)) != -1) {
                    out.write(buf, 0, len);
                    downloaded += len;
                    if (total > 0) {
                        final int pct = (int) ((downloaded * 100L) / total);
                        mainHandler.post(() -> progress.setProgress(pct));
                    }
                }
                out.flush();
                out.close();
                in.close();

                mainHandler.post(() -> {
                    if (!activity.isFinishing() && progress.isShowing()) progress.dismiss();
                    installApkFile(activity, apkFile);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (!activity.isFinishing() && progress.isShowing()) progress.dismiss();
                    Toast.makeText(activity, "Gagal mengunduh update: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            } finally {
                if (conn != null) conn.disconnect();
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
