package app.museprofiles.gecko;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Profile list screen (v4 UI): profiles are shown grouped by their
 * GROUP (project) with a colored avatar initial, name, and ROLE.
 * Runs in the main process and never creates a WebView for browsing,
 * so it never touches any profile's WebView data directory.
 */
public class MainActivity extends Activity {

    private static final int[] SLOT_COLORS = {
            0xFF1E88E5, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFFE53935,
            0xFF00ACC1, 0xFF3949AB, 0xFF7CB342, 0xFFF4511E, 0xFF6D4C41
    };
    private static final int TEXT_DARK = 0xFF212121;
    private static final int TEXT_GRAY = 0xFF757575;

    private ProfileStore store;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ProfileStore(this);
        buildUi();
        if (savedInstanceState == null) {
            AppSettings appSettings = new AppSettings(this);
            int last = appSettings.lastSlot();
            if (appSettings.resumeLast() && last >= 0 && store.isUsed(last)) {
                openProfile(last);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshList();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(12));
        root.setBackgroundColor(0xFFFAFAFA);

        TextView title = new TextView(this);
        title.setText("Muse Profiles");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(TEXT_DARK);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Setiap profil = satu login Muse terpisah. "
                + "Kelompokkan akun per proyek (Group) dan beri peran (Role) "
                + "supaya gampang dikelola.");
        subtitle.setTextSize(13);
        subtitle.setTextColor(TEXT_GRAY);
        subtitle.setPadding(0, dp(4), 0, dp(12));
        root.addView(subtitle);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(listContainer);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button add = new Button(this);
        add.setText("＋ Add profile");
        add.setOnClickListener(v -> onAddProfile());
        actions.addView(add, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button projectsButton = new Button(this);
        projectsButton.setText("Projects");
        projectsButton.setOnClickListener(v ->
                startActivity(new Intent(this, ProjectsActivity.class)));
        actions.addView(projectsButton);

        Button settingsButton = new Button(this);
        settingsButton.setText("Settings");
        settingsButton.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        actions.addView(settingsButton);

        root.addView(actions);

        TextView engine = new TextView(this);
        engine.setText(engineText());
        engine.setTextSize(11);
        engine.setTextColor(TEXT_GRAY);
        engine.setPadding(0, dp(8), 0, 0);
        root.addView(engine);

        setContentView(root);
    }

    private String engineText() {
        return "Engine: GeckoView (Firefox)";
    }

    private void refreshList() {
        listContainer.removeAllViews();
        if (store.usedCount() == 0) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada profil. Tambahkan satu untuk mulai.");
            empty.setTextSize(15);
            empty.setTextColor(TEXT_GRAY);
            empty.setPadding(0, dp(8), 0, dp(8));
            listContainer.addView(empty);
            return;
        }
        // Group slots by group name, preserving first-appearance order.
        Map<String, List<Integer>> byGroup = new LinkedHashMap<>();
        for (int slot = 0; slot < ProfileStore.MAX_PROFILES; slot++) {
            if (!store.isUsed(slot)) continue;
            String g = store.getGroup(slot);
            List<Integer> members = byGroup.get(g);
            if (members == null) {
                members = new ArrayList<>();
                byGroup.put(g, members);
            }
            members.add(slot);
        }
        boolean showHeaders = byGroup.size() > 1 || !byGroup.containsKey("");
        for (Map.Entry<String, List<Integer>> entry : byGroup.entrySet()) {
            if (showHeaders) {
                listContainer.addView(buildGroupHeader(
                        entry.getKey().isEmpty() ? "Tanpa grup" : entry.getKey()));
            }
            for (int slot : entry.getValue()) {
                listContainer.addView(buildRow(slot));
            }
        }
    }

    private View buildGroupHeader(String group) {
        TextView header = new TextView(this);
        header.setText(group.toUpperCase());
        header.setTextSize(12);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(0xFF1E88E5);
        header.setPadding(0, dp(14), 0, dp(4));
        return header;
    }

    private View buildRow(final int slot) {
        String label = store.getLabel(slot);
        String role = store.getRole(slot);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(8), dp(4), dp(8));
        row.setOnClickListener(v -> openProfile(slot));

        TextView avatar = new TextView(this);
        avatar.setText(label == null || label.isEmpty()
                ? "?" : label.substring(0, 1).toUpperCase());
        avatar.setTextColor(Color.WHITE);
        avatar.setTextSize(18);
        avatar.setTypeface(Typeface.DEFAULT_BOLD);
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(SLOT_COLORS[slot % SLOT_COLORS.length]);
        avatar.setBackground(circle);
        row.addView(avatar, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(8), 0);

        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(17);
        name.setTextColor(TEXT_DARK);
        texts.addView(name);

        TextView sub = new TextView(this);
        sub.setText(role.isEmpty() ? "Tap to open" : role);
        sub.setTextSize(13);
        sub.setTextColor(TEXT_GRAY);
        texts.addView(sub);

        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button edit = new Button(this);
        edit.setText("Edit");
        edit.setOnClickListener(v -> onEditProfile(slot));
        row.addView(edit);

        return row;
    }

    private void openProfile(int slot) {
        Class<?> cls;
        switch (slot) {
            case 0: cls = GeckoWebActivity0.class; break;
            case 1: cls = GeckoWebActivity1.class; break;
            case 2: cls = GeckoWebActivity2.class; break;
            case 3: cls = GeckoWebActivity3.class; break;
            case 4: cls = GeckoWebActivity4.class; break;
            case 5: cls = GeckoWebActivity5.class; break;
            case 6: cls = GeckoWebActivity6.class; break;
            case 7: cls = GeckoWebActivity7.class; break;
            case 8: cls = GeckoWebActivity8.class; break;
            default: cls = GeckoWebActivity9.class; break;
        }
        new AppSettings(this).setLastSlot(slot);
        Intent intent = new Intent(this, cls);
        intent.putExtra(GeckoBaseWebActivity.EXTRA_LABEL, store.getLabel(slot));
        intent.putExtra(GeckoBaseWebActivity.EXTRA_ROLE, store.getRole(slot));
        startActivity(intent);
    }

    private void onAddProfile() {
        final int slot = store.firstFreeSlot();
        if (slot < 0) {
            Toast.makeText(this, "Maximum of 10 profiles reached.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        promptProfile("New profile", slot, "", "", "", () -> {
            refreshList();
            openProfile(slot);
        });
    }

    private void onEditProfile(final int slot) {
        promptProfile("Edit profile", slot,
                store.getLabel(slot), store.getRole(slot), store.getGroup(slot),
                this::refreshList);
    }

    private void onDeleteProfile(final int slot) {
        new AlertDialog.Builder(this)
                .setTitle("Delete profile?")
                .setMessage("\"" + store.getLabel(slot) + "\" will be removed from the list. "
                        + "Note: its on-device login data is only fully cleared if you also "
                        + "clear the app's storage in Android Settings.")
                .setPositiveButton("Delete", (d, w) -> {
                    store.remove(slot);
                    refreshList();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * One dialog for name + role + group. Delete is offered as the
     * neutral button when editing an existing profile.
     */
    private void promptProfile(String title, final int slot,
            String initialName, String initialRole, String initialGroup,
            final Runnable done) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);

        final EditText nameInput = field(form, "Name", "e.g. Bounty", initialName);
        final EditText roleInput = field(form, "Role (optional)",
                "e.g. Riset, Penulis, Coding", initialRole);
        final EditText groupInput = field(form, "Group / project (optional)",
                "e.g. Studio, FazTest", initialGroup);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    String label = nameInput.getText().toString().trim();
                    if (label.isEmpty()) label = "Profile";
                    store.setLabel(slot, label);
                    store.setRole(slot, roleInput.getText().toString().trim());
                    store.setGroup(slot, groupInput.getText().toString().trim());
                    done.run();
                })
                .setNegativeButton("Cancel", null);
        if (initialName != null && !initialName.isEmpty()) {
            builder.setNeutralButton("Delete", (d, w) -> onDeleteProfile(slot));
        }
        builder.show();
    }

    private EditText field(LinearLayout form, String label, String hint, String initial) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13);
        tv.setTextColor(TEXT_GRAY);
        tv.setPadding(0, dp(10), 0, 0);
        form.addView(tv);
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setText(initial);
        input.setSingleLine(true);
        form.addView(input);
        return input;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
