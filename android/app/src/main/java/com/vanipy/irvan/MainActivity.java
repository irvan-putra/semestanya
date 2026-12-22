package com.vanipy.irvan;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * The whole app is the offline "world map" from irvan's index.html, bundled as
 * a WebView asset. Pinch to zoom, drag to pan, tap a place for its card.
 * Links in a card open in the browser app, never inside the map, so the app
 * itself needs no network permission.
 */
public class MainActivity extends Activity {
    private WebView web;

    /**
     * Test seam: how a link leaves the map. The app starts the browser; a JVM test can make that
     * fail, which is the case the catch exists for.
     */
    interface Launcher { void open(Activity from, Intent intent); }
    static Launcher openExternal = (from, intent) -> from.startActivity(intent);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); // pan/zoom and the detail cards are script-driven
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false); // pinch only, no on-screen buttons
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true); // start fit-to-screen
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("file".equals(uri.getScheme())) {
                    return false; // the bundled map itself
                }
                try {
                    openExternal.open(MainActivity.this, new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) {
                    // no browser installed: the link simply does nothing
                }
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/map.html");
    }

    @Override
    public void onBackPressed() {
        // onCreate assigns the WebView before Back can be pressed, so there is no null state here.
        if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
