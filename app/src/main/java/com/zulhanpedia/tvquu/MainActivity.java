package com.zulhanpedia.tvquu;

import android.app.Activity;
import android.app.UiModeManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_PICK_M3U = 2001;
    private static final String[] CATEGORIES = {
            "Semua", "Favorit", "Olahraga", "Nasional", "Berita",
            "Lokal Daerah", "Hiburan", "Anak", "Religi", "Musik", "Kustom M3U"
    };

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private List<Channel> allChannels = new ArrayList<>();
    private List<Channel> filteredChannels = new ArrayList<>();
    private List<VideoItem> currentVideos = new ArrayList<>();
    private String selectedCategory = "Semua";
    private String searchQuery = "";
    private boolean isVideoMode = false;
    private boolean isYouTubeSource = false;
    private boolean loadedInitialVideos = false;
    private int textMode = 0; // 0=Normal, 1=Besar (STB), 2=TV Tabung
    private boolean pendingImportAsCustom = false;

    private TextView txtAppTitle;
    private TextView txtStatus;
    private TextView txtEmpty;
    private Button btnTextMode;
    private Button btnSync;
    private Button btnImportM3u;
    private Button btnModeTv;
    private Button btnModeVideo;
    private LinearLayout videoSourceBar;
    private Button btnSrcOpen;
    private Button btnSrcYoutube;
    private Button btnVideoAction;
    private HorizontalScrollView categoryScroll;
    private ProgressBar progressSync;
    private EditText edtSearch;
    private Button btnDoSearch;
    private Button btnClearSearch;
    private LinearLayout categoryContainer;
    private RecyclerView recycler;
    private ChannelAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AdGuardDns.init(this);
        setContentView(R.layout.activity_main);

        txtAppTitle = findViewById(R.id.txtAppTitle);
        txtStatus = findViewById(R.id.txtStatus);
        txtEmpty = findViewById(R.id.txtEmpty);
        btnTextMode = findViewById(R.id.btnTextMode);
        btnSync = findViewById(R.id.btnSync);
        btnImportM3u = findViewById(R.id.btnImportM3u);
        btnModeTv = findViewById(R.id.btnModeTv);
        btnModeVideo = findViewById(R.id.btnModeVideo);
        videoSourceBar = findViewById(R.id.videoSourceBar);
        btnSrcOpen = findViewById(R.id.btnSrcOpen);
        btnSrcYoutube = findViewById(R.id.btnSrcYoutube);
        btnVideoAction = findViewById(R.id.btnVideoAction);
        categoryScroll = findViewById(R.id.categoryScroll);
        progressSync = findViewById(R.id.progressSync);
        edtSearch = findViewById(R.id.edtSearch);
        btnDoSearch = findViewById(R.id.btnDoSearch);
        btnClearSearch = findViewById(R.id.btnClearSearch);
        categoryContainer = findViewById(R.id.categoryContainer);
        recycler = findViewById(R.id.recyclerChannels);

        int defaultMode = detectIsTvOrStb() ? 2 : 0;
        textMode = ChannelRepository.getTextMode(this, defaultMode);

        adapter = new ChannelAdapter(new ChannelAdapter.OnItemActionListener() {
            @Override
            public void onPlayChannel(Channel channel) {
                openPlayer(channel);
            }

            @Override
            public void onToggleFavorite(Channel channel) {
                boolean added = ChannelRepository.toggleFavorite(MainActivity.this, channel.id);
                Toast.makeText(MainActivity.this,
                        added ? channel.name + " disimpan ke Favorit" : channel.name + " dihapus dari Favorit",
                        Toast.LENGTH_SHORT).show();
                applyChannelFilter();
            }

            @Override
            public void onPlayVideo(VideoItem video) {
                handlePlayVideo(video);
            }
        });
        recycler.setAdapter(adapter);

        applyTextModeUi();

        btnTextMode.setOnClickListener(v -> {
            textMode = (textMode + 1) % 3;
            ChannelRepository.setTextMode(this, textMode);
            applyTextModeUi();
            String label = textMode == 2 ? "Mode TV Tabung (Sangat Besar)" : (textMode == 1 ? "Mode STB (Besar)" : "Mode Normal (HP)");
            Toast.makeText(this, label, Toast.LENGTH_SHORT).show();
        });
        btnSync.setOnClickListener(v -> showMainMenu());
        btnImportM3u.setOnClickListener(v -> showImportDialog());

        btnModeTv.setOnClickListener(v -> switchAppMode(false));
        btnModeVideo.setOnClickListener(v -> switchAppMode(true));

        btnSrcOpen.setOnClickListener(v -> {
            isYouTubeSource = false;
            updateVideoSourceUi();
            performVideoSearch(edtSearch.getText().toString().trim());
        });
        btnSrcYoutube.setOnClickListener(v -> {
            isYouTubeSource = true;
            updateVideoSourceUi();
            performVideoSearch(edtSearch.getText().toString().trim());
        });
        btnVideoAction.setOnClickListener(v -> showYouTubeHelperDialog());

        btnDoSearch.setOnClickListener(v -> performVideoSearch(edtSearch.getText().toString().trim()));
        btnClearSearch.setOnClickListener(v -> {
            edtSearch.setText("");
            if (isVideoMode) performVideoSearch("");
        });

        edtSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                if (isVideoMode) performVideoSearch(edtSearch.getText().toString().trim());
                return true;
            }
            return false;
        });

        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                searchQuery = s != null ? s.toString().trim() : "";
                btnClearSearch.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                if (!isVideoMode) {
                    applyChannelFilter();
                }
            }
        });

        // Muat 200+ saluran bawaan + cache langsung (0 detik, tanpa login Google!)
        allChannels = ChannelRepository.getChannels(this);
        applyChannelFilter();
        updateStatusText();

        if (ChannelRepository.needsAutoSync(this)) {
            runSync(true);
        }

        // Cek pembaruan APK otomatis dari GitHub Releases (ZulhanPedia/TVQuu)
        AppUpdater.checkForUpdate(this, true);
    }

    private void switchAppMode(boolean videoMode) {
        isVideoMode = videoMode;
        btnModeTv.setBackgroundResource(videoMode ? android.R.color.transparent : R.drawable.bg_chip_selected);
        btnModeTv.setTextColor(videoMode ? 0xFFCBD5E1 : 0xFFFFFFFF);
        btnModeVideo.setBackgroundResource(videoMode ? R.drawable.bg_chip_selected : android.R.color.transparent);
        btnModeVideo.setTextColor(videoMode ? 0xFFFFFFFF : 0xFFCBD5E1);

        videoSourceBar.setVisibility(videoMode ? View.VISIBLE : View.GONE);
        categoryScroll.setVisibility(videoMode ? View.GONE : View.VISIBLE);
        btnDoSearch.setVisibility(videoMode ? View.VISIBLE : View.GONE);

        if (videoMode) {
            updateVideoSourceUi();
            if (!loadedInitialVideos) {
                loadedInitialVideos = true;
                performVideoSearch("indonesia");
            } else {
                adapter.setVideoData(currentVideos);
                txtEmpty.setVisibility(currentVideos.isEmpty() ? View.VISIBLE : View.GONE);
            }
        } else {
            edtSearch.setHint("Cari saluran (Moji, TVRI, Indosiar)...");
            applyChannelFilter();
            updateStatusText();
        }
    }

    private void updateVideoSourceUi() {
        btnSrcOpen.setBackgroundResource(isYouTubeSource ? R.drawable.bg_button_ghost : R.drawable.bg_chip_selected);
        btnSrcOpen.setTextColor(isYouTubeSource ? 0xFFE2E8F0 : 0xFFFFFFFF);
        btnSrcYoutube.setBackgroundResource(isYouTubeSource ? R.drawable.bg_chip_selected : R.drawable.bg_button_ghost);
        btnSrcYoutube.setTextColor(isYouTubeSource ? 0xFFFFFFFF : 0xFFE2E8F0);
        btnVideoAction.setVisibility(isYouTubeSource ? View.VISIBLE : View.GONE);
        edtSearch.setHint(isYouTubeSource
                ? "Cari YouTube atau tempel link/ID video..."
                : "Cari video bebas iklan (Archive & PeerTube)...");
        txtStatus.setText(isYouTubeSource
                ? "Video YouTube Embed · TVQuu v" + BuildConfig.VERSION_NAME
                : "Video Bebas Iklan (ExoPlayer) · Tanpa API Key");
    }

    private void performVideoSearch(String query) {
        if (!isVideoMode) return;

        // Jika di tab YouTube user langsung menempel URL/ID YouTube, langsung putar!
        if (isYouTubeSource) {
            String directId = VideoRepository.extractYouTubeId(query);
            if (directId != null) {
                Intent i = new Intent(this, YouTubePlayerActivity.class);
                i.putExtra(YouTubePlayerActivity.EXTRA_VIDEO_ID, directId);
                i.putExtra(YouTubePlayerActivity.EXTRA_TITLE, "Video YouTube (" + directId + ")");
                startActivity(i);
                return;
            }
        }

        progressSync.setVisibility(View.VISIBLE);
        txtEmpty.setVisibility(View.GONE);
        txtStatus.setText(isYouTubeSource ? "Mencari video YouTube..." : "Mencari video bebas iklan...");

        final boolean useYt = isYouTubeSource;
        executor.execute(() -> {
            try {
                List<VideoItem> list = useYt
                        ? VideoRepository.searchYouTube(MainActivity.this, query)
                        : VideoRepository.searchOpenVideos(query);
                mainHandler.post(() -> {
                    progressSync.setVisibility(View.GONE);
                    currentVideos = list;
                    adapter.setVideoData(currentVideos);
                    txtEmpty.setText("Tidak ada video ditemukan. Coba kata kunci lain.");
                    txtEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                    txtStatus.setText(list.size() + " video ditemukan" + (useYt ? " · YouTube" : " · Bebas Iklan"));
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    progressSync.setVisibility(View.GONE);
                    currentVideos = new ArrayList<>();
                    adapter.setVideoData(currentVideos);
                    if (useYt && "API_KEY_EMPTY".equals(e.getMessage())) {
                        txtEmpty.setText("API Key YouTube belum diisi. Tekan tombol 'API Key / Link' di atas untuk menambahkan key gratis Anda atau langsung tempel link/ID video YouTube.");
                        txtEmpty.setVisibility(View.VISIBLE);
                        txtStatus.setText("YouTube siap (atur API Key atau tempel link)");
                    } else {
                        txtEmpty.setText("Gagal mencari video: " + e.getMessage());
                        txtEmpty.setVisibility(View.VISIBLE);
                        txtStatus.setText("Gagal memuat video");
                    }
                });
            }
        });
    }

    private void handlePlayVideo(VideoItem video) {
        if (VideoItem.SOURCE_YOUTUBE.equals(video.sourceType)) {
            Intent i = new Intent(this, YouTubePlayerActivity.class);
            i.putExtra(YouTubePlayerActivity.EXTRA_VIDEO_ID, video.youtubeId);
            i.putExtra(YouTubePlayerActivity.EXTRA_TITLE, video.title);
            startActivity(i);
            return;
        }

        progressSync.setVisibility(View.VISIBLE);
        Toast.makeText(this, "Membuka video di ExoPlayer...", Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            try {
                String streamUrl = VideoRepository.resolveOpenVideoUrl(video);
                mainHandler.post(() -> {
                    progressSync.setVisibility(View.GONE);
                    Intent i = new Intent(MainActivity.this, PlayerActivity.class);
                    i.putExtra(PlayerActivity.EXTRA_VIDEO_URL, streamUrl);
                    i.putExtra(PlayerActivity.EXTRA_VIDEO_TITLE, video.title);
                    startActivity(i);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    progressSync.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "Video gagal dimuat: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void showYouTubeHelperDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dpToPx(18);
        layout.setPadding(pad, dpToPx(8), pad, 0);

        TextView info = new TextView(this);
        info.setText("Masukkan YouTube Data API v3 Key (disimpan lokal di HP/STB ini, tidak di GitHub) untuk fitur pencarian YouTube langsung. Atau kosongkan jika hanya ingin menempel link video di kolom pencarian.");
        info.setTextSize(12);
        layout.addView(info);

        EditText edtKey = new EditText(this);
        edtKey.setHint("AIzaSy...");
        edtKey.setText(VideoRepository.getYouTubeApiKey(this));
        edtKey.setSingleLine(true);
        layout.addView(edtKey);

        new AlertDialog.Builder(this)
                .setTitle("Pengaturan YouTube API Key")
                .setView(layout)
                .setPositiveButton("Simpan", (d, w) -> {
                    VideoRepository.setYouTubeApiKey(this, edtKey.getText().toString().trim());
                    Toast.makeText(this, "API Key YouTube disimpan di perangkat", Toast.LENGTH_SHORT).show();
                    if (isVideoMode && isYouTubeSource) {
                        performVideoSearch(edtSearch.getText().toString().trim());
                    }
                })
                .setNeutralButton("Hapus Key", (d, w) -> {
                    VideoRepository.setYouTubeApiKey(this, "");
                    Toast.makeText(this, "API Key YouTube dihapus", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void showMainMenu() {
        boolean dnsOn = AdGuardDns.isEnabled(this);
        String[] items = {
                "Perbarui Daftar Saluran TV Sekarang",
                "DNS AdGuard (dns.adguard.com): " + (dnsOn ? "AKTIF" : "NONAKTIF"),
                "Cek Update Aplikasi (GitHub v" + BuildConfig.VERSION_NAME + ")",
                "Atur YouTube Data API v3 Key",
                "Kelola Playlist .M3U"
        };
        new AlertDialog.Builder(this)
                .setTitle("Menu TVQuu v" + BuildConfig.VERSION_NAME)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        runSync(false);
                    } else if (which == 1) {
                        showAdGuardDnsDialog();
                    } else if (which == 2) {
                        Toast.makeText(this, "Memeriksa pembaruan di GitHub...", Toast.LENGTH_SHORT).show();
                        AppUpdater.checkForUpdate(this, false);
                    } else if (which == 3) {
                        showYouTubeHelperDialog();
                    } else if (which == 4) {
                        showImportDialog();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void showAdGuardDnsDialog() {
        boolean currentlyOn = AdGuardDns.isEnabled(this);
        String msg = "Status saat ini: " + (currentlyOn ? "AKTIF" : "NONAKTIF")
                + "\n\nSaat aktif, seluruh koneksi TVQuu (saluran TV, M3U, pencarian video, update GitHub, dan ExoPlayer) otomatis memakai AdGuard DNS (dns.adguard.com) via HTTPS untuk membantu melewati blokir DNS ISP/STB dan memblokir domain iklan/pelacak.\n\n"
                + "Catatan: Iklan di dalam stream YouTube tidak dapat dihapus oleh DNS. Untuk DNS Pribadi seluruh HP/STB (Android 9+), tekan 'Atur DNS Android'.";
        new AlertDialog.Builder(this)
                .setTitle("AdGuard DNS (dns.adguard.com)")
                .setMessage(msg)
                .setPositiveButton(currentlyOn ? "Matikan" : "Aktifkan", (d, w) -> {
                    AdGuardDns.setEnabled(this, !currentlyOn);
                    if (!isVideoMode) updateStatusText();
                    Toast.makeText(this,
                            !currentlyOn ? "AdGuard DNS diaktifkan" : "AdGuard DNS dinonaktifkan (DNS sistem)",
                            Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Atur DNS Android", (d, w) -> openAndroidPrivateDnsSettings())
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void openAndroidPrivateDnsSettings() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("AdGuard DNS", AdGuardDns.PRIVATE_DNS_HOST));
            }
        } catch (Exception ignored) {
        }
        Toast.makeText(this, "Disalin: dns.adguard.com — tempel di menu DNS Pribadi Android", Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private boolean detectIsTvOrStb() {
        UiModeManager uiModeManager = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        if (uiModeManager != null && uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true;
        }
        Configuration cfg = getResources().getConfiguration();
        return cfg.orientation == Configuration.ORIENTATION_LANDSCAPE && cfg.screenWidthDp >= 720;
    }

    private int computeSpanCount() {
        int orientation = getResources().getConfiguration().orientation;
        int sw = getResources().getConfiguration().screenWidthDp;
        if (textMode == 2) return 2;
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            return sw >= 840 ? 3 : 2;
        }
        return sw >= 600 ? 3 : 2;
    }

    private void applyTextModeUi() {
        String label = textMode == 2 ? "TV Tabung" : (textMode == 1 ? "Besar" : "Teks");
        btnTextMode.setText(label);

        float titleSp = textMode == 2 ? 25f : (textMode == 1 ? 22f : 19f);
        float statusSp = textMode == 2 ? 14f : (textMode == 1 ? 12.5f : 11f);
        float btnSp = textMode == 2 ? 15f : (textMode == 1 ? 13.5f : 12f);
        float searchSp = textMode == 2 ? 18f : (textMode == 1 ? 16f : 14f);

        txtAppTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, titleSp);
        txtStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, statusSp);
        btnTextMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        btnSync.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        btnImportM3u.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        btnModeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        btnModeVideo.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        edtSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, searchSp);

        int btnHeight = dpToPx(textMode == 2 ? 48 : (textMode == 1 ? 44 : 38));
        btnTextMode.getLayoutParams().height = btnHeight;
        btnSync.getLayoutParams().height = btnHeight;
        btnImportM3u.getLayoutParams().height = btnHeight;
        btnModeTv.getLayoutParams().height = btnHeight;
        btnModeVideo.getLayoutParams().height = btnHeight;

        recycler.setLayoutManager(new GridLayoutManager(this, computeSpanCount()));
        adapter.setTextMode(textMode);
        buildCategoryButtons();
    }

    private void buildCategoryButtons() {
        categoryContainer.removeAllViews();
        int padH = dpToPx(textMode == 2 ? 18 : 14);
        int padV = dpToPx(textMode == 2 ? 10 : 8);
        int marginEnd = dpToPx(textMode == 2 ? 8 : 6);
        int height = dpToPx(textMode == 2 ? 48 : (textMode == 1 ? 42 : 38));
        float textSp = textMode == 2 ? 16f : (textMode == 1 ? 14f : 12.5f);

        for (final String cat : CATEGORIES) {
            Button btn = new Button(this);
            btn.setText(cat);
            btn.setAllCaps(false);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
            btn.setTypeface(null, android.graphics.Typeface.BOLD);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            btn.setMinHeight(0);
            btn.setMinimumHeight(0);
            btn.setPadding(padH, padV, padH, padV);
            btn.setFocusable(true);

            boolean active = cat.equals(selectedCategory);
            btn.setBackgroundResource(active ? R.drawable.bg_chip_selected : R.drawable.bg_button_ghost);
            btn.setTextColor(active ? 0xFFFFFFFF : 0xFFE2E8F0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, height);
            lp.setMarginEnd(marginEnd);
            btn.setLayoutParams(lp);

            btn.setOnClickListener(v -> {
                selectedCategory = cat;
                buildCategoryButtons();
                applyChannelFilter();
            });
            categoryContainer.addView(btn);
        }
    }

    private void applyChannelFilter() {
        Set<String> favs = ChannelRepository.getFavorites(this);
        String q = searchQuery.toLowerCase(Locale.ROOT);
        filteredChannels = new ArrayList<>();

        for (Channel ch : allChannels) {
            if ("Favorit".equals(selectedCategory) && !favs.contains(ch.id)) continue;
            if (!"Semua".equals(selectedCategory) && !"Favorit".equals(selectedCategory)
                    && !ch.category.equalsIgnoreCase(selectedCategory)) {
                continue;
            }
            if (!q.isEmpty()) {
                boolean match = ch.name.toLowerCase(Locale.ROOT).contains(q)
                        || ch.category.toLowerCase(Locale.ROOT).contains(q)
                        || (ch.region != null && ch.region.toLowerCase(Locale.ROOT).contains(q))
                        || String.valueOf(ch.number).contains(q);
                if (!match) continue;
            }
            filteredChannels.add(ch);
        }

        adapter.setChannelData(filteredChannels, favs);
        txtEmpty.setText("Tidak ada saluran ditemukan. Coba kategori lain atau tekan + M3U.");
        txtEmpty.setVisibility(filteredChannels.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void updateStatusText() {
        long ts = ChannelRepository.getLastSyncTime(this);
        String err = ChannelRepository.getLastSyncError(this);
        String dnsTag = AdGuardDns.isEnabled(this) ? " · AdGuard DNS" : "";
        if (err != null && !err.isEmpty()) {
            txtStatus.setText(allChannels.size() + " saluran (bawaan · sync: " + err + ")" + dnsTag + " · v" + BuildConfig.VERSION_NAME);
            return;
        }
        String synced = ts > 0
                ? new SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(new Date(ts))
                : "Bawaan";
        txtStatus.setText(allChannels.size() + " saluran · " + synced + dnsTag + " · v" + BuildConfig.VERSION_NAME);
    }

    private void runSync(boolean silent) {
        progressSync.setVisibility(View.VISIBLE);
        if (!silent && !isVideoMode) {
            txtStatus.setText("Memperbarui saluran lokal Indonesia & olahraga...");
        }
        executor.execute(() -> {
            List<Channel> updated = ChannelRepository.syncPublicFeeds(MainActivity.this);
            mainHandler.post(() -> {
                progressSync.setVisibility(View.GONE);
                allChannels = updated;
                if (!isVideoMode) {
                    applyChannelFilter();
                    updateStatusText();
                }
                if (!silent) {
                    String err = ChannelRepository.getLastSyncError(MainActivity.this);
                    String msg = (err != null && !err.isEmpty())
                            ? "Gagal sync online (" + err + "), memakai " + allChannels.size() + " saluran tersimpan"
                            : "Berhasil memperbarui " + allChannels.size() + " saluran";
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void openPlayer(Channel channel) {
        ArrayList<String> ids = new ArrayList<>();
        for (Channel c : filteredChannels) {
            ids.add(c.id);
        }
        if (ids.isEmpty()) ids.add(channel.id);

        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_CHANNEL_ID, channel.id);
        intent.putStringArrayListExtra(PlayerActivity.EXTRA_PLAYLIST_IDS, ids);
        startActivity(intent);
    }

    private void showImportDialog() {
        String[] options = {
                "Pilih File .M3U / .M3U8 dari HP",
                "Import dari URL Playlist M3U",
                "Tempel Teks Playlist M3U",
                "Hapus Semua Playlist Kustom"
        };
        new AlertDialog.Builder(this)
                .setTitle("Kelola Playlist M3U")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        pendingImportAsCustom = false;
                        openFilePicker();
                    } else if (which == 1) {
                        showUrlImportDialog();
                    } else if (which == 2) {
                        showPasteImportDialog();
                    } else if (which == 3) {
                        ChannelRepository.clearCustomPlaylists(this);
                        allChannels = ChannelRepository.getChannels(this);
                        if (!isVideoMode) {
                            applyChannelFilter();
                            updateStatusText();
                        }
                        Toast.makeText(this, "Playlist kustom dihapus", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(Intent.createChooser(intent, "Pilih file .m3u / .m3u8"), REQ_PICK_M3U);
        } catch (Exception e) {
            Toast.makeText(this, "Pengelola file tidak ditemukan", Toast.LENGTH_SHORT).show();
        }
    }

    private void showUrlImportDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dpToPx(18);
        layout.setPadding(pad, dpToPx(8), pad, 0);

        EditText edtUrl = new EditText(this);
        edtUrl.setHint("https://contoh.com/playlist.m3u");
        edtUrl.setSingleLine(true);
        layout.addView(edtUrl);

        CheckBox chkCustom = new CheckBox(this);
        chkCustom.setText("Pisahkan ke kategori Kustom M3U");
        layout.addView(chkCustom);

        new AlertDialog.Builder(this)
                .setTitle("Import dari URL .M3U")
                .setView(layout)
                .setPositiveButton("Import", (d, w) -> {
                    String url = edtUrl.getText().toString().trim();
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        Toast.makeText(this, "URL harus diawali http:// atau https://", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    boolean asCustom = chkCustom.isChecked();
                    progressSync.setVisibility(View.VISIBLE);
                    executor.execute(() -> {
                        try {
                            String body = ChannelRepository.fetchUrl(url);
                            int count = ChannelRepository.importM3uText(MainActivity.this, body, "M3U URL", asCustom);
                            mainHandler.post(() -> {
                                progressSync.setVisibility(View.GONE);
                                allChannels = ChannelRepository.getChannels(MainActivity.this);
                                if (!isVideoMode) {
                                    applyChannelFilter();
                                    updateStatusText();
                                }
                                Toast.makeText(MainActivity.this,
                                        count > 0 ? count + " saluran ditambahkan" : "Tidak ada stream valid",
                                        Toast.LENGTH_SHORT).show();
                            });
                        } catch (Exception e) {
                            mainHandler.post(() -> {
                                progressSync.setVisibility(View.GONE);
                                Toast.makeText(MainActivity.this, "Gagal mengunduh playlist: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                        }
                    });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showPasteImportDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dpToPx(18);
        layout.setPadding(pad, dpToPx(8), pad, 0);

        EditText edtText = new EditText(this);
        edtText.setHint("#EXTM3U\n#EXTINF:-1,Moji TV\nhttps://...");
        edtText.setMinLines(4);
        layout.addView(edtText);

        CheckBox chkCustom = new CheckBox(this);
        chkCustom.setText("Pisahkan ke kategori Kustom M3U");
        layout.addView(chkCustom);

        new AlertDialog.Builder(this)
                .setTitle("Tempel Isi Playlist M3U")
                .setView(layout)
                .setPositiveButton("Simpan", (d, w) -> {
                    String content = edtText.getText().toString();
                    int count = ChannelRepository.importM3uText(this, content, "M3U", chkCustom.isChecked());
                    allChannels = ChannelRepository.getChannels(this);
                    if (!isVideoMode) {
                        applyChannelFilter();
                        updateStatusText();
                    }
                    Toast.makeText(this,
                            count > 0 ? count + " saluran ditambahkan" : "Format M3U tidak terbaca",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_M3U && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            progressSync.setVisibility(View.VISIBLE);
            executor.execute(() -> {
                try {
                    InputStream is = getContentResolver().openInputStream(uri);
                    BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line).append('\n');
                    }
                    br.close();
                    int count = ChannelRepository.importM3uText(MainActivity.this, sb.toString(), "File M3U", pendingImportAsCustom);
                    mainHandler.post(() -> {
                        progressSync.setVisibility(View.GONE);
                        allChannels = ChannelRepository.getChannels(MainActivity.this);
                        if (!isVideoMode) {
                            applyChannelFilter();
                            updateStatusText();
                        }
                        Toast.makeText(MainActivity.this,
                                count > 0 ? count + " saluran berhasil diimpor" : "Tidak ditemukan link stream valid",
                                Toast.LENGTH_LONG).show();
                    });
                } catch (Exception e) {
                    mainHandler.post(() -> {
                        progressSync.setVisibility(View.GONE);
                        Toast.makeText(MainActivity.this, "Gagal membaca file M3U", Toast.LENGTH_SHORT).show();
                    });
                }
            });
        }
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
