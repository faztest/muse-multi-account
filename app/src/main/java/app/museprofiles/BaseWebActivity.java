package app.museprofiles;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * One profile's browser screen. Each concrete subclass runs in its OWN
 * process (see AndroidManifest) and points WebView at its OWN data
 * directory, so cookies and storage are fully isolated per profile.
 *
 * The user signs in manually inside this WebView. The app never reads,
 * exports, or transmits cookies or session data anywhere.
 *
 * v3 changes:
 *  - User agent: v1/v2 hardcoded a fake "Pixel 8 Pro / Chrome 131" UA.
 *    Following the MIT-licensed seekstars306/muse-launcher reference, we
 *    now take the device's REAL default WebView UA and only strip the
 *    "; wv" and "Version/x.y" WebView markers, so muse.ai sees the true
 *    device/Android/engine and serves the correct mobile shell (the fake
 *    UA made the chat layout render wider than the screen and broke the
 *    Chats drawer).
 *  - Fullscreen: status/navigation bars hidden (immersive sticky), and
 *    the app chrome is a slim top strip — profile name plus a single
 *    Menu button (Reload / Home / Switch profile).
 *  - onPageFinished normalizes the page viewport meta to device width.
 *
 * v2 completeness (kept): file chooser with normalized MIME + ClipData
 * parsing, mic/camera permission bridge, popup folding, downloads via
 * DownloadManager with this profile's cookies, wide viewport settings.
 */
public abstract class BaseWebActivity extends Activity {

    public static final String EXTRA_LABEL = "label";
    public static final String EXTRA_ROLE = "role";
    private static final String HOME_URL = "https://muse.ai";

    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_WEB_PERMISSIONS = 1002;

    // Per-process guard: the suffix may only be set once per process.
    private static boolean sSuffixSet = false;

    private WebView webView;
    private String userAgent;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest pendingPermissionRequest;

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

        // --- Fullscreen (immersive; system bars return on edge swipe) ---
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);

        String label = getIntent().getStringExtra(EXTRA_LABEL);
        if (label == null) label = "Profile " + (getSlot() + 1);
        String role = getIntent().getStringExtra(EXTRA_ROLE);
        if (role != null && !role.isEmpty()) label = label + " · " + role;

        // --- Slim top strip: profile name + one Menu button ---
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(10), dp(2), dp(4), dp(2));

        TextView title = new TextView(this);
        title.setText(label);
        title.setTextSize(13);
        bar.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button menuButton = new Button(this);
        menuButton.setText("Menu");
        menuButton.setTextSize(12);
        menuButton.setOnClickListener(v -> showMenu(v));
        bar.addView(menuButton);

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
        // Real device UA with only the WebView markers stripped.
        String defaultUa = settings.getUserAgentString();
        if (defaultUa != null) {
            userAgent = defaultUa.replace("; wv", "")
                    .replaceAll("\\s*Version/[\\d.]+", "");
            settings.setUserAgentString(userAgent);
        }
        settings.setAllowFileAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        webView.setWebChromeClient(new WebChromeClient() {

            @Override
            public boolean onShowFileChooser(WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType(resolveChooserMimeType(
                        params != null ? params.getAcceptTypes() : null));
                if (params != null && params.getMode()
                        == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                try {
                    startActivityForResult(
                            Intent.createChooser(intent, "Choose file"),
                            REQ_FILE_CHOOSER);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                List<String> needed = new ArrayList<>();
                for (String resource : request.getResources()) {
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)
                            && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                                    != PackageManager.PERMISSION_GRANTED) {
                        needed.add(Manifest.permission.RECORD_AUDIO);
                    } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)
                            && checkSelfPermission(Manifest.permission.CAMERA)
                                    != PackageManager.PERMISSION_GRANTED) {
                        needed.add(Manifest.permission.CAMERA);
                    }
                }
                if (needed.isEmpty()) {
                    request.grant(request.getResources());
                } else {
                    pendingPermissionRequest = request;
                    requestPermissions(needed.toArray(new String[0]),
                            REQ_WEB_PERMISSIONS);
                }
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog,
                    boolean isUserGesture, Message resultMsg) {
                // Fold popups back into this profile's own WebView.
                WebView popup = new WebView(BaseWebActivity.this);
                popup.getSettings().setJavaScriptEnabled(true);
                popup.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, String url) {
                        if (webView != null) webView.loadUrl(url);
                        v.destroy();
                        return true;
                    }
                });
                WebView.WebViewTransport transport =
                        (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(popup);
                resultMsg.sendToTarget();
                return true;
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua,
                    String contentDisposition, String mimeType,
                    long contentLength) {
                try {
                    String fileName = URLUtil.guessFileName(
                            url, contentDisposition, mimeType);
                    DownloadManager.Request request =
                            new DownloadManager.Request(Uri.parse(url));
                    request.setMimeType(mimeType);
                    if (userAgent != null) {
                        request.addRequestHeader("User-Agent", userAgent);
                    }
                    String cookie = CookieManager.getInstance().getCookie(url);
                    if (cookie != null) {
                        request.addRequestHeader("Cookie", cookie);
                    }
                    request.setTitle(fileName);
                    request.setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    request.setDestinationInExternalPublicDir(
                            Environment.DIRECTORY_DOWNLOADS, fileName);
                    DownloadManager dm = (DownloadManager)
                            getSystemService(Context.DOWNLOAD_SERVICE);
                    dm.enqueue(request);
                    Toast.makeText(BaseWebActivity.this,
                            "Downloading " + fileName, Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(BaseWebActivity.this,
                            "Download failed", Toast.LENGTH_SHORT).show();
                }
            }
        });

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

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                // Pin the layout viewport to the real device width.
                view.evaluateJavascript(
                        "(function(){var m=document.querySelector("
                        + "'meta[name=viewport]');if(m){m.setAttribute("
                        + "'content','width=device-width, initial-scale=1');}})();",
                        null);
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(HOME_URL);
        }
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, "Reload");
        menu.getMenu().add(0, 2, 1, "Home");
        menu.getMenu().add(0, 3, 2, "Switch profile");
        menu.setOnMenuItemClickListener(item -> {
            if (webView == null) return true;
            switch (item.getItemId()) {
                case 1:
                    webView.reload();
                    return true;
                case 2:
                    webView.loadUrl(HOME_URL);
                    return true;
                case 3:
                    finish();
                    return true;
                default:
                    return false;
            }
        });
        menu.show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE_CHOOSER || fileCallback == null) return;
        Uri[] results = null;
        if (resultCode == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int count = data.getClipData().getItemCount();
                results = new Uri[count];
                for (int i = 0; i < count; i++) {
                    results[i] = data.getClipData().getItemAt(i).getUri();
                }
            } else if (data.getData() != null) {
                results = new Uri[]{data.getData()};
            }
        }
        fileCallback.onReceiveValue(results);
        fileCallback = null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_WEB_PERMISSIONS
                || pendingPermissionRequest == null) return;
        List<String> granted = new ArrayList<>();
        for (String resource : pendingPermissionRequest.getResources()) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)
                    && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED) {
                granted.add(resource);
            } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)
                    && checkSelfPermission(Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED) {
                granted.add(resource);
            }
        }
        if (granted.isEmpty()) {
            pendingPermissionRequest.deny();
        } else {
            pendingPermissionRequest.grant(
                    granted.toArray(new String[0]));
        }
        pendingPermissionRequest = null;
    }

    /**
     * Normalize a page's accept list to one MIME type every Android picker
     * handles: all-image -> image/*, all-video -> video/*, all-audio ->
     * audio/*, anything mixed or unknown -> the generic wildcard (so no
     * wanted file is greyed out in the picker).
     */
    private static String resolveChooserMimeType(String[] acceptTypes) {
        if (acceptTypes == null || acceptTypes.length == 0) return "*/*";
        Set<String> imageExts = new HashSet<>(Arrays.asList(
                ".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp",
                ".heic", ".heif", ".svg", ".avif"));
        Set<String> videoExts = new HashSet<>(Arrays.asList(
                ".mp4", ".mov", ".m4v", ".webm", ".mkv", ".avi", ".3gp"));
        Set<String> audioExts = new HashSet<>(Arrays.asList(
                ".mp3", ".wav", ".m4a", ".ogg", ".aac", ".flac",
                ".opus"));
        List<String> tokens = new ArrayList<>();
        for (String raw : acceptTypes) {
            if (raw == null) continue;
            for (String part : raw.split(",")) {
                String t = part.trim().toLowerCase(Locale.ROOT);
                if (!t.isEmpty()) tokens.add(t);
            }
        }
        if (tokens.isEmpty()) return "*/*";
        boolean allImage = true, allVideo = true, allAudio = true;
        for (String t : tokens) {
            if ("*/*".equals(t)) return "*/*";
            boolean isImage = t.startsWith("image/") || imageExts.contains(t);
            boolean isVideo = t.startsWith("video/") || videoExts.contains(t);
            boolean isAudio = t.startsWith("audio/") || audioExts.contains(t);
            if (!isImage) allImage = false;
            if (!isVideo) allVideo = false;
            if (!isAudio) allAudio = false;
        }
        if (allImage) return "image/*";
        if (allVideo) return "video/*";
        if (allAudio) return "audio/*";
        return "*/*";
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
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // Re-assert immersive fullscreen after dialogs/keyboard return.
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override
    protected void onDestroy() {
        if (fileCallback != null) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }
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
