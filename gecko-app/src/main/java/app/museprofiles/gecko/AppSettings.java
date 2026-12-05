package app.museprofiles.gecko;

import android.content.Context;
import android.content.SharedPreferences;

/** App-wide settings for Muse Profiles GX (see SettingsActivity). */
public final class AppSettings {

    public static final String DEFAULT_HOME_URL = "https://muse.ai";

    private static final String PREFS = "settings";
    private static final String KEY_KEEP_SCREEN_ON = "keep_screen_on";
    private static final String KEY_RESUME_LAST = "resume_last";
    private static final String KEY_HOME_URL = "home_url";
    private static final String KEY_LAST_SLOT = "last_slot";

    private final SharedPreferences prefs;

    public AppSettings(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean keepScreenOn() {
        return prefs.getBoolean(KEY_KEEP_SCREEN_ON, true);
    }

    public void setKeepScreenOn(boolean v) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, v).apply();
    }

    public boolean resumeLast() {
        return prefs.getBoolean(KEY_RESUME_LAST, false);
    }

    public void setResumeLast(boolean v) {
        prefs.edit().putBoolean(KEY_RESUME_LAST, v).apply();
    }

    public String homeUrl() {
        String u = prefs.getString(KEY_HOME_URL, DEFAULT_HOME_URL);
        return u == null || u.trim().isEmpty() ? DEFAULT_HOME_URL : u.trim();
    }

    public void setHomeUrl(String url) {
        prefs.edit().putString(KEY_HOME_URL,
                url == null ? "" : url.trim()).apply();
    }

    public int lastSlot() {
        return prefs.getInt(KEY_LAST_SLOT, -1);
    }

    public void setLastSlot(int slot) {
        prefs.edit().putInt(KEY_LAST_SLOT, slot).apply();
    }
}
