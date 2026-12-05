package app.museprofiles.gecko;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.WebResponse;
import org.mozilla.geckoview.GeckoSession.PermissionDelegate;
import org.mozilla.geckoview.GeckoSession.PromptDelegate;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Firefox (GeckoView) profile screen, v2.
 *
 * One process, one GeckoRuntime; each profile slot is a GeckoSession
 * with its own contextId, which partitions cookies and web storage
 * the way Firefox containers do (proven on-device in GX v1: the
 * Chats panel that was dead in every WebView wrapper works here, and
 * profiles hold separate logins).
 *
 * v2 adds: a dedicated Switch button on the strip, file upload via
 * the prompt delegate, downloads via the content delegate, profile
 * reset (log out + clear this context's data) in the Menu, and the
 * app Settings (start page, keep-screen-on, resume-last).
 */
public abstract class GeckoBaseWebActivity extends Activity {

    public static final String EXTRA_LABEL = "label";
    public static final String EXTRA_ROLE = "role";

    private static final int REQ_PERMISSIONS = 41;
    private static final int REQ_FILE_PICKER = 42;

    private static GeckoRuntime sRuntime;
    private static final Map<Integer, GeckoSession> ROOT_SESSIONS = new HashMap<>();

    private final ArrayDeque<GeckoSession> sessionStack = new ArrayDeque<>();
    private GeckoView geckoView;
    private String homeUrl;
    private boolean canGoBack = false;

    private PermissionDelegate.Callback pendingAndroidCallback;
    private PermissionDelegate.MediaCallback pendingMediaCallback;
    private PermissionDelegate.MediaSource pendingVideo;
    private PermissionDelegate.MediaSource pendingAudio;

    private PromptDelegate.FilePrompt pendingFilePrompt;
    private GeckoResult<PromptDelegate.PromptResponse> pendingFileResult;

    protected abstract int getSlot();

    private String contextId() {
        return "profile_" + getSlot();
    }

    private static synchronized GeckoRuntime runtime(Activity activity) {
        if (sRuntime == null) {
            sRuntime = GeckoRuntime.create(activity.getApplicationContext());
        }
        return sRuntime;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppSettings appSettings = new AppSettings(this);
        homeUrl = appSettings.homeUrl();
        if (appSettings.keepScreenOn()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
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

        TextView switchButton = new TextView(this);
        switchButton.setText("Switch");
        switchButton.setTextColor(0xFFECECEC);
        switchButton.setTextSize(13);
        switchButton.setPadding(dp(12), dp(6), dp(8), dp(6));
        switchButton.setOnClickListener(v -> finish());
        strip.addView(switchButton);

        TextView menuButton = new TextView(this);
        menuButton.setText("Menu");
        menuButton.setTextColor(0xFFECECEC);
        menuButton.setTextSize(13);
        menuButton.setPadding(dp(8), dp(6), dp(12), dp(6));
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
            rootSession.loadUri(homeUrl);
        }
        wireDelegates(rootSession);
        sessionStack.push(rootSession);
        geckoView.setSession(rootSession);
    }

    private GeckoSession newSession() {
        GeckoSessionSettings settings = new GeckoSessionSettings.Builder()
                .contextId(contextId())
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
        session.setPromptDelegate(new PromptDelegate() {
            @Override
            public GeckoResult<PromptResponse> onFilePrompt(
                    GeckoSession s, FilePrompt prompt) {
                pendingFilePrompt = prompt;
                pendingFileResult = new GeckoResult<>();
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                if (prompt.mimeTypes != null && prompt.mimeTypes.length > 0) {
                    intent.putExtra(Intent.EXTRA_MIME_TYPES, prompt.mimeTypes);
                }
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(intent, REQ_FILE_PICKER);
                } catch (Exception e) {
                    pendingFileResult.complete(prompt.dismiss());
                    pendingFilePrompt = null;
                    pendingFileResult = null;
                }
                return pendingFileResult;
            }
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onExternalResponse(GeckoSession s, WebResponse response) {
                downloadResponse(response);
            }
        });
    }

    // ---- file picking -------------------------------------------------

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE_PICKER
                || pendingFilePrompt == null || pendingFileResult == null) {
            return;
        }
        PromptDelegate.FilePrompt prompt = pendingFilePrompt;
        GeckoResult<PromptDelegate.PromptResponse> result = pendingFileResult;
        pendingFilePrompt = null;
        pendingFileResult = null;
        if (resultCode != RESULT_OK || data == null) {
            result.complete(prompt.dismiss());
            return;
        }
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                uris.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            result.complete(prompt.dismiss());
        } else {
            result.complete(prompt.confirm(this, uris.toArray(new Uri[0])));
        }
    }

    // ---- downloads ----------------------------------------------------

    private void downloadResponse(final WebResponse response) {
        if (response.body == null) return;
        final String fileName = fileNameFor(response);
        new Thread(() -> {
            File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (dir == null) dir = getFilesDir();
            File out = uniqueFile(dir, fileName);
            try (InputStream in = response.body;
                    OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                }
                toast("Downloaded: " + out.getName());
            } catch (Exception e) {
                toast("Download failed");
            }
        }).start();
    }

    private String fileNameFor(WebResponse response) {
        String disposition = null;
        if (response.headers != null) {
            disposition = response.headers.get("Content-Disposition");
            if (disposition == null) {
                disposition = response.headers.get("content-disposition");
            }
        }
        if (disposition != null) {
            int idx = disposition.indexOf("filename=");
            if (idx >= 0) {
                String name = disposition.substring(idx + "filename=".length())
                        .replace("\"", "").replace("'", "").trim();
                int semi = name.indexOf(';');
                if (semi > 0) name = name.substring(0, semi).trim();
                if (!name.isEmpty()) return sanitize(name);
            }
        }
        String segment = Uri.parse(response.uri).getLastPathSegment();
        if (segment != null && !segment.isEmpty()) return sanitize(segment);
        return "download.bin";
    }

    private String sanitize(String name) {
        return name.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private File uniqueFile(File dir, String name) {
        File out = new File(dir, name);
        int i = 1;
        while (out.exists()) {
            int dot = name.lastIndexOf('.');
            String renamed = dot > 0
                    ? name.substring(0, dot) + " (" + i + ")" + name.substring(dot)
                    : name + " (" + i + ")";
            out = new File(dir, renamed);
            i++;
        }
        return out;
    }

    private void toast(final String message) {
        runOnUiThread(() ->
                Toast.makeText(this, message, Toast.LENGTH_LONG).show());
    }

    // ---- permissions --------------------------------------------------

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

    // ---- strip menu / reset -------------------------------------------

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add("Reload");
        menu.getMenu().add("Home");
        menu.getMenu().add("Reset profile");
        menu.setOnMenuItemClickListener(item -> {
            GeckoSession s = current();
            String title = item.getTitle().toString();
            if ("Reload".equals(title)) {
                if (s != null) s.reload();
            } else if ("Home".equals(title)) {
                if (s != null) s.loadUri(homeUrl);
            } else if ("Reset profile".equals(title)) {
                confirmReset();
            }
            return true;
        });
        menu.show();
    }

    private void confirmReset() {
        new AlertDialog.Builder(this)
                .setTitle("Reset profile?")
                .setMessage("This profile will be logged out and its cookies "
                        + "and site data cleared. Other profiles are not affected.")
                .setPositiveButton("Reset", (d, w) -> resetProfile())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void resetProfile() {
        runtime(this).getStorageController()
                .clearDataForSessionContext(contextId());
        for (GeckoSession s : sessionStack) {
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
        sessionStack.clear();
        GeckoSession fresh = newSession();
        ROOT_SESSIONS.put(getSlot(), fresh);
        sessionStack.push(fresh);
        geckoView.setSession(fresh);
        fresh.loadUri(homeUrl);
        toast("Profile reset. You are logged out here.");
    }

    // ---- navigation / lifecycle ---------------------------------------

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
