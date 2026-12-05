package app.museprofiles;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * One profile's browser screen. Each concrete subclass runs in its OWN
 * process (see AndroidManifest) and points WebView at its OWN data
 * directory, so cookies and storage are fully isolated per profile.
 *
 * The user signs in manually inside this WebView. The app never reads,
 * exports, or transmits cookies or session data anywhere.
 */
public abstract class BaseWebActivity extends Activity {

    public static final String EXTRA_LABEL = "label";
    private static final String HOME_URL = "https://muse.ai";

    // Current Chrome-for-Android UA, deliberately without the "; wv"
    // WebView marker so sites treat it as a regular Chrome browser.
    private static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.6778.104 Mobile Safari/537.36";

    // Per-process guard: the suffix may only be set once per process.
    private static boolean sSuffixSet = false;

    private WebView webView;

    /** Profile slot 0..9, unique per subclass/process. */
    protected abstract int getSlot();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Must run before any WebView exists in this process.
        if (!sSuffixSet) {
            WebView.setDataDirectorySuffix("profile_" + getSlot());
            sSuffixSet = true;
        }

        String label = getIntent().getStringExtra(EXTRA_LABEL);
        if (label == null) label = "Profile " + (getSlot() + 1);

        // --- Toolbar ---
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(8), dp(4), dp(8), dp(4));

        TextView title = new TextView(this);
        title.setText(label);
        title.setTextSize(16);
        bar.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button reload = new Button(this);
        reload.setText("Reload");
        reload.setOnClickListener(v -> {
            if (webView != null) webView.reload();
        });
        bar.addView(reload);

        Button switchProfile = new Button(this);
        switchProfile.setText("Switch profile");
        switchProfile.setOnClickListener(v -> finish());
        bar.addView(switchProfile);

        root.addView(bar);

        // --- WebView ---
        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setUserAgentString(USER_AGENT);
        settings.setAllowFileAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    return false; // load inside this profile's WebView
                }
                // Non-web schemes (mailto:, intent:, tel:, ...) go to the OS.
                try {
                    Intent intent;
                    if (url.startsWith("intent://")) {
                        intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                    } else {
                        intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    }
                    startActivity(intent);
                } catch (Exception ignored) {
                    // No handler — stay put.
                }
                return true;
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(HOME_URL);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) webView.onPause();
        // Persist cookies to this profile's own storage.
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            ViewGroup parent = (ViewGroup) webView.getParent();
            if (parent != null) parent.removeView(webView);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
