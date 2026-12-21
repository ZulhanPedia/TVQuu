package com.zulhanpedia.tvquu;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Pemuat logo saluran TV ringan dengan cache memori (LruCache),
 * header khusus Wikimedia/Imgur, cooldown retry, dan fallback OkHttp langsung.
 */
public class LogoLoader {
    private static final int MAX_CACHE_KB = 12 * 1024;
    private static final long RETRY_COOLDOWN_MS = 45000L;
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(MAX_CACHE_KB) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };
    private static final Map<String, Long> FAILED_AT = new ConcurrentHashMap<>();
    private static final ExecutorService EXEC = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile OkHttpClient FALLBACK_CLIENT;

    private static OkHttpClient getFallbackClient() {
        if (FALLBACK_CLIENT == null) {
            FALLBACK_CLIENT = new OkHttpClient.Builder()
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(12, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .retryOnConnectionFailure(true)
                    .build();
        }
        return FALLBACK_CLIENT;
    }

    private static boolean isUnsupportedSvg(String url) {
        String lower = url.toLowerCase(Locale.US);
        int q = lower.indexOf('?');
        String path = q >= 0 ? lower.substring(0, q) : lower;
        return path.endsWith(".svg") || path.contains(".svg/revision/");
    }

    private static boolean isRecentlyFailed(String url) {
        Long ts = FAILED_AT.get(url);
        if (ts == null) return false;
        if (System.currentTimeMillis() - ts > RETRY_COOLDOWN_MS) {
            FAILED_AT.remove(url);
            return false;
        }
        return true;
    }

    public static void load(final String url, final ImageView imgView, final TextView fallbackView) {
        if (url == null || url.trim().isEmpty()) {
            showFallback(imgView, fallbackView);
            return;
        }
        final String trimmed = url.trim();
        if (isUnsupportedSvg(trimmed) || isRecentlyFailed(trimmed)) {
            showFallback(imgView, fallbackView);
            return;
        }
        Bitmap cached = CACHE.get(trimmed);
        if (cached != null && !cached.isRecycled()) {
            imgView.setTag(trimmed);
            imgView.setImageBitmap(cached);
            imgView.setVisibility(View.VISIBLE);
            fallbackView.setVisibility(View.GONE);
            return;
        }

        imgView.setTag(trimmed);
        imgView.setImageBitmap(null);
        imgView.setVisibility(View.GONE);
        fallbackView.setVisibility(View.VISIBLE);

        EXEC.execute(() -> {
            byte[] bytes = fetchLogoBytes(trimmed, true);
            if (bytes == null) {
                bytes = fetchLogoBytes(trimmed, false);
            }
            if (bytes == null || bytes.length == 0 || bytes.length > 2000000) {
                FAILED_AT.put(trimmed, System.currentTimeMillis());
                return;
            }
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    FAILED_AT.put(trimmed, System.currentTimeMillis());
                    return;
                }
                int sample = 1;
                while ((bounds.outWidth / sample) > 320 || (bounds.outHeight / sample) > 320) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (bmp == null) {
                    FAILED_AT.put(trimmed, System.currentTimeMillis());
                    return;
                }
                FAILED_AT.remove(trimmed);
                CACHE.put(trimmed, bmp);
                MAIN.post(() -> {
                    Object tag = imgView.getTag();
                    if (trimmed.equals(tag)) {
                        imgView.setImageBitmap(bmp);
                        imgView.setVisibility(View.VISIBLE);
                        fallbackView.setVisibility(View.GONE);
                    }
                });
            } catch (Throwable e) {
                FAILED_AT.put(trimmed, System.currentTimeMillis());
            }
        });
    }

    private static byte[] fetchLogoBytes(String url, boolean useAdGuard) {
        Response resp = null;
        try {
            String lower = url.toLowerCase(Locale.US);
            String ua = lower.contains("wikimedia.org")
                    ? "TVQuu/3.7 (https://github.com/ZulhanPedia/TVQuu) okhttp/4.12"
                    : "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
            Request req = new Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .header("Accept", "image/png,image/jpeg,image/webp,image/*;q=0.8")
                    .build();
            OkHttpClient client = useAdGuard ? AdGuardDns.getClient() : getFallbackClient();
            resp = client.newCall(req).execute();
            if (!resp.isSuccessful() || resp.body() == null) {
                return null;
            }
            ResponseBody body = resp.body();
            return body.bytes();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (resp != null) resp.close();
        }
    }

    private static void showFallback(ImageView imgView, TextView fallbackView) {
        imgView.setTag(null);
        imgView.setImageBitmap(null);
        imgView.setVisibility(View.GONE);
        fallbackView.setVisibility(View.VISIBLE);
    }
}
