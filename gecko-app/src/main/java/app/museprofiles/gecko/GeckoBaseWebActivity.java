package app.museprofiles.gecko;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.GeckoSession.PermissionDelegate;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * EXPERIMENTAL engine variant: Firefox (GeckoView) instead of the
 * system WebView. One process, one GeckoRuntime; each profile slot is
 * a GeckoSession with its own contextId, which partitions cookies and
 * web storage the way Firefox containers do. Whether that partition
 * fully isolates logins is exactly what this build exists to prove on
 * a real device.
 *
 * Layout mirrors the WebView build: fullscreen browsing under a slim
 * strip with the profile name and a single Menu (Reload / Home /
 * Switch profile). File upload prompts and downloads are NOT wired in
 * this experimental build.
 */
public abstract class GeckoBaseWebActivity extends Activity {

    public static final String EXTRA_LABEL = "label";
    public static final String EXTRA_ROLE = "role";

    private static final String HOME_URL = "https://muse.ai";
    private static final int REQ_PERMISSIONS = 41;

    private static GeckoRuntime sRuntime;
    private static final Map<Integer, GeckoSession> ROOT_SESSIONS = new HashMap<>();

    private final ArrayDeque<GeckoSession> sessionStack = new ArrayDeque<>();
    private GeckoView geckoView;
    private boolean canGoBack = false;

    private PermissionDelegate.Callback pendingAndroidCallback;
    private PermissionDelegate.MediaCallback pendingMediaCallback;
    private PermissionDelegate.MediaSource pendingVideo;
    private PermissionDelegate.MediaSource pendingAudio;

    protected abstract int getSlot();

    private static synchronized GeckoRuntime runtime(Activity activity) {
        if (sRuntime == null) {
            sRuntime = GeckoRuntime.create(activity.getApplicationContext());
        }
        return sRuntime;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Keep the screen on while chatting; harmless and useful.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        enterImmersive();

        String label = getIntent().getStringExtra(EXTRA_LABEL);
        if (label == null) label = "Profile " + (getSlot() + 1);
        String role = getIntent().getStringExtra(EXTRA_ROLE);
        if (role != null && !role.isEmpty()) label = label + " · " + role;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(dp(10), dp(4), dp(4), dp(4));
        strip.setBackgroundColor(0xFF202124);

        TextView title = new TextView(this);
        title.setText(label);
        title.setTextColor(0xFFECECEC);
        title.setTextSize(13);
        strip.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView menuButton = new TextView(this);
        menuButton.setText("Menu");
        menuButton.setTextColor(0xFFECECEC);
        menuButton.setTextSize(13);
        menuButton.setPadding(dp(12), dp(6), dp(12), dp(6));
        menuButton.setOnClickListener(v -> showMenu(menuButton));
        strip.addView(menuButton);

        root.addView(strip);

        geckoView = new GeckoView(this);
        root.addView(geckoView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);

        GeckoSession rootSession = ROOT_SESSIONS.get(getSlot());
        if (rootSession == null) {
            rootSession = newSession();
            ROOT_SESSIONS.put(getSlot(), rootSession);
            rootSession.loadUri(HOME_URL);
        }
        wireDelegates(rootSession);
        sessionStack.push(rootSession);
        geckoView.setSession(rootSession);
    }

    private GeckoSession newSession() {
        GeckoSessionSettings settings = new GeckoSessionSettings.Builder()
                .contextId("profile_" + getSlot())
                .build();
        GeckoSession session = new GeckoSession(settings);
        session.open(runtime(this));
        wireDelegates(session);
        return session;
    }

    private GeckoSession current() {
        return sessionStack.peek();
    }

    private void wireDelegates(final GeckoSession session) {
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession s, String uri) {
                // Fold popups into this same view, like the WebView build.
                GeckoSession child = newSession();
                sessionStack.push(child);
                geckoView.setSession(child);
                child.loadUri(uri);
                return GeckoResult.fromValue(child);
            }
        });
        session.setHistoryDelegate(new GeckoSession.HistoryDelegate() {
            @Override
            public void onHistoryStateChange(GeckoSession s,
                    GeckoSession.HistoryDelegate.HistoryList historyList) {
                canGoBack = historyList.getCurrentIndex() > 0;
            }
        });
        session.setPermissionDelegate(new PermissionDelegate() {
            @Override
            public void onAndroidPermissionsRequest(GeckoSession s,
                    String[] permissions, Callback callback) {
                if (allGranted(permissions)) {
                    callback.grant();
                } else {
                    pendingAndroidCallback = callback;
                    requestPermissions(permissions, REQ_PERMISSIONS);
                }
            }

            @Override
            public void onMediaPermissionRequest(GeckoSession s, String uri,
                    MediaSource[] video, MediaSource[] audio,
                    MediaCallback callback) {
                boolean needMic = audio != null && audio.length > 0;
                boolean needCam = video != null && video.length > 0;
                boolean micOk = !needMic
                        || checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                                == PackageManager.PERMISSION_GRANTED;
                boolean camOk = !needCam
                        || checkSelfPermission(Manifest.permission.CAMERA)
                                == PackageManager.PERMISSION_GRANTED;
                pendingVideo = needCam ? video[0] : null;
                pendingAudio = needMic ? audio[0] : null;
                if (micOk && camOk) {
                    callback.grant(pendingVideo, pendingAudio);
                } else {
                    pendingMediaCallback = callback;
                    String[] perms = needMic && needCam
                            ? new String[]{Manifest.permission.RECORD_AUDIO,
                                    Manifest.permission.CAMERA}
                            : needMic
                                    ? new String[]{Manifest.permission.RECORD_AUDIO}
                                    : new String[]{Manifest.permission.CAMERA};
                    requestPermissions(perms, REQ_PERMISSIONS);
                }
            }
        });
    }

    private boolean allGranted(String[] permissions) {
        for (String p : permissions) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERMISSIONS) return;
        boolean granted = grantResults.length > 0;
        for (int r : grantResults) {
            if (r != PackageManager.PERMISSION_GRANTED) granted = false;
        }
        if (pendingAndroidCallback != null) {
            if (granted) pendingAndroidCallback.grant();
            else pendingAndroidCallback.reject();
            pendingAndroidCallback = null;
        }
        if (pendingMediaCallback != null) {
            if (granted) pendingMediaCallback.grant(pendingVideo, pendingAudio);
            else pendingMediaCallback.reject();
            pendingMediaCallback = null;
        }
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("Reload");
        menu.getMenu().add("Home");
        menu.getMenu().add("Switch profile");
        menu.setOnMenuItemClickListener(item -> {
            GeckoSession s = current();
            if (s == null) return false;
            String title = item.getTitle().toString();
            if ("Reload".equals(title)) {
                s.reload();
            } else if ("Home".equals(title)) {
                s.loadUri(HOME_URL);
            } else if ("Switch profile".equals(title)) {
                finish();
            }
            return true;
        });
        menu.show();
    }

    @Override
    public void onBackPressed() {
        if (sessionStack.size() > 1) {
            GeckoSession top = sessionStack.pop();
            top.close();
            geckoView.setSession(current());
        } else if (canGoBack && current() != null) {
            current().goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (geckoView != null) geckoView.releaseSession();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterImmersive();
    }

    private void enterImmersive() {
        if (Build.VERSION.SDK_INT >= 19) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
