package com.zulhanpedia.tvquu;

import android.annotation.SuppressLint;
import android.os.Build;
import android.os.Bundle;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayInputStream;

public class YouTubePlayerActivity extends AppCompatActivity {
    public static final String EXTRA_VIDEO_ID = "extra_yt_video_id";
    public static final String EXTRA_TITLE = "extra_yt_title";

    private WebView webView;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AdGuardDns.init(this);
        setContentView(R.layout.activity_youtube_player);

        String videoId = getIntent().getStringExtra(EXTRA_VIDEO_ID);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String safeId = VideoRepository.extractYouTubeId(videoId);

        if (safeId == null) {
            Toast.makeText(this, "ID video YouTube tidak valid", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        Button btnBack = findViewById(R.id.btnYtBack);
        TextView txtTitle = findViewById(R.id.txtYtTitle);
        txtTitle.setText(title != null && !title.isEmpty() ? title : "YouTube Embed");
        btnBack.setOnClickListener(v -> finish());

        webView = findViewById(R.id.ytWebView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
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
                        String host = android.net.Uri.parse(url).getHost();
                        if (AdGuardDns.isBlockedTrackerHost(host)) {
                            return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                        }
                    } catch (Exception ignored) {
                    }
                }
                return super.shouldInterceptRequest(view, url);
            }
        });

        String embedUrl = "https://www.youtube-nocookie.com/embed/" + safeId + "?autoplay=1&rel=0&modestbranding=1&playsinline=1";
        String html = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>html,body{margin:0;padding:0;background:#000;width:100%;height:100%;overflow:hidden;}"
                + "iframe{width:100%;height:100%;border:0;}</style></head><body>"
                + "<iframe src='" + embedUrl + "' allow='autoplay; encrypted-media; fullscreen' allowfullscreen></iframe>"
                + "</body></html>";

        webView.loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "utf-8", null);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
