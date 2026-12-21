package com.zulhanpedia.tvquu;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.net.ssl.HttpsURLConnection;

public class ChannelRepository {
    private static final String PREF_NAME = "tvquu_storage_v3";
    private static final String KEY_AUTO_CHANNELS = "auto_channels_json";
    private static final String KEY_CUSTOM_CHANNELS = "custom_channels_json";
    private static final String KEY_FAVORITES = "favorite_ids";
    private static final String KEY_LAST_SYNC = "last_sync_ms";
    private static final String KEY_LAST_ERROR = "last_sync_error";
    private static final String KEY_TEXT_MODE = "text_size_mode"; // 0=Normal, 1=Besar, 2=TV Tabung
    private static final String KEY_MAX_HEIGHT = "preferred_max_height"; // 0=Auto, 1080/720/480/360/240
    private static final long AUTO_SYNC_MAX_AGE_MS = 2L * 60L * 60L * 1000L; // 2 jam

    private static final String[] FEED_ID_MIRRORS = {
            "https://iptv-org.github.io/iptv/countries/id.m3u",
            "https://cdn.jsdelivr.net/gh/iptv-org/iptv@master/streams/id.m3u",
            "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/id.m3u"
    };
    private static final String[] FEED_IND_MIRRORS = {
            "https://iptv-org.github.io/iptv/languages/ind.m3u"
    };
    private static final String[] FEED_SPORTS_MIRRORS = {
            "https://iptv-org.github.io/iptv/categories/sports.m3u"
    };

    private static List<Channel> memoryChannels = new ArrayList<>();

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized List<Channel> getChannels(Context ctx) {
        if (!memoryChannels.isEmpty()) return memoryChannels;
        List<Channel> custom = loadList(prefs(ctx).getString(KEY_CUSTOM_CHANNELS, "[]"));
        List<Channel> cached = loadList(prefs(ctx).getString(KEY_AUTO_CHANNELS, "[]"));
        List<Channel> bundled = loadBundledChannels(ctx);
        memoryChannels = M3uParser.mergeAll(custom, cached, bundled, getFallbackSeedChannels());
        return memoryChannels;
    }

    public static boolean needsAutoSync(Context ctx) {
        long last = prefs(ctx).getLong(KEY_LAST_SYNC, 0L);
        if ((System.currentTimeMillis() - last) > AUTO_SYNC_MAX_AGE_MS) return true;
        int withLogo = 0;
        for (Channel ch : getChannels(ctx)) {
            if (ch.logoUrl != null && !ch.logoUrl.trim().isEmpty()) withLogo++;
        }
        return withLogo < 10;
    }

    public static long getLastSyncTime(Context ctx) {
        return prefs(ctx).getLong(KEY_LAST_SYNC, 0L);
    }

    public static String getLastSyncError(Context ctx) {
        return prefs(ctx).getString(KEY_LAST_ERROR, "");
    }

    public static int getTextMode(Context ctx, int defaultMode) {
        return prefs(ctx).getInt(KEY_TEXT_MODE, defaultMode);
    }

    public static void setTextMode(Context ctx, int mode) {
        prefs(ctx).edit().putInt(KEY_TEXT_MODE, mode).apply();
    }

    public static int getPreferredMaxHeight(Context ctx) {
        return prefs(ctx).getInt(KEY_MAX_HEIGHT, 0);
    }

    public static void setPreferredMaxHeight(Context ctx, int maxHeight) {
        prefs(ctx).edit().putInt(KEY_MAX_HEIGHT, maxHeight).apply();
    }

    public static synchronized void promoteWorkingSource(Context ctx, String channelId, String workingUrl) {
        if (channelId == null || workingUrl == null) return;
        for (Channel ch : getChannels(ctx)) {
            if (!ch.id.equals(channelId)) continue;
            for (int i = 0; i < ch.sources.size(); i++) {
                StreamSource s = ch.sources.get(i);
                if (s.url.equals(workingUrl)) {
                    s.failed = false;
                    if (i > 0) {
                        ch.sources.remove(i);
                        ch.sources.add(0, s);
                    }
                    break;
                }
            }
            break;
        }
        saveList(ctx, KEY_AUTO_CHANNELS, memoryChannels);
    }

    public static synchronized List<Channel> syncPublicFeeds(Context ctx) {
        List<Channel> idList = new ArrayList<>();
        List<Channel> indList = new ArrayList<>();
        List<Channel> sportList = new ArrayList<>();
        String lastErr = "";
        int okFeeds = 0;

        for (String mirror : FEED_ID_MIRRORS) {
            try {
                String text = fetchUrl(mirror);
                idList = M3uParser.parse(text, "Auto ID", false, false);
                if (!idList.isEmpty()) {
                    okFeeds++;
                    break;
                }
            } catch (Exception e) {
                lastErr = e.getClass().getSimpleName();
            }
        }

        for (String mirror : FEED_IND_MIRRORS) {
            try {
                String text = fetchUrl(mirror);
                indList = M3uParser.parse(text, "Auto ID", false, false);
                if (!indList.isEmpty()) {
                    okFeeds++;
                    break;
                }
            } catch (Exception e) {
                if (lastErr.isEmpty()) lastErr = e.getClass().getSimpleName();
            }
        }

        for (String mirror : FEED_SPORTS_MIRRORS) {
            try {
                String text = fetchUrl(mirror);
                sportList = M3uParser.parse(text, "Olahraga", false, true);
                if (sportList.size() > 40) {
                    sportList = new ArrayList<>(sportList.subList(0, 40));
                }
                if (!sportList.isEmpty()) {
                    okFeeds++;
                    break;
                }
            } catch (Exception e) {
                if (lastErr.isEmpty()) lastErr = e.getClass().getSimpleName();
            }
        }

        List<Channel> bundled = loadBundledChannels(ctx);
        List<Channel> cached = loadList(prefs(ctx).getString(KEY_AUTO_CHANNELS, "[]"));
        List<Channel> mergedAuto = M3uParser.mergeAll(idList, indList, sportList, cached, bundled, getFallbackSeedChannels());

        saveList(ctx, KEY_AUTO_CHANNELS, mergedAuto);
        if (okFeeds > 0) {
            prefs(ctx).edit()
                    .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
                    .putString(KEY_LAST_ERROR, "")
                    .apply();
        } else {
            prefs(ctx).edit()
                    .putString(KEY_LAST_ERROR, lastErr.isEmpty() ? "Offline" : lastErr)
                    .apply();
        }

        List<Channel> custom = loadList(prefs(ctx).getString(KEY_CUSTOM_CHANNELS, "[]"));
        memoryChannels = M3uParser.mergeAll(custom, mergedAuto);
        return memoryChannels;
    }

    public static synchronized int importM3uText(Context ctx, String m3uText, String sourceLabel, boolean keepAsCustomCategory) {
        List<Channel> parsed = M3uParser.parse(m3uText, sourceLabel, keepAsCustomCategory, false);
        if (parsed.isEmpty()) return 0;
        List<Channel> existingCustom = loadList(prefs(ctx).getString(KEY_CUSTOM_CHANNELS, "[]"));
        List<Channel> mergedCustom = M3uParser.mergeAll(parsed, existingCustom);
        saveList(ctx, KEY_CUSTOM_CHANNELS, mergedCustom);

        List<Channel> cached = loadList(prefs(ctx).getString(KEY_AUTO_CHANNELS, "[]"));
        memoryChannels = M3uParser.mergeAll(mergedCustom, cached, loadBundledChannels(ctx), getFallbackSeedChannels());
        return parsed.size();
    }

    public static synchronized void clearCustomPlaylists(Context ctx) {
        prefs(ctx).edit().putString(KEY_CUSTOM_CHANNELS, "[]").apply();
        List<Channel> cached = loadList(prefs(ctx).getString(KEY_AUTO_CHANNELS, "[]"));
        memoryChannels = M3uParser.mergeAll(cached, loadBundledChannels(ctx), getFallbackSeedChannels());
    }

    public static Set<String> getFavorites(Context ctx) {
        return new HashSet<>(prefs(ctx).getStringSet(KEY_FAVORITES, new HashSet<String>()));
    }

    public static boolean toggleFavorite(Context ctx, String channelId) {
        Set<String> favs = getFavorites(ctx);
        boolean added;
        if (favs.contains(channelId)) {
            favs.remove(channelId);
            added = false;
        } else {
            favs.add(channelId);
            added = true;
        }
        prefs(ctx).edit().putStringSet(KEY_FAVORITES, favs).apply();
        return added;
    }

    public static Channel findById(Context ctx, String id) {
        for (Channel ch : getChannels(ctx)) {
            if (ch.id.equals(id)) return ch;
        }
        return null;
    }

    public static String fetchUrl(String urlStr) throws Exception {
        try {
            return AdGuardDns.fetchUrl(urlStr);
        } catch (Exception firstErr) {
            if (firstErr.getMessage() != null && firstErr.getMessage().contains("AdGuard DNS")) {
                throw firstErr;
            }
            // Fallback ke HttpURLConnection jika OkHttp gagal di perangkat lama
            HttpURLConnection conn = null;
            try {
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                if (conn instanceof HttpsURLConnection && Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
                    try {
                        ((HttpsURLConnection) conn).setSSLSocketFactory(new Tls12SocketFactory());
                    } catch (Exception ignored) {
                    }
                }
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 6.0; STB) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36");
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code);
            }
            InputStream in = conn.getInputStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            int maxChars = 4 * 1024 * 1024;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
                if (sb.length() > maxChars) break;
            }
            reader.close();
                return sb.toString();
            } catch (Exception ignored) {
                throw firstErr;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
    }

    private static List<Channel> loadBundledChannels(Context ctx) {
        try {
            InputStream in = ctx.getAssets().open("indonesia_channels.m3u");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            reader.close();
            return M3uParser.parse(sb.toString(), "Bawaan", false, false);
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    private static List<Channel> getFallbackSeedChannels() {
        List<Channel> seed = new ArrayList<>();
        Channel moji = new Channel("ch-moji", "Moji", "Olahraga", "Olahraga", "Nasional");
        moji.isFeatured = true;
        moji.logoUrl = "https://i.imgur.com/mM9zapJ.png";
        moji.sources.add(new StreamSource("https://op-flashcon-digdayahd-1.dens.tv/h/h207/index.m3u8", "Utama · dens.tv HD 720p50", "", ""));
        moji.sources.add(new StreamSource("https://op-flashcon-digdayahd-1.dens.tv/h/h207/02.m3u8", "Cadangan · dens.tv 720p50", "", ""));
        moji.sources.add(new StreamSource("https://op-flashcon-digdayahd-1.dens.tv/h/h207/01.m3u8", "Hemat · dens.tv 360p", "", ""));
        seed.add(moji);

        Channel tvriSport = new Channel("ch-tvrisport", "TVRI Sport", "Olahraga", "Olahraga", "Nasional");
        tvriSport.isFeatured = true;
        tvriSport.logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/9/9e/TVRI_Sport_2022.svg/960px-TVRI_Sport_2022.svg.png";
        tvriSport.sources.add(new StreamSource("https://ott-balancer.tvri.go.id/live/eds/SportHD/hls/SportHD.m3u8", "Utama · TVRI", "", ""));
        seed.add(tvriSport);

        Channel transTv = new Channel("ch-transtv", "Trans TV", "Nasional", "Nasional", "Nasional");
        transTv.isFeatured = true;
        transTv.logoUrl = "https://upload.wikimedia.org/wikipedia/en/thumb/6/62/Trans_TV_2013.svg/960px-Trans_TV_2013.svg.png";
        transTv.sources.add(new StreamSource("https://video.detik.com/transtv/smil:transtv.smil/playlist.m3u8", "Utama · detik.com", "", "https://www.detik.com/"));
        transTv.sources.add(new StreamSource("https://live.cnbcindonesia.com/transtv/smil:transtv.smil/playlist.m3u8", "Cadangan · cnbc", "", "https://www.cnbcindonesia.com/"));
        seed.add(transTv);

        Channel trans7 = new Channel("ch-trans7", "Trans7", "Nasional", "Nasional", "Nasional");
        trans7.isFeatured = true;
        trans7.logoUrl = "https://i.imgur.com/fAbGImS.png";
        trans7.sources.add(new StreamSource("https://video.detik.com/trans7/smil:trans7.smil/playlist.m3u8", "Utama · detik.com", "", "https://www.detik.com/"));
        trans7.sources.add(new StreamSource("https://live.cnbcindonesia.com/trans7/smil:trans7.smil/playlist.m3u8", "Cadangan · cnbc", "", "https://www.cnbcindonesia.com/"));
        seed.add(trans7);

        return seed;
    }

    private static void saveList(Context ctx, String key, List<Channel> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Channel ch : list) {
                arr.put(ch.toJson());
            }
            prefs(ctx).edit().putString(key, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private static List<Channel> loadList(String rawJson) {
        List<Channel> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(rawJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) {
                    list.add(Channel.fromJson(obj));
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }
}
