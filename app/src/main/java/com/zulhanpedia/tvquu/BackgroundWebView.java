package com.zulhanpedia.tvquu;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.webkit.WebView;

/**
 * WebView khusus ala Brave Browser:
 * Mengabaikan perubahan visibilitas jendela (GONE / INVISIBLE) agar JavaScript
 * dan pemutaran audio/video YouTube tetap berjalan lancar saat aplikasi di-minimize
 * atau layar HP dimatikan.
 */
public class BackgroundWebView extends WebView {
    private boolean keepAliveInBackground = true;

    public BackgroundWebView(Context context) {
        super(context);
    }

    public BackgroundWebView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public BackgroundWebView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setKeepAliveInBackground(boolean enabled) {
        this.keepAliveInBackground = enabled;
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        if (keepAliveInBackground && (visibility == View.GONE || visibility == View.INVISIBLE)) {
            super.onWindowVisibilityChanged(View.VISIBLE);
            return;
        }
        super.onWindowVisibilityChanged(visibility);
    }
}
