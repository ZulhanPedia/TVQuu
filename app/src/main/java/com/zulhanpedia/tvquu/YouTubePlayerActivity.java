package com.zulhanpedia.tvquu;

import android.annotation.SuppressLint;
import android.app.AppOpsManager;
import android.app.PictureInPictureParams;
import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.util.Rational;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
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
 * Browser web YouTube langsung ala Brave Browser (tanpa login & tanpa API Key):
 * - Mode HP: https://m.youtube.com
 * - Mode TV (STB/Remote): https://www.youtube.com/tv
 * - Background Playback ON otomatis (BackgroundWebView + Foreground Service + patch anti-visibilitychange)
 * - PiP (Mode Mini) murni video: mengisolasi elemen <video> layar penuh tanpa header/tombol "Buka Aplikasi"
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

    // Skrip ala Brave: mencegah YouTube menghentikan video saat app di-minimize + lapor status/rasio video
    private static final String BG_PLAY_PATCH_JS =
            "(function(){" +
                    "if(window.__tvquuBgPatch){return;}" +
                    "window.__tvquuBgPatch=true;" +
                    "try{Object.defineProperty(document,'hidden',{get:function(){return false;},configurable:true});}catch(e){}" +
                    "try{Object.defineProperty(document,'webkitHidden',{get:function(){return false;},configurable:true});}catch(e){}" +
                    "try{Object.defineProperty(document,'visibilityState',{get:function(){return 'visible';},configurable:true});}catch(e){}" +
                    "try{Object.defineProperty(document,'webkitVisibilityState',{get:function(){return 'visible';},configurable:true});}catch(e){}" +
                    "var block=function(e){e.stopImmediatePropagation();};" +
                    "['visibilitychange','webkitvisibilitychange','pagehide','freeze'].forEach(function(ev){" +
                    "try{document.addEventListener(ev,block,true);window.addEventListener(ev,block,true);}catch(e){}" +
                    "});" +
                    "window.__tvquuFindVideo=function(){" +
                    "var vs=document.querySelectorAll('video');" +
                    "var best=null,bestScore=-1;" +
                    "for(var i=0;i<vs.length;i++){" +
                    "var v=vs[i];" +
                    "var score=0;" +
                    "if(!v.paused&&!v.ended)score+=1000000;" +
                    "if(v.readyState>=2)score+=100000;" +
                    "score+=(v.videoWidth||0)*(v.videoHeight||0);" +
                    "if(score>bestScore){bestScore=score;best=v;}" +
                    "}" +
                    "return best;" +
                    "};" +
                    "setInterval(function(){" +
                    "try{" +
                    "if(!window.TVQuuBg)return;" +
                    "var v=window.__tvquuFindVideo();" +
                    "var playing=!!(v&&!v.paused&&!v.ended);" +
                    "var w=(v&&v.videoWidth>0)?v.videoWidth:16;" +
                    "var h=(v&&v.videoHeight>0)?v.videoHeight:9;" +
                    "window.TVQuuBg.updateState(playing,w,h);" +
                    "}catch(e){}" +
                    "},700);" +
                    "try{if(window.navigator&&navigator.mediaSession&&navigator.mediaSession.setActionHandler){" +
                    "navigator.mediaSession.setActionHandler('play',function(){var v=window.__tvquuFindVideo();if(v)v.play();});" +
                    "}}catch(e){}" +
                    "})();";

    // Mengisolasi elemen <video> menjadi pas penuh ke layar PiP (tanpa zoom/crop & tanpa MutationObserver storm)
    private static final String ENTER_PIP_CSS_JS =
            "(function(){" +
                    "var v=window.__tvquuFindVideo?window.__tvquuFindVideo():document.querySelector('video');" +
                    "if(!v)return;" +
                    "var vp=document.querySelector('meta[name=viewport]');" +
                    "if(vp&&window.__tvquuOrigVp===undefined){" +
                    "window.__tvquuOrigVp=vp.getAttribute('content')||'';" +
                    "vp.setAttribute('content','width=device-width,initial-scale=1.0,maximum-scale=1.0,minimum-scale=1.0,user-scalable=no');" +
                    "}" +
                    "document.documentElement.classList.add('tvquu-pip-active');" +
                    "var st=document.getElementById('tvquu-pip-style');" +
                    "if(!st){" +
                    "st=document.createElement('style');" +
                    "st.id='tvquu-pip-style';" +
                    "st.textContent='" +
                    "html.tvquu-pip-active,html.tvquu-pip-active body{position:fixed!important;top:0!important;left:0!important;right:0!important;bottom:0!important;width:100%!important;height:100%!important;background:#000!important;overflow:hidden!important;margin:0!important;padding:0!important;}" +
                    "html.tvquu-pip-active .tvquu-pip-anc{position:static!important;transform:none!important;filter:none!important;perspective:none!important;contain:none!important;overflow:visible!important;z-index:auto!important;background:#000!important;margin:0!important;padding:0!important;opacity:1!important;visibility:visible!important;}" +
                    "html.tvquu-pip-active .tvquu-pip-hide{display:none!important;visibility:hidden!important;opacity:0!important;pointer-events:none!important;}" +
                    "html.tvquu-pip-active .ytp-chrome-top,html.tvquu-pip-active .ytp-chrome-bottom,html.tvquu-pip-active .ytp-watermark,html.tvquu-pip-active .ytp-pause-overlay,html.tvquu-pip-active ytm-mobile-topbar-renderer,html.tvquu-pip-active ytm-pivot-bar-renderer,html.tvquu-pip-active ytm-custom-control,html.tvquu-pip-active .player-controls-content,html.tvquu-pip-active .mobile-topbar-header,html.tvquu-pip-active #header-bar,html.tvquu-pip-active [class*=app-banner],html.tvquu-pip-active [class*=upsell]{display:none!important;}" +
                    "html.tvquu-pip-active video[data-tvquu-pip=1]{position:fixed!important;top:0!important;left:0!important;right:0!important;bottom:0!important;width:100%!important;height:100%!important;min-width:0!important;min-height:0!important;max-width:100%!important;max-height:100%!important;margin:0!important;padding:0!important;background:#000!important;object-fit:contain!important;object-position:center center!important;transform:none!important;z-index:2147483647!important;visibility:visible!important;opacity:1!important;display:block!important;}" +
                    "';" +
                    "document.head.appendChild(st);" +
                    "}" +
                    "if(v.getAttribute('data-tvquu-pip')!=='1'){" +
                    "var prev=document.querySelectorAll('video[data-tvquu-pip]');" +
                    "for(var p=0;p<prev.length;p++){prev[p].removeAttribute('data-tvquu-pip');}" +
                    "var oldAnc=document.querySelectorAll('.tvquu-pip-anc');" +
                    "for(var a=0;a<oldAnc.length;a++){oldAnc[a].classList.remove('tvquu-pip-anc');}" +
                    "var oldHide=document.querySelectorAll('.tvquu-pip-hide');" +
                    "for(var h=0;h<oldHide.length;h++){oldHide[h].classList.remove('tvquu-pip-hide');}" +
                    "v.setAttribute('data-tvquu-pip','1');" +
                    "var cur=v.parentNode;" +
                    "while(cur&&cur.nodeType===1){" +
                    "if(cur!==document.body&&cur!==document.documentElement){cur.classList.add('tvquu-pip-anc');}" +
                    "if(cur.parentNode){" +
                    "var sibs=cur.parentNode.children;" +
                    "for(var s=0;s<sibs.length;s++){" +
                    "var sib=sibs[s];" +
                    "if(sib!==cur&&sib.tagName!=='SCRIPT'&&sib.tagName!=='STYLE'&&!sib.classList.contains('tvquu-pip-anc')){" +
                    "sib.classList.add('tvquu-pip-hide');" +
                    "}" +
                    "}" +
                    "}" +
                    "if(cur===document.body)break;" +
                    "cur=cur.parentNode;" +
                    "}" +
                    "}" +
                    "try{window.scrollTo(0,0);}catch(e){}" +
                    "})();";

    private static final String EXIT_PIP_CSS_JS =
            "(function(){" +
                    "document.documentElement.classList.remove('tvquu-pip-active');" +
                    "var st=document.getElementById('tvquu-pip-style');" +
                    "if(st&&st.parentNode)st.parentNode.removeChild(st);" +
                    "var vp=document.querySelector('meta[name=viewport]');" +
                    "if(vp&&window.__tvquuOrigVp!==undefined){" +
                    "if(window.__tvquuOrigVp)vp.setAttribute('content',window.__tvquuOrigVp);" +
                    "window.__tvquuOrigVp=undefined;" +
                    "}" +
                    "var prev=document.querySelectorAll('video[data-tvquu-pip]');" +
                    "for(var p=0;p<prev.length;p++){prev[p].removeAttribute('data-tvquu-pip');}" +
                    "var oldAnc=document.querySelectorAll('.tvquu-pip-anc');" +
                    "for(var a=0;a<oldAnc.length;a++){oldAnc[a].classList.remove('tvquu-pip-anc');}" +
                    "var oldHide=document.querySelectorAll('.tvquu-pip-hide');" +
                    "for(var h=0;h<oldHide.length;h++){oldHide[h].classList.remove('tvquu-pip-hide');}" +
                    "})();";

    private static final String BG_KEEP_PLAYING_JS =
            "(function(){" +
                    "var v=window.__tvquuFindVideo?window.__tvquuFindVideo():document.querySelector('video');" +
                    "if(!v||v.ended){return;}" +
                    "window.__tvquuBgResume=true;" +
                    "[250,1200].forEach(function(ms){" +
                    "setTimeout(function(){" +
                    "if(!window.__tvquuBgResume){return;}" +
                    "try{if(v.paused&&!v.ended){v.play();}}catch(e){}" +
                    "},ms);" +
                    "});" +
                    "})();";

    private static final String PAUSE_ALL_MEDIA_JS =
            "(function(){window.__tvquuBgResume=false;var vs=document.querySelectorAll('video,audio');for(var i=0;i<vs.length;i++){try{vs[i].pause();}catch(e){}}})();";

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private BackgroundWebView webView;
    private LinearLayout mainContainer;
    private LinearLayout topBar;
    private FrameLayout fullscreenContainer;
    private ProgressBar progressBar;
    private TextView txtTitle;
    private Button btnMode;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private boolean isTvMode = false;
    private String currentVideoTitle = "YouTube TVQuu";

    private volatile boolean isVideoPlaying = false;
    private volatile int videoWidth = 16;
    private volatile int videoHeight = 9;
    private boolean wasInPip = false;

    public class TvQuuBgBridge {
        @JavascriptInterface
        public void updateState(boolean playing, int w, int h) {
            isVideoPlaying = playing;
            if (w > 0 && h > 0 && (w != videoWidth || h != videoHeight)) {
                videoWidth = w;
                videoHeight = h;
                if (isInPipMode() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    uiHandler.post(() -> {
                        if (isInPipMode() && !isFinishing()) {
                            try {
                                setPictureInPictureParams(new PictureInPictureParams.Builder()
                                        .setAspectRatio(getSafeAspectRatio())
                                        .build());
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            }
        }
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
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
        webView.setKeepAliveInBackground(true);
        webView.setLayerType(View.LAYER_TYPE_NONE, null);
        webView.setBackgroundColor(Color.BLACK);
        webView.addJavascriptInterface(new TvQuuBgBridge(), "TVQuuBg");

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
            public void onReceivedTitle(WebView view, String title) {
                super.onReceivedTitle(view, title);
                if (title != null && !title.trim().isEmpty()) {
                    currentVideoTitle = title.replace(" - YouTube", "").trim();
                    if (currentVideoTitle.isEmpty()) currentVideoTitle = "YouTube TVQuu";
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
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                injectBackgroundPatch(view);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectBackgroundPatch(view);
            }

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
        registerStopListener();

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

    private void registerStopListener() {
        MediaPlaybackService.setStopListener(() -> runOnUiThread(() -> {
            if (webView != null) {
                evalJs(webView, PAUSE_ALL_MEDIA_JS);
            }
        }));
    }

    private void injectBackgroundPatch(WebView view) {
        if (view != null) {
            evalJs(view, BG_PLAY_PATCH_JS);
        }
    }

    private void evalJs(WebView view, String js) {
        if (view == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                view.evaluateJavascript(js, null);
            } else {
                view.loadUrl("javascript:" + js);
            }
        } catch (Exception ignored) {
        }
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

    private Rational getSafeAspectRatio() {
        int w = videoWidth > 0 ? videoWidth : 16;
        int h = videoHeight > 0 ? videoHeight : 9;
        float ratio = (float) w / (float) h;
        if (ratio > 2.35f) return new Rational(235, 100);
        if (ratio < 0.45f) return new Rational(45, 100);
        return new Rational(w, h);
    }

    private void enterPureVideoPipVisual() {
        if (topBar != null) topBar.setVisibility(View.GONE);
        if (progressBar != null) progressBar.setVisibility(View.GONE);
        if (webView != null && customView == null) {
            evalJs(webView, ENTER_PIP_CSS_JS);
        }
    }

    private void exitPureVideoPipVisual() {
        if (webView != null) {
            evalJs(webView, EXIT_PIP_CSS_JS);
        }
        if (topBar != null && customView == null) {
            topBar.setVisibility(View.VISIBLE);
        }
    }

    private void keepPlayingInBackground() {
        if (webView != null) {
            injectBackgroundPatch(webView);
            evalJs(webView, BG_KEEP_PLAYING_JS);
        }
        registerStopListener();
        MediaPlaybackService.start(
                this,
                currentVideoTitle,
                "YouTube berjalan di latar belakang · Ketuk untuk kembali",
                "youtube"
        );
    }

    private void enterPipMode(boolean showFallbackToast) {
        keepPlayingInBackground();
        if (supportsPip()) {
            try {
                if (topBar != null) topBar.setVisibility(View.GONE);
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                PictureInPictureParams params = new PictureInPictureParams.Builder()
                        .setAspectRatio(getSafeAspectRatio())
                        .build();
                boolean entered = enterPictureInPictureMode(params);
                if (!entered) {
                    exitPureVideoPipVisual();
                    if (showFallbackToast) {
                        Toast.makeText(this, "YouTube tetap berjalan di latar belakang", Toast.LENGTH_SHORT).show();
                    }
                }
            } catch (Throwable e) {
                exitPureVideoPipVisual();
                if (showFallbackToast) {
                    Toast.makeText(this, "YouTube tetap berjalan di latar belakang", Toast.LENGTH_SHORT).show();
                }
            }
        } else if (showFallbackToast) {
            Toast.makeText(this, "YouTube tetap berjalan di latar belakang", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!isFinishing() && (isVideoPlaying || customView != null)) {
            if (!isInPipMode() && supportsPip()) {
                enterPipMode(false);
            } else {
                keepPlayingInBackground();
            }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            wasInPip = true;
            if (webView != null) {
                webView.onResume();
                webView.resumeTimers();
            }
            enterPureVideoPipVisual();
            if (webView != null) {
                injectBackgroundPatch(webView);
                uiHandler.postDelayed(() -> {
                    if (isInPipMode() && webView != null && customView == null) {
                        webView.onResume();
                        webView.resumeTimers();
                        evalJs(webView, ENTER_PIP_CSS_JS);
                    }
                }, 220);
            }
        } else {
            exitPureVideoPipVisual();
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
        if (isFinishing()) {
            MediaPlaybackService.stop(this);
            if (webView != null) webView.onPause();
        } else if (isInPipMode() && webView != null) {
            webView.onResume();
            webView.resumeTimers();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (isFinishing() || (wasInPip && !isInPipMode() && isScreenOn())) {
            MediaPlaybackService.stop(this);
            if (webView != null) {
                evalJs(webView, PAUSE_ALL_MEDIA_JS);
                webView.onPause();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        wasInPip = false;
        registerStopListener();
        MediaPlaybackService.stop(this);
        if (!isInPipMode()) {
            exitPureVideoPipVisual();
        }
        if (webView != null) {
            evalJs(webView, "window.__tvquuBgResume=false;");
            webView.onResume();
            injectBackgroundPatch(webView);
        }
    }

    @Override
    protected void onDestroy() {
        MediaPlaybackService.setStopListener(null);
        MediaPlaybackService.stop(this);
        uiHandler.removeCallbacksAndMessages(null);
        exitFullscreenView();
        if (webView != null) {
            webView.setKeepAliveInBackground(false);
            evalJs(webView, PAUSE_ALL_MEDIA_JS);
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
