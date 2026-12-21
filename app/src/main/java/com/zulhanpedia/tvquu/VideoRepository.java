package com.zulhanpedia.tvquu;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class VideoRepository {
    private static final String PREF_NAME = "tvquu_video_v1";
    private static final String KEY_YT_API_KEY = "youtube_api_key";

    private static final Pattern YT_ID_PATTERN = Pattern.compile(
            "(?:youtube\\.com/(?:watch\\?.*v=|embed/|shorts/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})"
    );
    private static final Pattern RAW_YT_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static String getYouTubeApiKey(Context ctx) {
        return prefs(ctx).getString(KEY_YT_API_KEY, "").trim();
    }

    public static void setYouTubeApiKey(Context ctx, String key) {
        prefs(ctx).edit().putString(KEY_YT_API_KEY, key != null ? key.trim() : "").apply();
    }

    public static String extractYouTubeId(String input) {
        if (input == null) return null;
        String trimmed = input.trim();
        if (RAW_YT_ID.matcher(trimmed).matches()) {
            return trimmed;
        }
        Matcher m = YT_ID_PATTERN.matcher(trimmed);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    /**
     * Pencarian video publik BEBAS IKLAN (tanpa API Key) dari Internet Archive & PeerTube Sepia Search.
     */
    public static List<VideoItem> searchOpenVideos(String rawQuery) throws Exception {
        String query = (rawQuery == null || rawQuery.trim().isEmpty()) ? "indonesia documentary" : rawQuery.trim();
        String encoded = URLEncoder.encode(query, "UTF-8");
        List<VideoItem> results = new ArrayList<>();
        Exception lastError = null;

        // 1. PeerTube Sepia Search (video komunitas bebas iklan, HLS/MP4)
        try {
            String ptUrl = "https://sepiasearch.org/api/v1/search/videos?search=" + encoded + "&count=14&nsfw=false&sort=-match";
            String ptJson = ChannelRepository.fetchUrl(ptUrl);
            JSONObject root = new JSONObject(ptJson);
            JSONArray data = root.optJSONArray("data");
            if (data != null) {
                for (int i = 0; i < data.length(); i++) {
                    JSONObject obj = data.optJSONObject(i);
                    if (obj == null) continue;
                    String uuid = obj.optString("uuid", "");
                    String name = obj.optString("name", "Video PeerTube");
                    JSONObject account = obj.optJSONObject("account");
                    String host = account != null ? account.optString("host", "") : "";
                    String author = account != null ? account.optString("displayName", host) : host;
                    int duration = obj.optInt("duration", 0);
                    String durLabel = formatDuration(duration);
                    if (!uuid.isEmpty() && !host.isEmpty()) {
                        VideoItem item = new VideoItem(
                                "pt-" + uuid,
                                name,
                                "Bebas Iklan · PeerTube" + (durLabel.isEmpty() ? "" : " · " + durLabel) + (author.isEmpty() ? "" : " · " + author),
                                VideoItem.SOURCE_PEERTUBE
                        );
                        item.peerTubeHost = host;
                        item.archiveId = uuid;
                        results.add(item);
                    }
                }
            }
        } catch (Exception e) {
            lastError = e;
        }

        // 2. Internet Archive (dokumenter, film klasik, edukasi bebas iklan)
        try {
            String iaQuery = URLEncoder.encode("(" + query + ") AND mediatype:movies", "UTF-8");
            String iaUrl = "https://archive.org/advancedsearch.php?q=" + iaQuery
                    + "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=downloads&sort[]=downloads+desc&rows=14&page=1&output=json";
            String iaJson = ChannelRepository.fetchUrl(iaUrl);
            JSONObject root = new JSONObject(iaJson);
            JSONObject resp = root.optJSONObject("response");
            JSONArray docs = resp != null ? resp.optJSONArray("docs") : null;
            if (docs != null) {
                for (int i = 0; i < docs.length(); i++) {
                    JSONObject d = docs.optJSONObject(i);
                    if (d == null) continue;
                    String identifier = d.optString("identifier", "");
                    String title = d.optString("title", identifier);
                    String creator = d.optString("creator", "Internet Archive");
                    if (identifier.isEmpty()) continue;
                    VideoItem item = new VideoItem(
                            "ia-" + identifier,
                            title,
                            "Bebas Iklan · Archive · " + creator,
                            VideoItem.SOURCE_ARCHIVE
                    );
                    item.archiveId = identifier;
                    results.add(item);
                }
            }
        } catch (Exception e) {
            lastError = e;
        }

        if (results.isEmpty() && lastError != null) {
            throw lastError;
        }
        return results;
    }

    /**
     * Ambil URL HLS/MP4 langsung yang bisa diputar ExoPlayer dari PeerTube atau Internet Archive.
     */
    public static String resolveOpenVideoUrl(VideoItem item) throws Exception {
        if (item.directUrl != null && !item.directUrl.isEmpty()) return item.directUrl;

        if (VideoItem.SOURCE_PEERTUBE.equals(item.sourceType)) {
            String metaUrl = "https://" + item.peerTubeHost + "/api/v1/videos/" + Uri.encode(item.archiveId);
            String json = ChannelRepository.fetchUrl(metaUrl);
            JSONObject obj = new JSONObject(json);

            JSONArray streaming = obj.optJSONArray("streamingPlaylists");
            if (streaming != null && streaming.length() > 0) {
                JSONObject first = streaming.optJSONObject(0);
                if (first != null) {
                    String hls = first.optString("playlistUrl", "");
                    if (hls.startsWith("http://") || hls.startsWith("https://")) {
                        return hls;
                    }
                    JSONArray sFiles = first.optJSONArray("files");
                    if (sFiles != null && sFiles.length() > 0) {
                        JSONObject f = sFiles.optJSONObject(0);
                        String u = f != null ? f.optString("fileUrl", "") : "";
                        if (!u.isEmpty()) return u;
                    }
                }
            }

            JSONArray files = obj.optJSONArray("files");
            if (files != null && files.length() > 0) {
                String bestUrl = "";
                for (int i = 0; i < files.length(); i++) {
                    JSONObject f = files.optJSONObject(i);
                    if (f == null) continue;
                    String u = f.optString("fileUrl", "");
                    if (!u.isEmpty()) {
                        bestUrl = u;
                        JSONObject res = f.optJSONObject("resolution");
                        if (res != null && res.optInt("id", 0) <= 720) {
                            return u;
                        }
                    }
                }
                if (!bestUrl.isEmpty()) return bestUrl;
            }
            throw new Exception("File video PeerTube tidak tersedia");
        }

        if (VideoItem.SOURCE_ARCHIVE.equals(item.sourceType)) {
            String metaUrl = "https://archive.org/metadata/" + Uri.encode(item.archiveId);
            String json = ChannelRepository.fetchUrl(metaUrl);
            JSONObject obj = new JSONObject(json);
            JSONArray files = obj.optJSONArray("files");
            if (files != null) {
                String bestMp4 = null;
                for (int i = 0; i < files.length(); i++) {
                    JSONObject f = files.optJSONObject(i);
                    if (f == null) continue;
                    String name = f.optString("name", "");
                    if (name.toLowerCase().endsWith(".mp4")) {
                        bestMp4 = "https://archive.org/download/" + Uri.encode(item.archiveId) + "/" + name.replace(" ", "%20");
                        if (name.toLowerCase().contains("512kb") || name.toLowerCase().contains("480") || name.toLowerCase().contains("720")) {
                            return bestMp4;
                        }
                    }
                }
                if (bestMp4 != null) return bestMp4;
            }
            throw new Exception("File MP4 Internet Archive tidak ditemukan");
        }

        throw new Exception("Sumber video tidak dikenal");
    }

    /**
     * Pencarian YouTube resmi memakai YouTube Data API v3 Key milik pengguna (opsional, disimpan lokal).
     */
    public static List<VideoItem> searchYouTube(Context ctx, String rawQuery) throws Exception {
        String apiKey = getYouTubeApiKey(ctx);
        if (apiKey.isEmpty()) {
            throw new Exception("API_KEY_EMPTY");
        }
        String query = (rawQuery == null || rawQuery.trim().isEmpty()) ? "berita olahraga indonesia" : rawQuery.trim();
        String url = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=16&safeSearch=none&q="
                + URLEncoder.encode(query, "UTF-8") + "&key=" + URLEncoder.encode(apiKey, "UTF-8");
        String body = ChannelRepository.fetchUrl(url);
        JSONObject root = new JSONObject(body);
        JSONArray items = root.optJSONArray("items");
        List<VideoItem> results = new ArrayList<>();
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject it = items.optJSONObject(i);
                if (it == null) continue;
                JSONObject idObj = it.optJSONObject("id");
                JSONObject snip = it.optJSONObject("snippet");
                String vid = idObj != null ? idObj.optString("videoId", "") : "";
                if (vid.isEmpty() || snip == null) continue;
                String title = snip.optString("title", "Video YouTube");
                String channelTitle = snip.optString("channelTitle", "YouTube");
                VideoItem v = new VideoItem("yt-" + vid, decodeHtml(title), "YouTube · " + decodeHtml(channelTitle), VideoItem.SOURCE_YOUTUBE);
                v.youtubeId = vid;
                results.add(v);
            }
        }
        return results;
    }

    private static String decodeHtml(String s) {
        if (s == null) return "";
        return s.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    private static String formatDuration(int seconds) {
        if (seconds <= 0) return "";
        int m = seconds / 60;
        int s = seconds % 60;
        if (m >= 60) {
            int h = m / 60;
            return h + "j " + (m % 60) + "m";
        }
        return m + ":" + (s < 10 ? "0" + s : String.valueOf(s));
    }
}
