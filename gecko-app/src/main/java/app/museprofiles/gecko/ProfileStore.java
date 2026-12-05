package app.museprofiles.gecko;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Stores profile metadata in SharedPreferences (main process only).
 * A slot is "used" when it has a label. Max 10 slots (0..9).
 *
 * v4: each profile also has an optional ROLE (what this account is for,
 * e.g. "Riset", "Coding") and an optional GROUP (a project name that
 * bundles several accounts, e.g. "Studio"). Roles/groups are pure
 * organization — login sessions still live in each profile's own
 * WebView data directory, managed by Android, never touched here.
 */
public final class ProfileStore {

    public static final int MAX_PROFILES = 10;

    private static final String PREFS = "profiles";
    private static final String KEY_LABEL = "label_";
    private static final String KEY_ROLE = "role_";
    private static final String KEY_GROUP = "group_";

    private final SharedPreferences prefs;

    public ProfileStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isUsed(int slot) {
        return prefs.contains(KEY_LABEL + slot);
    }

    public String getLabel(int slot) {
        return prefs.getString(KEY_LABEL + slot, null);
    }

    public void setLabel(int slot, String label) {
        prefs.edit().putString(KEY_LABEL + slot, label).apply();
    }

    public String getRole(int slot) {
        String r = prefs.getString(KEY_ROLE + slot, "");
        return r == null ? "" : r;
    }

    public void setRole(int slot, String role) {
        prefs.edit().putString(KEY_ROLE + slot, role == null ? "" : role).apply();
    }

    public String getGroup(int slot) {
        String g = prefs.getString(KEY_GROUP + slot, "");
        return g == null ? "" : g;
    }

    public void setGroup(int slot, String group) {
        prefs.edit().putString(KEY_GROUP + slot, group == null ? "" : group).apply();
    }

    public void remove(int slot) {
        prefs.edit()
                .remove(KEY_LABEL + slot)
                .remove(KEY_ROLE + slot)
                .remove(KEY_GROUP + slot)
                .apply();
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
