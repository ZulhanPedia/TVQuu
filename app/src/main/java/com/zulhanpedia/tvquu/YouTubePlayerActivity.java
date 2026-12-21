package com.zulhanpedia.tvquu;

import android.annotation.SuppressLint;
import android.app.PictureInPictureParams;
import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Rational;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayInputStream;
import java.net.URLEncoder;

/**
 * Browser web YouTube langsung (tanpa login & tanpa API Key):
 * - Mode HP: https://m.youtube.com
 * - Mode TV (STB/Remote): https://www.youtube.com/tv
 * Dilengkapi filter AdGuard DNS untuk domain iklan/pelacak pihak ketiga,
 * tombol Beranda/Muat/Mini (PiP)/Mode TV, dan dukungan video layar penuh HTML5.
 */
public class YouTubePlayerActivity extends AppCompatActivity {
    public static final String EXTRA_SEARCH_QUERY = "extra_yt_search_query";

    private static final String PREF_NAME = "tvquu_youtube_web_v1";
    private static final String KEY_TV_MODE = "use_tv_mode";

    private static final String URL_MOBILE = "https://m.youtube.com";
    private static final String URL_TV = "https://www.youtube.com/tv";

    private static final String UA_MOBILE =
            "Mozilla/5.0 (Linux; Android 11; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
    private static final String UA_TV =
            "Mozilla/5.0 (Linux; Tizen 6.0; SMART-TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/108.0.5359.1 Chrome/108.0.0.0 TV Safari/537.36";

    private WebView webView;
    private LinearLayout mainContainer;
    private LinearLayout topBar;
    private FrameLayout fullscreenContainer;
    private ProgressBar progressBar;
    private TextView txtTitle;
    private Button btnMode;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private boolean isTvMode = false;

    private SharedPreferences prefs() {
        return getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AdGuardDns.init(this);
        setContentView(R.layout.activity_youtube_player);

        mainContainer = findViewById(R.id.ytMainContainer);
        topBar = findViewById(R.id.ytTopBar);
        fullscreenContainer = findViewById(R.id.ytFullscreenContainer);
        progressBar = findViewById(R.id.ytProgress);
        txtTitle = findViewById(R.id.txtYtTitle);
        btnMode = findViewById(R.id.btnYtMode);
        Button btnBack = findViewById(R.id.btnYtBack);
        Button btnHome = findViewById(R.id.btnYtHome);
        Button btnReload = findViewById(R.id.btnYtReload);
        Button btnPip = findViewById(R.id.btnYtPip);

        boolean defaultTv = detectIsTvOrStb();
        isTvMode = prefs().getBoolean(KEY_TV_MODE, defaultTv);

        webView = findViewById(R.id.ytWebView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        }

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (isInPipMode() || newProgress >= 100) {
                    progressBar.setVisibility(View.GONE);
                } else {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                }
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                mainContainer.setVisibility(View.GONE);
                fullscreenContainer.setVisibility(View.VISIBLE);
                fullscreenContainer.addView(view);
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                hideSystemUi();
            }

            @Override
            public void onHideCustomView() {
                exitFullscreenView();
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request != null && request.getUrl() != null) {
                    String scheme = request.getUrl().getScheme();
                    if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                        return false;
                    }
                    return true;
                }
                return false;
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    return false;
                }
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request != null && request.getUrl() != null && AdGuardDns.isBlockedTrackerHost(request.getUrl().getHost())) {
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            @SuppressWarnings("deprecation")
            public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
                if (url != null) {
                    try {
                        String host = Uri.parse(url).getHost();
                        if (AdGuardDns.isBlockedTrackerHost(host)) {
                            return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                        }
                    } catch (Exception ignored) {
                    }
                }
                return super.shouldInterceptRequest(view, url);
            }
        });

        btnBack.setOnClickListener(v -> finish());
        btnHome.setOnClickListener(v -> loadHomeUrl());
        btnReload.setOnClickListener(v -> webView.reload());
        btnPip.setOnClickListener(v -> enterPipMode(true));
        btnMode.setOnClickListener(v -> {
            isTvMode = !isTvMode;
            prefs().edit().putBoolean(KEY_TV_MODE, isTvMode).apply();
            applyModeSettings();
            loadHomeUrl();
            Toast.makeText(this, isTvMode ? "Beralih ke YouTube Mode TV (STB)" : "Beralih ke YouTube Mode HP", Toast.LENGTH_SHORT).show();
        });

        applyModeSettings();

        String query = getIntent().getStringExtra(EXTRA_SEARCH_QUERY);
        if (query != null && !query.trim().isEmpty()) {
            try {
                String encoded = URLEncoder.encode(query.trim(), "UTF-8");
                webView.loadUrl("https://m.youtube.com/results?search_query=" + encoded);
                return;
            } catch (Exception ignored) {
            }
        }
        loadHomeUrl();
    }

    private boolean supportsPip() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    private boolean isInPipMode() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
    }

    private void enterPipMode(boolean showFallbackToast) {
        if (supportsPip()) {
            try {
                if (topBar != null) topBar.setVisibility(View.GONE);
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                PictureInPictureParams params = new PictureInPictureParams.Builder()
                        .setAspectRatio(new Rational(16, 9))
                        .build();
                enterPictureInPictureMode(params);
            } catch (Exception e) {
                if (topBar != null && customView == null) topBar.setVisibility(View.VISIBLE);
                if (showFallbackToast) {
                    Toast.makeText(this, "Tidak dapat membuka Mode Mini saat ini", Toast.LENGTH_SHORT).show();
                }
            }
        } else if (showFallbackToast) {
            Toast.makeText(this, "Mode Mini (PiP) tersedia di Android 8.0 ke atas", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!isFinishing() && !isInPipMode() && supportsPip()) {
            enterPipMode(false);
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            if (topBar != null) topBar.setVisibility(View.GONE);
            if (progressBar != null) progressBar.setVisibility(View.GONE);
        } else {
            if (topBar != null && customView == null) topBar.setVisibility(View.VISIBLE);
            if (customView != null) {
                hideSystemUi();
            } else {
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            }
        }
    }

    private void applyModeSettings() {
        webView.getSettings().setUserAgentString(isTvMode ? UA_TV : UA_MOBILE);
        txtTitle.setText(isTvMode ? "YouTube · Mode TV" : "YouTube · Mode HP");
        btnMode.setText(isTvMode ? "Mode HP" : "Mode TV");
    }

    private void loadHomeUrl() {
        webView.loadUrl(isTvMode ? URL_TV : URL_MOBILE);
    }

    private boolean detectIsTvOrStb() {
        UiModeManager uiModeManager = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        if (uiModeManager != null && uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true;
        }
        return false;
    }

    private void exitFullscreenView() {
        if (customView == null) return;
        fullscreenContainer.removeView(customView);
        fullscreenContainer.setVisibility(View.GONE);
        mainContainer.setVisibility(View.VISIBLE);
        if (topBar != null && !isInPipMode()) {
            topBar.setVisibility(View.VISIBLE);
        }
        customView = null;
        if (customViewCallback != null) {
            customViewCallback.onCustomViewHidden();
            customViewCallback = null;
        }
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            exitFullscreenView();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null && !isInPipMode()) {
            webView.onPause();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (webView != null && !isInPipMode()) {
            webView.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
        if (topBar != null && !isInPipMode() && customView == null) {
            topBar.setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onDestroy() {
        exitFullscreenView();
        if (webView != null) {
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
