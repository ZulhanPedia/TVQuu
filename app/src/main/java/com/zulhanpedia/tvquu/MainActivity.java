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
    private String selectedCategory = "Semua";
    private String searchQuery = "";
    private int textMode = 0; // 0=Normal, 1=Besar (STB), 2=TV Tabung
    private boolean pendingImportAsCustom = false;

    private TextView txtAppTitle;
    private TextView txtSectionHeading;
    private TextView txtStatus;
    private TextView txtEmpty;
    private Button btnTextMode;
    private Button btnSync;
    private Button btnImportM3u;
    private Button btnRefreshLinks;
    private Button navHome;
    private Button navChannels;
    private Button navSports;
    private Button navYoutube;
    private Button navM3u;
    private ProgressBar progressSync;
    private EditText edtSearch;
    private Button btnClearSearch;
    private LinearLayout categoryContainer;
    private RecyclerView recycler;
    private ChannelAdapter adapter;
    private int activeNav = 0; // 0=Beranda, 1=Saluran, 2=Olahraga

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AdGuardDns.init(this);
        setContentView(R.layout.activity_main);

        txtAppTitle = findViewById(R.id.txtAppTitle);
        txtSectionHeading = findViewById(R.id.txtSectionHeading);
        txtStatus = findViewById(R.id.txtStatus);
        txtEmpty = findViewById(R.id.txtEmpty);
        btnTextMode = findViewById(R.id.btnTextMode);
        btnSync = findViewById(R.id.btnSync);
        btnImportM3u = findViewById(R.id.btnImportM3u);
        btnRefreshLinks = findViewById(R.id.btnRefreshLinks);
        navHome = findViewById(R.id.navHome);
        navChannels = findViewById(R.id.navChannels);
        navSports = findViewById(R.id.navSports);
        navYoutube = findViewById(R.id.navYoutube);
        navM3u = findViewById(R.id.navM3u);
        progressSync = findViewById(R.id.progressSync);
        edtSearch = findViewById(R.id.edtSearch);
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
        });
        recycler.setAdapter(adapter);

        applyTextModeUi();
        updateBottomNavUi();

        btnTextMode.setOnClickListener(v -> {
            textMode = (textMode + 1) % 3;
            ChannelRepository.setTextMode(this, textMode);
            applyTextModeUi();
            String label = textMode == 2 ? "Mode TV Tabung (Sangat Besar)" : (textMode == 1 ? "Mode STB (Besar)" : "Mode Normal (HP)");
            Toast.makeText(this, label, Toast.LENGTH_SHORT).show();
        });
        btnSync.setOnClickListener(v -> showMainMenu());
        btnImportM3u.setOnClickListener(v -> showImportDialog());
        btnRefreshLinks.setOnClickListener(v -> runSync(false));

        navHome.setOnClickListener(v -> {
            activeNav = 0;
            selectedCategory = "Semua";
            txtSectionHeading.setText("Daftar Saluran Live");
            updateBottomNavUi();
            buildCategoryButtons();
            applyChannelFilter();
            recycler.scrollToPosition(0);
        });
        navChannels.setOnClickListener(v -> {
            activeNav = 1;
            selectedCategory = "Semua";
            txtSectionHeading.setText("Semua Saluran TV");
            updateBottomNavUi();
            buildCategoryButtons();
            applyChannelFilter();
            recycler.scrollToPosition(0);
        });
        navSports.setOnClickListener(v -> {
            activeNav = 2;
            selectedCategory = "Olahraga";
            txtSectionHeading.setText("Saluran Olahraga");
            updateBottomNavUi();
            buildCategoryButtons();
            applyChannelFilter();
            recycler.scrollToPosition(0);
        });
        navYoutube.setOnClickListener(v -> openYouTubeWeb());
        navM3u.setOnClickListener(v -> showImportDialog());

        btnClearSearch.setOnClickListener(v -> edtSearch.setText(""));

        edtSearch.setOnEditorActionListener((v, actionId, event) -> actionId == EditorInfo.IME_ACTION_SEARCH);

        edtSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                searchQuery = s != null ? s.toString().trim() : "";
                btnClearSearch.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                applyChannelFilter();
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

    private void openYouTubeWeb() {
        Intent i = new Intent(this, YouTubePlayerActivity.class);
        if (!searchQuery.isEmpty() && filteredChannels.isEmpty()) {
            i.putExtra(YouTubePlayerActivity.EXTRA_SEARCH_QUERY, searchQuery);
        }
        startActivity(i);
    }

    private void showMainMenu() {
        boolean dnsOn = AdGuardDns.isEnabled(this);
        String[] items = {
                "Perbarui Daftar Saluran TV Sekarang",
                "DNS AdGuard (dns.adguard.com): " + (dnsOn ? "AKTIF" : "NONAKTIF"),
                "Cek Update Aplikasi (GitHub v" + BuildConfig.VERSION_NAME + ")",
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
                        showImportDialog();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void showAdGuardDnsDialog() {
        boolean currentlyOn = AdGuardDns.isEnabled(this);
        String msg = "Status saat ini: " + (currentlyOn ? "AKTIF" : "NONAKTIF")
                + "\n\nSaat aktif, seluruh koneksi TVQuu (saluran TV, M3U, update GitHub, dan ExoPlayer) otomatis memakai AdGuard DNS (dns.adguard.com) via HTTPS untuk membantu melewati blokir DNS ISP/STB dan memblokir domain iklan/pelacak pihak ketiga.\n\n"
                + "Catatan: Iklan di dalam stream video YouTube tidak dapat dihapus oleh DNS. Untuk DNS Pribadi seluruh HP/STB (Android 9+), tekan 'Atur DNS Android'.";
        new AlertDialog.Builder(this)
                .setTitle("AdGuard DNS (dns.adguard.com)")
                .setMessage(msg)
                .setPositiveButton(currentlyOn ? "Matikan" : "Aktifkan", (d, w) -> {
                    AdGuardDns.setEnabled(this, !currentlyOn);
                    updateStatusText();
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

    private void updateBottomNavUi() {
        navHome.setTextColor(activeNav == 0 ? 0xFFE11D48 : 0xFF94A3B8);
        navChannels.setTextColor(activeNav == 1 ? 0xFFE11D48 : 0xFF94A3B8);
        navSports.setTextColor(activeNav == 2 ? 0xFFE11D48 : 0xFF94A3B8);
        navYoutube.setTextColor(0xFF94A3B8);
        navM3u.setTextColor(0xFF94A3B8);
    }

    private void applyTextModeUi() {
        String label = textMode == 2 ? "TV Tabung" : (textMode == 1 ? "Besar" : "Teks");
        btnTextMode.setText(label);

        float titleSp = textMode == 2 ? 24f : (textMode == 1 ? 22f : 20f);
        float headingSp = textMode == 2 ? 26f : (textMode == 1 ? 24f : 22f);
        float statusSp = textMode == 2 ? 14f : (textMode == 1 ? 13f : 12.5f);
        float btnSp = textMode == 2 ? 14.5f : (textMode == 1 ? 13f : 12f);
        float searchSp = textMode == 2 ? 17f : (textMode == 1 ? 15f : 13.5f);

        txtAppTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, titleSp);
        txtSectionHeading.setTextSize(TypedValue.COMPLEX_UNIT_SP, headingSp);
        txtStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, statusSp);
        btnTextMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        btnSync.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        btnImportM3u.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        btnRefreshLinks.setTextSize(TypedValue.COMPLEX_UNIT_SP, btnSp);
        edtSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, searchSp);

        int btnHeight = dpToPx(textMode == 2 ? 46 : (textMode == 1 ? 42 : 36));
        btnTextMode.getLayoutParams().height = btnHeight;
        btnSync.getLayoutParams().height = btnHeight;
        btnImportM3u.getLayoutParams().height = btnHeight;
        btnRefreshLinks.getLayoutParams().height = dpToPx(textMode == 2 ? 48 : 42);

        recycler.setLayoutManager(new GridLayoutManager(this, computeSpanCount()));
        adapter.setTextMode(textMode);
        buildCategoryButtons();
    }

    private void buildCategoryButtons() {
        categoryContainer.removeAllViews();
        int padH = dpToPx(textMode == 2 ? 18 : 14);
        int padV = dpToPx(textMode == 2 ? 10 : 7);
        int marginEnd = dpToPx(textMode == 2 ? 8 : 7);
        int height = dpToPx(textMode == 2 ? 46 : (textMode == 1 ? 40 : 36));
        float textSp = textMode == 2 ? 15f : (textMode == 1 ? 13.5f : 12.5f);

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
            btn.setBackgroundResource(active ? R.drawable.bg_chip_selected : R.drawable.bg_chip_dark);
            btn.setTextColor(active ? 0xFF090C11 : 0xFFCBD5E1);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, height);
            lp.setMarginEnd(marginEnd);
            btn.setLayoutParams(lp);

            btn.setOnClickListener(v -> {
                selectedCategory = cat;
                if ("Olahraga".equals(cat)) activeNav = 2;
                else if (activeNav == 2) activeNav = 1;
                updateBottomNavUi();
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
        String dnsTag = AdGuardDns.isEnabled(this) ? " · AdGuard DNS" : "";
        txtStatus.setText(allChannels.size() + " saluran tersedia · Auto-failover" + dnsTag + " · v" + BuildConfig.VERSION_NAME);
    }

    private void runSync(boolean silent) {
        progressSync.setVisibility(View.VISIBLE);
        if (!silent) {
            txtStatus.setText("Memperbarui saluran lokal Indonesia & olahraga...");
        }
        executor.execute(() -> {
            List<Channel> updated = ChannelRepository.syncPublicFeeds(MainActivity.this);
            mainHandler.post(() -> {
                progressSync.setVisibility(View.GONE);
                allChannels = updated;
                applyChannelFilter();
                updateStatusText();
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
                        applyChannelFilter();
                        updateStatusText();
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
                                applyChannelFilter();
                                updateStatusText();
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
                    applyChannelFilter();
                    updateStatusText();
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
                        applyChannelFilter();
                        updateStatusText();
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
