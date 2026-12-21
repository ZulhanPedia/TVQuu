package com.zulhanpedia.tvquu;

import android.net.Uri;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class M3uParser {
    private static final Pattern GROUP_PATTERN = Pattern.compile("group-title=[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern LOGO_PATTERN = Pattern.compile("tvg-logo=[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE);

    public static String normalizeName(String raw) {
        if (raw == null) return "";
        String cleaned = raw.toLowerCase(Locale.ROOT)
                .replaceAll("\\([^)]*\\)", " ")
                .replaceAll("\\[[^\\]]*\\]", " ")
                .replaceAll("\\b(hd|fhd|uhd|4k|sd|720p|1080p|480p|540p|id|indonesia|tv|ch|channel|live|backup|alt|geo-blocked)\\b", " ")
                .replaceAll("[^a-z0-9]", "");
        if (cleaned.equals("ochannel") || cleaned.equals("mojitv")) return "moji";
        if (cleaned.equals("tvrinasional")) return "tvri";
        if (cleaned.equals("tvrisports") || cleaned.equals("tvrisportshd")) return "tvrisport";
        if (cleaned.equals("beritasatu")) return "btv";
        if (cleaned.equals("net") || cleaned.equals("nettv")) return "mdtv";
        if (cleaned.equals("kompas")) return "kompastv";
        if (cleaned.equals("metro")) return "metrotv";
        if (cleaned.equals("cnn")) return "cnnindonesia";
        if (cleaned.equals("cnbc")) return "cnbcindonesia";
        return cleaned.isEmpty() ? raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "") : cleaned;
    }

    public static String classifyCategory(String name, String group, boolean isCustom) {
        String combined = (name + " " + group).toLowerCase(Locale.ROOT);
        if (combined.matches(".*\\b(moji|o channel|sport|bola|soccer|football|liga|bein|spotv|espn|eurosport|nba|ufc|motogp|f1|badminton|volley|voli|arena|stadium)\\b.*")) {
            return "Olahraga";
        }
        if (combined.matches(".*\\b(news|berita|tvone|metro|kompas|cnn|cnbc|inews|idx|bn channel|elshinta|jak tv|tvri world)\\b.*")) {
            return "Berita";
        }
        if (combined.matches(".*\\b(anak|kids|cartoon|mentari|spacetoon|nick|disney|animax|horee)\\b.*")) {
            return "Anak";
        }
        if (combined.matches(".*\\b(religi|islam|muslim|rodja|wesal|surau|muhammadiyah|tvmu|tawaf|quran|insan|yufid|ashil|daai|hope)\\b.*")) {
            return "Religi";
        }
        if (combined.matches(".*\\b(musik|music|mtv|vh1|dangdut|radio|hits|jazz|pop)\\b.*")) {
            return "Musik";
        }
        String nLower = name.toLowerCase(Locale.ROOT).trim();
        if (nLower.matches("^(rcti|sctv|indosiar|mnctv|gtv|trans ?tv|trans ?7|antv|rtv|net\\.?|mdtv|btv|nusantara ?tv|garuda ?tv|tvri|tvri nasional)(\\b|$).*")) {
            return "Nasional";
        }
        if (combined.matches(".*\\b(film|movie|cinema|hiburan|entertainment|drama|thrill|axn|hbo|celestial|galaxy)\\b.*")) {
            return "Hiburan";
        }
        if (isCustom) {
            return "Kustom M3U";
        }
        return "Lokal Daerah";
    }

    public static List<Channel> parse(String content, String originLabel, boolean isCustom, boolean sportsOnlyFilter) {
        List<Channel> parsed = new ArrayList<>();
        if (content == null || content.trim().isEmpty()) return parsed;

        String[] lines = content.split("\\r?\\n");
        String pendingName = null;
        String pendingGroup = "";
        String pendingLogo = "";
        String pendingUa = "";
        String pendingReferer = "";

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;

            if (line.startsWith("#EXTINF:")) {
                Matcher gm = GROUP_PATTERN.matcher(line);
                pendingGroup = gm.find() ? gm.group(1).trim() : "";
                Matcher lm = LOGO_PATTERN.matcher(line);
                pendingLogo = lm.find() ? lm.group(1).trim() : "";
                int comma = line.lastIndexOf(',');
                pendingName = comma >= 0 ? line.substring(comma + 1).trim() : "Saluran TV";
                pendingUa = "";
                pendingReferer = "";
                continue;
            }
            if (line.startsWith("#EXTVLCOPT:")) {
                String opt = line.substring("#EXTVLCOPT:".length()).trim();
                if (opt.toLowerCase(Locale.ROOT).startsWith("http-user-agent=")) {
                    pendingUa = opt.substring("http-user-agent=".length()).trim();
                } else if (opt.toLowerCase(Locale.ROOT).startsWith("http-referrer=")) {
                    pendingReferer = opt.substring("http-referrer=".length()).trim();
                }
                continue;
            }
            if (line.startsWith("#")) continue;

            if (line.startsWith("http://") || line.startsWith("https://")) {
                String name = (pendingName != null && !pendingName.isEmpty()) ? pendingName : extractNameFromUrl(line);
                String displayName = name
                        .replaceAll("(?i)\\s*\\((720p|1080p|480p|540p|360p|Geo-blocked|Not 24/7)\\)\\s*", " ")
                        .replaceAll("\\s*\\[[^\\]]*\\]\\s*", " ")
                        .replaceAll("\\s+", " ")
                        .trim();

                if (sportsOnlyFilter) {
                    String lower = (displayName + " " + pendingGroup).toLowerCase(Locale.ROOT);
                    if (!lower.matches(".*(moji|tvri sport|indosiar|sctv|rcti|inews|indonesia|garuda|bein|spotv|eurosport|nba|fifa|motogp|badminton|volley|red bull|fight).*")) {
                        pendingName = null;
                        continue;
                    }
                }

                String key = normalizeName(displayName);
                String category = sportsOnlyFilter ? "Olahraga" : classifyCategory(displayName, pendingGroup, isCustom);
                Channel ch = new Channel("ch-" + key, displayName, category, pendingGroup, isCustom ? "M3U" : "Indonesia");
                ch.logoUrl = pendingLogo;
                ch.isCustom = isCustom;
                if (key.equals("moji") || key.equals("tvrisport") || key.equals("tvri") || key.equals("indosiar") || key.equals("sctv") || key.equals("transtv") || key.equals("trans7") || key.equals("rcti") || key.equals("cnnindonesia")) {
                    ch.isFeatured = true;
                }
                String host = "Server";
                try {
                    String h = Uri.parse(line).getHost();
                    if (h != null) host = h.replaceFirst("^www\\.", "");
                } catch (Exception ignored) {
                }
                ch.sources.add(new StreamSource(line, originLabel + " · " + host, pendingUa, pendingReferer));
                parsed.add(ch);
                pendingName = null;
            }
        }
        return parsed;
    }

    private static String extractNameFromUrl(String url) {
        try {
            String path = Uri.parse(url).getLastPathSegment();
            if (path != null && !path.isEmpty()) {
                return path.replaceAll("(?i)\\.(m3u8?|mp4|ts)$", "").replaceAll("[-_]", " ");
            }
        } catch (Exception ignored) {
        }
        return "Siaran Live";
    }

    @SafeVarargs
    public static List<Channel> mergeAll(List<Channel>... lists) {
        Map<String, Channel> map = new LinkedHashMap<>();
        for (List<Channel> list : lists) {
            if (list == null) continue;
            for (Channel ch : list) {
                String key = normalizeName(ch.name);
                if (key.isEmpty()) continue;
                Channel existing = map.get(key);
                if (existing == null) {
                    Channel copy = new Channel("ch-" + key, ch.name, ch.category, ch.groupTitle, ch.region);
                    copy.logoUrl = ch.logoUrl != null ? ch.logoUrl : "";
                    copy.isFeatured = ch.isFeatured;
                    copy.isCustom = ch.isCustom;
                    for (StreamSource s : ch.sources) {
                        addUniqueSource(copy.sources, s);
                    }
                    map.put(key, copy);
                } else {
                    for (StreamSource s : ch.sources) {
                        addUniqueSource(existing.sources, s);
                    }
                    if ((existing.logoUrl == null || existing.logoUrl.isEmpty()) && ch.logoUrl != null && !ch.logoUrl.isEmpty()) {
                        existing.logoUrl = ch.logoUrl;
                    }
                    if (ch.isFeatured) existing.isFeatured = true;
                    if ("Olahraga".equals(ch.category)) existing.category = "Olahraga";
                }
            }
        }
        List<Channel> result = new ArrayList<>(map.values());
        Collections.sort(result, (a, b) -> {
            if (a.isFeatured != b.isFeatured) return a.isFeatured ? -1 : 1;
            int wa = categoryWeight(a.category);
            int wb = categoryWeight(b.category);
            if (wa != wb) return Integer.compare(wa, wb);
            return a.name.compareToIgnoreCase(b.name);
        });
        for (int i = 0; i < result.size(); i++) {
            Channel item = result.get(i);
            item.number = i + 1;
            if ("ch-moji".equals(item.id) || "moji".equals(normalizeName(item.name))) {
                upgradeMojiSources(item);
            }
        }
        return result;
    }

    private static void upgradeMojiSources(Channel moji) {
        if (moji == null) return;
        boolean hasDensH207 = false;
        for (StreamSource s : moji.sources) {
            if (s.url != null && s.url.contains("op-flashcon-digdayahd-1.dens.tv/h/h207/")) {
                hasDensH207 = true;
                break;
            }
        }
        if (hasDensH207) {
            addUniqueSource(moji.sources, new StreamSource("https://op-flashcon-digdayahd-1.dens.tv/h/h207/index.m3u8", "Utama · dens.tv HD 720p50", "", ""));
            addUniqueSource(moji.sources, new StreamSource("https://op-flashcon-digdayahd-1.dens.tv/h/h207/02.m3u8", "Cadangan · dens.tv 720p50", "", ""));
            addUniqueSource(moji.sources, new StreamSource("https://op-flashcon-digdayahd-1.dens.tv/h/h207/01.m3u8", "Hemat · dens.tv 360p", "", ""));
            Collections.sort(moji.sources, (a, b) -> Integer.compare(mojiRank(a.url), mojiRank(b.url)));
        }
    }

    private static int mojiRank(String url) {
        if (url == null) return 9;
        if (url.contains("/h207/index.m3u8")) return 0;
        if (url.contains("/h207/02.m3u8")) return 1;
        if (url.contains("/h207/01.m3u8")) return 2;
        return 3;
    }

    private static void addUniqueSource(List<StreamSource> target, StreamSource candidate) {
        if (candidate == null || candidate.url == null || candidate.url.isEmpty()) return;
        for (StreamSource existing : target) {
            if (existing.url.equals(candidate.url)) return;
        }
        target.add(candidate);
    }

    private static int categoryWeight(String cat) {
        if ("Olahraga".equals(cat)) return 1;
        if ("Nasional".equals(cat)) return 2;
        if ("Berita".equals(cat)) return 3;
        if ("Hiburan".equals(cat)) return 4;
        if ("Lokal Daerah".equals(cat)) return 5;
        if ("Anak".equals(cat)) return 6;
        if ("Religi".equals(cat)) return 7;
        if ("Musik".equals(cat)) return 8;
        return 9;
    }
}
