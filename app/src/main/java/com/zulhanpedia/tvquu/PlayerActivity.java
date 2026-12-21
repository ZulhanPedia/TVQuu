package com.zulhanpedia.tvquu;

import android.app.AppOpsManager;
import android.app.PictureInPictureParams;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.util.Rational;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PlayerActivity extends AppCompatActivity {
    public static final String EXTRA_CHANNEL_ID = "extra_channel_id";
    public static final String EXTRA_PLAYLIST_IDS = "extra_playlist_ids";
    public static final String EXTRA_VIDEO_URL = "extra_video_url";
    public static final String EXTRA_VIDEO_TITLE = "extra_video_title";

    private static final String DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> triedUrls = new HashSet<>();
    private final List<Integer> detectedHeights = new ArrayList<>();

    private ExoPlayer player;
    private PlayerView playerView;
    private LinearLayout overlayStatus;
    private LinearLayout errorActions;
    private LinearLayout topBar;
    private ProgressBar playerProgress;
    private TextView txtPlayerStatus;
    private TextView txtChannelTitle;
    private TextView txtServerInfo;
    private Button btnQuality;
    private Button btnPip;
    private Button btnPrev;
    private Button btnNext;
    private Button btnServer;

    private ArrayList<String> playlistIds = new ArrayList<>();
    private Channel currentChannel;
    private boolean isStandaloneVideo = false;
    private int currentSourceIndex = 0;
    private int preferredMaxHeight = 0;
    private int videoWidth = 16;
    private int videoHeight = 9;
    private boolean autoRefreshedOnce = false;
    private boolean wasInPip = false;

    private final Runnable bufferTimeoutRunnable = new Runnable() {
        @Override
        public void run() {
            if (currentChannel != null && player != null && player.getPlaybackState() != Player.STATE_READY) {
                triggerFailover("Waktu koneksi habis");
            }
        }
    };

    private final Runnable hideTopBarRunnable = new Runnable() {
        @Override
        public void run() {
            topBar.setVisibility(View.GONE);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AdGuardDns.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);

        preferredMaxHeight = ChannelRepository.getPreferredMaxHeight(this);

        playerView = findViewById(R.id.playerView);
        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        overlayStatus = findViewById(R.id.overlayStatus);
        errorActions = findViewById(R.id.errorActions);
        topBar = findViewById(R.id.topBar);
        playerProgress = findViewById(R.id.playerProgress);
        txtPlayerStatus = findViewById(R.id.txtPlayerStatus);
        txtChannelTitle = findViewById(R.id.txtChannelTitle);
        txtServerInfo = findViewById(R.id.txtServerInfo);
        btnQuality = findViewById(R.id.btnQuality);
        btnPip = findViewById(R.id.btnPip);
        btnPrev = findViewById(R.id.btnPrevChannel);
        btnNext = findViewById(R.id.btnNextChannel);
        btnServer = findViewById(R.id.btnSwitchServer);

        Button btnBack = findViewById(R.id.btnBackPlayer);
        Button btnRetry = findViewById(R.id.btnRetryLink);
        Button btnExternal = findViewById(R.id.btnExternalPlayer);

        btnBack.setOnClickListener(v -> finish());
        btnPrev.setOnClickListener(v -> zapChannel(-1));
        btnNext.setOnClickListener(v -> zapChannel(1));
        btnQuality.setOnClickListener(v -> showQualityDialog());
        btnPip.setOnClickListener(v -> enterPipMode(true));
        btnServer.setOnClickListener(v -> showServerSelector());
        btnRetry.setOnClickListener(v -> {
            if (isStandaloneVideo && currentChannel != null) {
                playSource(0);
            } else {
                refreshStreamFromFeeds();
            }
        });
        btnExternal.setOnClickListener(v -> openExternalPlayer());

        updateQualityButtonLabel();

        playerView.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) visibility -> {
            if (isInPipMode()) {
                topBar.setVisibility(View.GONE);
                return;
            }
            topBar.setVisibility(visibility);
            if (visibility == View.VISIBLE) {
                handler.removeCallbacks(hideTopBarRunnable);
            }
        });

        String directVideoUrl = getIntent().getStringExtra(EXTRA_VIDEO_URL);
        if (directVideoUrl != null && !directVideoUrl.isEmpty()) {
            isStandaloneVideo = true;
            String title = getIntent().getStringExtra(EXTRA_VIDEO_TITLE);
            Channel vid = new Channel("vid-direct", title != null ? title : "Video Bebas Iklan", "Bebas Iklan", "Video", "Internet");
            vid.sources.add(new StreamSource(directVideoUrl, "Direct ExoPlayer", "", ""));
            btnPrev.setVisibility(View.GONE);
            btnNext.setVisibility(View.GONE);
            btnServer.setVisibility(View.GONE);
            loadChannel(vid);
            return;
        }

        String channelId = getIntent().getStringExtra(EXTRA_CHANNEL_ID);
        ArrayList<String> incomingIds = getIntent().getStringArrayListExtra(EXTRA_PLAYLIST_IDS);
        if (incomingIds != null && !incomingIds.isEmpty()) {
            playlistIds = incomingIds;
        }

        currentChannel = ChannelRepository.findById(this, channelId);
        if (currentChannel == null) {
            Toast.makeText(this, "Saluran tidak ditemukan", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        loadChannel(currentChannel);
    }

    private void loadChannel(Channel ch) {
        currentChannel = ch;
        triedUrls.clear();
        detectedHeights.clear();
        autoRefreshedOnce = false;
        currentSourceIndex = 0;

        txtChannelTitle.setText(ch.name);
        topBar.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideTopBarRunnable);
        handler.postDelayed(hideTopBarRunnable, 5000);

        if (ch.sources.isEmpty()) {
            refreshStreamFromFeeds();
            return;
        }
        playSource(currentSourceIndex);
    }

    private void updateServerInfo() {
        if (currentChannel == null) return;
        String resLabel = preferredMaxHeight > 0 ? (preferredMaxHeight + "p") : "Auto";
        if (isStandaloneVideo) {
            txtServerInfo.setText("Bebas Iklan · " + resLabel + " · ExoPlayer");
            return;
        }
        int total = Math.max(1, currentChannel.sources.size());
        txtServerInfo.setText(currentChannel.category + " · " + resLabel + " · Server " + (currentSourceIndex + 1) + "/" + total);
    }

    private void updateQualityButtonLabel() {
        btnQuality.setText(preferredMaxHeight > 0 ? (preferredMaxHeight + "p") : "Resolusi");
    }

    private void applyResolutionConstraint(int maxHeight) {
        if (player == null) return;
        TrackSelectionParameters.Builder builder = player.getTrackSelectionParameters().buildUpon();
        if (maxHeight <= 0) {
            builder.clearVideoSizeConstraints();
        } else {
            int maxWidth = Math.round(maxHeight * 16f / 9f) + 64;
            builder.setMaxVideoSize(maxWidth, maxHeight);
        }
        player.setTrackSelectionParameters(builder.build());
    }

    private String resolveRefererForUrl(StreamSource src) {
        if (src.referer != null && !src.referer.isEmpty()) return src.referer;
        String lower = src.url.toLowerCase();
        if (lower.contains("detik.com")) return "https://www.detik.com/";
        if (lower.contains("cnbcindonesia.com")) return "https://www.cnbcindonesia.com/";
        if (lower.contains("cnnindonesia.com")) return "https://www.cnnindonesia.com/";
        if (lower.contains("dens.tv")) return "https://www.dens.tv/";
        return "";
    }

    private void playSource(int index) {
        if (currentChannel == null || currentChannel.sources.isEmpty()) return;
        if (index < 0 || index >= currentChannel.sources.size()) index = 0;
        currentSourceIndex = index;
        detectedHeights.clear();
        final StreamSource src = currentChannel.sources.get(index);

        updateServerInfo();
        showLoading("Menghubungkan ke " + src.label + "...");

        releasePlayer();

        String ua = (src.userAgent != null && !src.userAgent.isEmpty()) ? src.userAgent : DEFAULT_UA;
        OkHttpDataSource.Factory httpFactory = new OkHttpDataSource.Factory(AdGuardDns.getClient())
                .setUserAgent(ua);

        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-cache, no-store, must-revalidate");
        headers.put("Pragma", "no-cache");
        String referer = resolveRefererForUrl(src);
        if (!referer.isEmpty()) {
            headers.put("Referer", referer);
            headers.put("Origin", referer.endsWith("/") ? referer.substring(0, referer.length() - 1) : referer);
        }
        httpFactory.setDefaultRequestProperties(headers);

        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(httpFactory))
                .build();
        player.setRepeatMode(Player.REPEAT_MODE_OFF);
        player.setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT);

        applyResolutionConstraint(preferredMaxHeight);
        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        playerView.setPlayer(player);

        player.addListener(new Player.Listener() {
            @Override
            public void onVideoSizeChanged(VideoSize videoSize) {
                if (videoSize != null && videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width;
                    videoHeight = videoSize.height;
                    if (isInPipMode() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        try {
                            setPictureInPictureParams(buildPipParams());
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }

            @Override
            public void onTracksChanged(Tracks tracks) {
                Set<Integer> unique = new HashSet<>();
                for (Tracks.Group group : tracks.getGroups()) {
                    if (group.getType() != C.TRACK_TYPE_VIDEO) continue;
                    for (int i = 0; i < group.length; i++) {
                        Format fmt = group.getTrackFormat(i);
                        if (fmt.height > 0) unique.add(fmt.height);
                    }
                }
                detectedHeights.clear();
                detectedHeights.addAll(unique);
                Collections.sort(detectedHeights, (a, b) -> Integer.compare(b, a));
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) {
                    handler.removeCallbacks(bufferTimeoutRunnable);
                    overlayStatus.setVisibility(View.GONE);
                    if (!isStandaloneVideo) {
                        executor.execute(() -> ChannelRepository.promoteWorkingSource(PlayerActivity.this, currentChannel.id, src.url));
                    }
                } else if (state == Player.STATE_BUFFERING) {
                    if (!isInPipMode()) {
                        showLoading("Memuat siaran...");
                    }
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                handler.removeCallbacks(bufferTimeoutRunnable);
                if (error != null && error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && player != null) {
                    player.seekToDefaultPosition();
                    player.prepare();
                    player.setPlayWhenReady(true);
                    return;
                }
                if (isStandaloneVideo) {
                    showError("Video gagal diputar. Coba tombol Pemutar Lain.");
                } else {
                    triggerFailover("Link tidak bisa dibuka");
                }
            }
        });

        MediaItem item = MediaItem.fromUri(Uri.parse(src.url));
        player.setMediaItem(item);
        player.prepare();
        player.setPlayWhenReady(true);

        handler.removeCallbacks(bufferTimeoutRunnable);
        handler.postDelayed(bufferTimeoutRunnable, 12000);
    }

    private void showQualityDialog() {
        List<Integer> values = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        values.add(0);
        labels.add("Otomatis (Adaptif)");

        for (Integer h : detectedHeights) {
            if (!values.contains(h)) {
                values.add(h);
                labels.add(h + "p (Tersedia di siaran ini)");
            }
        }

        int[] presets = {1080, 720, 480, 360, 240};
        String[] presetNotes = {"HD", "HD Ringan", "SD (Cocok TV Tabung)", "Lancar (STB/RAM Kecil)", "Hemat Data"};
        for (int i = 0; i < presets.length; i++) {
            if (!values.contains(presets[i])) {
                values.add(presets[i]);
                labels.add(presets[i] + "p — " + presetNotes[i]);
            }
        }

        int checkedIdx = 0;
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) == preferredMaxHeight) {
                checkedIdx = i;
                break;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Pilih Resolusi Video")
                .setSingleChoiceItems(labels.toArray(new String[0]), checkedIdx, (dialog, which) -> {
                    preferredMaxHeight = values.get(which);
                    ChannelRepository.setPreferredMaxHeight(this, preferredMaxHeight);
                    applyResolutionConstraint(preferredMaxHeight);
                    updateQualityButtonLabel();
                    updateServerInfo();
                    Toast.makeText(this,
                            preferredMaxHeight == 0 ? "Resolusi: Otomatis" : "Maksimal resolusi: " + preferredMaxHeight + "p",
                            Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void triggerFailover(String reason) {
        if (currentChannel == null) return;
        if (currentSourceIndex < currentChannel.sources.size()) {
            StreamSource failed = currentChannel.sources.get(currentSourceIndex);
            failed.failed = true;
            triedUrls.add(failed.url);
        }

        for (int i = 0; i < currentChannel.sources.size(); i++) {
            StreamSource candidate = currentChannel.sources.get(i);
            if (!triedUrls.contains(candidate.url)) {
                final int nextIdx = i;
                showLoading(reason + " — beralih ke server cadangan " + (nextIdx + 1) + "/" + currentChannel.sources.size() + "...");
                handler.postDelayed(() -> playSource(nextIdx), 500);
                return;
            }
        }

        if (!autoRefreshedOnce) {
            refreshStreamFromFeeds();
        } else {
            showError("Semua link untuk " + currentChannel.name + " sedang offline atau dibatasi wilayah. Coba tombol Update Link, Pemutar Lain, atau tambahkan .m3u.");
        }
    }

    private void refreshStreamFromFeeds() {
        if (currentChannel == null) return;
        autoRefreshedOnce = true;
        showLoading("Memperbarui link siaran otomatis dari server publik...");

        final String targetId = currentChannel.id;
        executor.execute(() -> {
            ChannelRepository.syncPublicFeeds(PlayerActivity.this);
            Channel refreshed = ChannelRepository.findById(PlayerActivity.this, targetId);
            handler.post(() -> {
                if (refreshed != null && !refreshed.sources.isEmpty()) {
                    currentChannel = refreshed;
                    for (int i = 0; i < refreshed.sources.size(); i++) {
                        if (!triedUrls.contains(refreshed.sources.get(i).url)) {
                            playSource(i);
                            return;
                        }
                    }
                }
                showError("Belum ditemukan link aktif baru untuk " + (currentChannel != null ? currentChannel.name : "saluran ini") + ". Tambahkan file .m3u cadangan lewat + M3U.");
            });
        });
    }

    private void zapChannel(int delta) {
        if (isStandaloneVideo || playlistIds.size() <= 1 || currentChannel == null) return;
        int idx = playlistIds.indexOf(currentChannel.id);
        if (idx < 0) idx = 0;
        int nextIdx = (idx + delta + playlistIds.size()) % playlistIds.size();
        Channel next = ChannelRepository.findById(this, playlistIds.get(nextIdx));
        if (next != null) {
            loadChannel(next);
        }
    }

    private void showServerSelector() {
        if (currentChannel == null || currentChannel.sources.isEmpty()) {
            refreshStreamFromFeeds();
            return;
        }
        String[] labels = new String[currentChannel.sources.size()];
        for (int i = 0; i < currentChannel.sources.size(); i++) {
            StreamSource s = currentChannel.sources.get(i);
            labels[i] = "Server " + (i + 1) + " — " + s.label + (s.failed ? " (gagal)" : "");
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih Server: " + currentChannel.name)
                .setSingleChoiceItems(labels, currentSourceIndex, (dialog, which) -> {
                    dialog.dismiss();
                    triedUrls.remove(currentChannel.sources.get(which).url);
                    playSource(which);
                })
                .setNeutralButton("Update Link", (d, w) -> refreshStreamFromFeeds())
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openExternalPlayer() {
        if (currentChannel == null || currentChannel.sources.isEmpty()) return;
        StreamSource src = currentChannel.sources.get(Math.min(currentSourceIndex, currentChannel.sources.size() - 1));
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(Uri.parse(src.url), isStandaloneVideo ? "video/*" : "application/x-mpegURL");
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Pasang VLC atau MX Player untuk memutar eksternal", Toast.LENGTH_LONG).show();
        }
    }

    private void showLoading(String msg) {
        overlayStatus.setVisibility(View.VISIBLE);
        playerProgress.setVisibility(View.VISIBLE);
        errorActions.setVisibility(View.GONE);
        txtPlayerStatus.setText(msg);
    }

    private void showError(String msg) {
        overlayStatus.setVisibility(View.VISIBLE);
        playerProgress.setVisibility(View.GONE);
        errorActions.setVisibility(View.VISIBLE);
        txtPlayerStatus.setText(msg);
    }

    private void registerBgStopListener() {
        MediaPlaybackService.setStopListener(() -> runOnUiThread(() -> {
            if (player != null) {
                player.setPlayWhenReady(false);
            }
        }));
    }

    private void startBgService() {
        if (currentChannel == null) return;
        registerBgStopListener();
        MediaPlaybackService.start(
                this,
                currentChannel.name,
                "TV Live berjalan di latar belakang · Ketuk untuk kembali",
                "player"
        );
    }

    private boolean supportsPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false;
        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return false;
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            if (ops != null) {
                int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, Process.myUid(), getPackageName());
                if (mode != AppOpsManager.MODE_ALLOWED) return false;
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private boolean isInPipMode() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
    }

    private boolean isScreenOn() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private PictureInPictureParams buildPipParams() {
        int w = videoWidth > 0 ? videoWidth : 16;
        int h = videoHeight > 0 ? videoHeight : 9;
        float ratio = (float) w / (float) h;
        Rational aspect = ratio > 2.35f ? new Rational(235, 100)
                : (ratio < 0.45f ? new Rational(45, 100) : new Rational(w, h));
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(aspect);
        if (playerView != null) {
            Rect rect = new Rect();
            if (playerView.getGlobalVisibleRect(rect) && !rect.isEmpty()) {
                builder.setSourceRectHint(rect);
            }
        }
        return builder.build();
    }

    private void enterPipMode(boolean showFallbackToast) {
        if (player != null) startBgService();
        if (supportsPip()) {
            try {
                handler.removeCallbacks(hideTopBarRunnable);
                topBar.setVisibility(View.GONE);
                playerView.hideController();
                playerView.setUseController(false);
                playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
                if (errorActions.getVisibility() != View.VISIBLE) {
                    overlayStatus.setVisibility(View.GONE);
                }
                boolean entered = enterPictureInPictureMode(buildPipParams());
                if (!entered) {
                    playerView.setUseController(true);
                    topBar.setVisibility(View.VISIBLE);
                    if (showFallbackToast) {
                        Toast.makeText(this, "Siaran tetap berjalan di latar belakang", Toast.LENGTH_SHORT).show();
                    }
                }
            } catch (Throwable e) {
                playerView.setUseController(true);
                topBar.setVisibility(View.VISIBLE);
                if (showFallbackToast) {
                    Toast.makeText(this, "Siaran tetap berjalan di latar belakang", Toast.LENGTH_SHORT).show();
                }
            }
        } else if (showFallbackToast) {
            Toast.makeText(this, "Siaran tetap berjalan di latar belakang", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!isFinishing() && player != null) {
            if (!isInPipMode() && supportsPip()) {
                enterPipMode(false);
            } else {
                startBgService();
            }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            wasInPip = true;
            handler.removeCallbacks(hideTopBarRunnable);
            topBar.setVisibility(View.GONE);
            overlayStatus.setVisibility(View.GONE);
            playerView.hideController();
            playerView.setUseController(false);
            playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
            if (player != null) {
                player.setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT);
            }
        } else {
            playerView.setUseController(true);
            playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
            hideSystemUi();
        }
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    protected void onResume() {
        super.onResume();
        wasInPip = false;
        registerBgStopListener();
        MediaPlaybackService.stop(this);
        if (!isInPipMode()) {
            playerView.setUseController(true);
            hideSystemUi();
        }
        if (player != null && errorActions.getVisibility() != View.VISIBLE) {
            player.setPlayWhenReady(true);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            if (!isStandaloneVideo && (code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_MEDIA_NEXT)) {
                zapChannel(1);
                return true;
            } else if (!isStandaloneVideo && (code == KeyEvent.KEYCODE_CHANNEL_DOWN || code == KeyEvent.KEYCODE_MEDIA_PREVIOUS)) {
                zapChannel(-1);
                return true;
            }
            if (!isInPipMode()) {
                topBar.setVisibility(View.VISIBLE);
                handler.removeCallbacks(hideTopBarRunnable);
                handler.postDelayed(hideTopBarRunnable, 5000);
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void releasePlayer() {
        handler.removeCallbacks(bufferTimeoutRunnable);
        if (player != null) {
            player.release();
            player = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (isFinishing()) {
            MediaPlaybackService.stop(this);
            if (player != null) player.setPlayWhenReady(false);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (isFinishing() || (wasInPip && !isInPipMode() && isScreenOn())) {
            MediaPlaybackService.stop(this);
            releasePlayer();
        }
    }

    @Override
    protected void onDestroy() {
        MediaPlaybackService.setStopListener(null);
        MediaPlaybackService.stop(this);
        super.onDestroy();
        releasePlayer();
        executor.shutdownNow();
    }
}
