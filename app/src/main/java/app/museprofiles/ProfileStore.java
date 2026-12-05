package app.museprofiles;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Stores profile labels in SharedPreferences (main process only).
 * A slot is "used" when it has a label. Max 10 slots (0..9).
 * Only labels live here — login sessions live in each profile's own
 * WebView data directory, managed by Android, never touched by this app.
 */
public final class ProfileStore {

    public static final int MAX_PROFILES = 10;

    private static final String PREFS = "profiles";
    private static final String KEY_PREFIX = "label_";

    private final SharedPreferences prefs;

    public ProfileStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isUsed(int slot) {
        return prefs.contains(KEY_PREFIX + slot);
    }

    public String getLabel(int slot) {
        return prefs.getString(KEY_PREFIX + slot, null);
    }

    public void setLabel(int slot, String label) {
        prefs.edit().putString(KEY_PREFIX + slot, label).apply();
    }

    public void remove(int slot) {
        prefs.edit().remove(KEY_PREFIX + slot).apply();
    }

    /** First free slot, or -1 when all 10 are used. */
    public int firstFreeSlot() {
        for (int i = 0; i < MAX_PROFILES; i++) {
            if (!isUsed(i)) return i;
        }
        return -1;
    }

    public int usedCount() {
        int n = 0;
        for (int i = 0; i < MAX_PROFILES; i++) {
            if (isUsed(i)) n++;
        }
        return n;
    }
}
