package com.zulhanpedia.tvquu;

public class VideoItem {
    public static final String SOURCE_ARCHIVE = "archive";
    public static final String SOURCE_PEERTUBE = "peertube";
    public static final String SOURCE_YOUTUBE = "youtube";

    public String id;
    public String title;
    public String subtitle;
    public String sourceType;
    public String directUrl;     // Untuk Archive/PeerTube direct mp4/m3u8
    public String archiveId;     // Identifier Internet Archive untuk resolve MP4
    public String peerTubeHost;  // Host PeerTube untuk resolve HLS/MP4
    public String youtubeId;     // 11-char video ID untuk youtube-nocookie embed

    public VideoItem(String id, String title, String subtitle, String sourceType) {
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.sourceType = sourceType;
    }

    public String getBadge() {
        if (SOURCE_YOUTUBE.equals(sourceType)) return "YT";
        if (SOURCE_PEERTUBE.equals(sourceType)) return "PT";
        return "IA";
    }
}
