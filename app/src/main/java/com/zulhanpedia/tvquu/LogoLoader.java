package com.zulhanpedia.tvquu;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Pemuat logo saluran TV ringan dengan cache memori (LruCache) agar tampilan
 * kartu TVQuu identik dengan preview (logo Indosiar, Moji, SCTV, Trans TV, dll).
 */
public class LogoLoader {
    private static final int MAX_CACHE_KB = 8 * 1024;
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(MAX_CACHE_KB) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };
    private static final Set<String> FAILED_URLS = Collections.synchronizedSet(new HashSet<>());
    private static final ExecutorService EXEC = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static void load(final String url, final ImageView imgView, final TextView fallbackView) {
        if (url == null || url.trim().isEmpty() || FAILED_URLS.contains(url)) {
            imgView.setTag(null);
            imgView.setImageBitmap(null);
            imgView.setVisibility(View.GONE);
            fallbackView.setVisibility(View.VISIBLE);
            return;
        }
        final String trimmed = url.trim();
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
            Response resp = null;
            try {
                Request req = new Request.Builder()
                        .url(trimmed)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/124.0.0.0 Mobile Safari/537.36")
                        .build();
                resp = AdGuardDns.getClient().newCall(req).execute();
                if (!resp.isSuccessful() || resp.body() == null) {
                    FAILED_URLS.add(trimmed);
                    return;
                }
                ResponseBody body = resp.body();
                byte[] bytes = body.bytes();
                if (bytes == null || bytes.length == 0 || bytes.length > 1500000) {
                    FAILED_URLS.add(trimmed);
                    return;
                }
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                int sample = 1;
                while ((bounds.outWidth / sample) > 256 || (bounds.outHeight / sample) > 256) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                final Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (bmp == null) {
                    FAILED_URLS.add(trimmed);
                    return;
                }
                CACHE.put(trimmed, bmp);
                MAIN.post(() -> {
                    Object tag = imgView.getTag();
                    if (trimmed.equals(tag)) {
                        imgView.setImageBitmap(bmp);
                        imgView.setVisibility(View.VISIBLE);
                        fallbackView.setVisibility(View.GONE);
                    }
                });
            } catch (Exception e) {
                FAILED_URLS.add(trimmed);
            } finally {
                if (resp != null) resp.close();
            }
        });
    }
}
