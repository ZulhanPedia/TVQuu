package com.zulhanpedia.tvquu;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Resolver DNS-over-HTTPS (DoH) internal memakai AdGuard DNS (dns.adguard.com).
 * - Aktif otomatis di dalam TVQuu (tanpa root/ADB/VPN) untuk semua request HTTP/HTTPS,
 *   daftar saluran M3U, pencarian video, update GitHub, dan pemutar ExoPlayer.
 * - Membantu melewati pemblokiran DNS ISP / DNS STB lama yang sering error.
 * - Memblokir domain iklan/pelacak yang mengembalikan 0.0.0.0 dari AdGuard DNS.
 * - Fallback otomatis ke DNS sistem jika DoH tidak dapat dijangkau.
 *
 * Catatan: tidak dapat mengubah pengaturan DNS Pribadi sistem Android secara paksa
 * tanpa izin khusus/ADB, sehingga tersedia tombol pintasan ke Pengaturan Jaringan Android.
 */
public class AdGuardDns {
    public static final String PRIVATE_DNS_HOST = "dns.adguard.com";
    private static final String PREF_NAME = "tvquu_dns_v1";
    private static final String KEY_ENABLED = "adguard_dns_enabled";

    private static final String[] DOH_ENDPOINTS = {
            "https://dns.adguard.com/resolve",
            "https://dns.adguard-dns.com/resolve"
    };

    private static final String[] BLOCKED_WEB_HOSTS = {
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "pagead2.googlesyndication.com",
            "google-analytics.com",
            "googletagmanager.com",
            "adnxs.com",
            "popads.net",
            "propellerads.com",
            "taboola.com",
            "outbrain.com"
    };

    private static final int MAX_CACHE_SIZE = 500;
    private static final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    private static volatile boolean enabled = true;
    private static volatile OkHttpClient bootstrapClient;
    private static volatile OkHttpClient appClient;

    private static class CacheEntry {
        final List<InetAddress> addresses;
        final boolean blocked;
        final long expiresAtMs;

        CacheEntry(List<InetAddress> addresses, boolean blocked, long expiresAtMs) {
            this.addresses = addresses;
            this.blocked = blocked;
            this.expiresAtMs = expiresAtMs;
        }
    }

    public static void init(Context ctx) {
        if (ctx != null) {
            SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            enabled = p.getBoolean(KEY_ENABLED, true);
        }
    }

    public static boolean isEnabled(Context ctx) {
        if (ctx != null) {
            SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            enabled = p.getBoolean(KEY_ENABLED, true);
        }
        return enabled;
    }

    public static void setEnabled(Context ctx, boolean value) {
        enabled = value;
        cache.clear();
        if (ctx != null) {
            ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_ENABLED, value)
                    .apply();
        }
    }

    public static boolean isBlockedTrackerHost(String host) {
        if (!enabled || host == null || host.isEmpty()) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        for (String blocked : BLOCKED_WEB_HOSTS) {
            if (lower.equals(blocked) || lower.endsWith("." + blocked)) {
                return true;
            }
        }
        return false;
    }

    private static OkHttpClient applyTls12IfNeeded(OkHttpClient.Builder builder) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
            try {
                TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                tmf.init((KeyStore) null);
                TrustManager[] tms = tmf.getTrustManagers();
                if (tms.length == 1 && tms[0] instanceof X509TrustManager) {
                    builder.sslSocketFactory(new Tls12SocketFactory(), (X509TrustManager) tms[0]);
                }
            } catch (Exception ignored) {
            }
        }
        return builder.build();
    }

    private static synchronized OkHttpClient getBootstrapClient() {
        if (bootstrapClient == null) {
            OkHttpClient.Builder builder = new OkHttpClient.Builder()
                    .dns(hostname -> {
                        if ("dns.adguard.com".equalsIgnoreCase(hostname) || "dns.adguard-dns.com".equalsIgnoreCase(hostname)) {
                            try {
                                return Dns.SYSTEM.lookup(hostname);
                            } catch (UnknownHostException e) {
                                // Fallback IP resmi AdGuard DNS jika DNS ISP memblokir domain dns.adguard.com
                                return Arrays.asList(
                                        InetAddress.getByAddress(hostname, new byte[]{(byte) 94, (byte) 140, (byte) 14, (byte) 14}),
                                        InetAddress.getByAddress(hostname, new byte[]{(byte) 94, (byte) 140, (byte) 15, (byte) 15})
                                );
                            }
                        }
                        return Dns.SYSTEM.lookup(hostname);
                    })
                    .connectTimeout(4, TimeUnit.SECONDS)
                    .readTimeout(4, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true);
            bootstrapClient = applyTls12IfNeeded(builder);
        }
        return bootstrapClient;
    }

    public static synchronized OkHttpClient getClient() {
        if (appClient == null) {
            OkHttpClient.Builder builder = new OkHttpClient.Builder()
                    .dns(RESOLVER)
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .retryOnConnectionFailure(true);
            appClient = applyTls12IfNeeded(builder);
        }
        return appClient;
    }

    public static String fetchUrl(String urlStr) throws Exception {
        Request request = new Request.Builder()
                .url(urlStr)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 10; STB) AppleWebKit/537.36 Chrome/122.0.0.0 Mobile Safari/537.36")
                .header("Accept", "application/json, text/plain, */*")
                .build();

        Response response = null;
        try {
            response = getClient().newCall(request).execute();
            if (!response.isSuccessful()) {
                throw new Exception("HTTP " + response.code());
            }
            ResponseBody body = response.body();
            if (body == null) return "";
            String text = body.string();
            int maxChars = 4 * 1024 * 1024;
            return text.length() > maxChars ? text.substring(0, maxChars) : text;
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    private static final Dns RESOLVER = hostname -> {
        if (!enabled || hostname == null || hostname.trim().isEmpty()) {
            return Dns.SYSTEM.lookup(hostname);
        }
        String host = hostname.trim().toLowerCase(Locale.ROOT);
        if (isIpLiteral(host) || host.equals("localhost") || host.equals("dns.adguard.com") || host.equals("dns.adguard-dns.com")) {
            return Dns.SYSTEM.lookup(hostname);
        }

        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(host);
        if (cached != null && now < cached.expiresAtMs) {
            if (cached.blocked) {
                throw new UnknownHostException("Diblokir oleh AdGuard DNS: " + host);
            }
            if (!cached.addresses.isEmpty()) {
                return cached.addresses;
            }
        }

        try {
            CacheEntry fresh = queryAdGuardDoH(host, now);
            if (fresh != null) {
                if (cache.size() >= MAX_CACHE_SIZE) {
                    cache.clear();
                }
                cache.put(host, fresh);
                if (fresh.blocked) {
                    throw new UnknownHostException("Diblokir oleh AdGuard DNS: " + host);
                }
                if (!fresh.addresses.isEmpty()) {
                    return fresh.addresses;
                }
            }
        } catch (UnknownHostException blocked) {
            if (blocked.getMessage() != null && blocked.getMessage().contains("AdGuard DNS")) {
                throw blocked;
            }
        } catch (Exception ignored) {
            // Fallback ke DNS sistem di bawah
        }

        return Dns.SYSTEM.lookup(hostname);
    };

    private static CacheEntry queryAdGuardDoH(String host, long now) throws IOException {
        for (String endpoint : DOH_ENDPOINTS) {
            Response resp = null;
            try {
                String url = endpoint + "?name=" + URLEncoder.encode(host, "UTF-8") + "&type=A";
                Request req = new Request.Builder()
                        .url(url)
                        .header("Accept", "application/dns-json")
                        .build();
                resp = getBootstrapClient().newCall(req).execute();
                if (!resp.isSuccessful() || resp.body() == null) continue;

                String body = resp.body().string();
                JSONObject json = new JSONObject(body);
                JSONArray answers = json.optJSONArray("Answer");
                if (answers == null || answers.length() == 0) {
                    int status = json.optInt("Status", 0);
                    if (status == 3) {
                        // NXDOMAIN dari AdGuard DNS
                        return null;
                    }
                    continue;
                }

                List<InetAddress> addrs = new ArrayList<>();
                long minTtlSec = 300;
                boolean sawZeroIp = false;

                for (int i = 0; i < answers.length(); i++) {
                    JSONObject ans = answers.optJSONObject(i);
                    if (ans == null) continue;
                    int type = ans.optInt("type", 0);
                    if (type != 1) continue; // Record A (IPv4)
                    String data = ans.optString("data", "").trim();
                    long ttl = ans.optLong("TTL", 300);
                    if (ttl > 0 && ttl < minTtlSec) minTtlSec = ttl;

                    if ("0.0.0.0".equals(data) || "127.0.0.1".equals(data)) {
                        sawZeroIp = true;
                        continue;
                    }
                    if (isIpv4(data)) {
                        addrs.add(InetAddress.getByName(data));
                    }
                }

                long clampedTtlMs = Math.max(60L, Math.min(3600L, minTtlSec)) * 1000L;
                if (addrs.isEmpty() && sawZeroIp) {
                    return new CacheEntry(Collections.<InetAddress>emptyList(), true, now + clampedTtlMs);
                }
                if (!addrs.isEmpty()) {
                    return new CacheEntry(addrs, false, now + clampedTtlMs);
                }
            } catch (Exception ignored) {
                // Coba endpoint cadangan berikutnya
            } finally {
                if (resp != null) resp.close();
            }
        }
        return null;
    }

    private static boolean isIpLiteral(String s) {
        return isIpv4(s) || s.contains(":");
    }

    private static boolean isIpv4(String s) {
        if (s == null || s.isEmpty()) return false;
        String[] parts = s.split("\\.");
        if (parts.length != 4) return false;
        for (String p : parts) {
            if (p.isEmpty() || p.length() > 3) return false;
            try {
                int v = Integer.parseInt(p);
                if (v < 0 || v > 255) return false;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }
}
