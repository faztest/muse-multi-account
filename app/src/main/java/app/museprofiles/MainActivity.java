package app.museprofiles;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Profile list screen. Runs in the main process and never creates a WebView,
 * so it never touches any profile's WebView data directory.
 */
public class MainActivity extends Activity {

    private ProfileStore store;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ProfileStore(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshList();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView title = new TextView(this);
        title.setText("Muse Profiles");
        title.setTextSize(22);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Each profile is a separate Muse login, isolated on this device. "
                + "Tap a profile to open it and sign in there.");
        subtitle.setTextSize(13);
        subtitle.setPadding(0, dp(4), 0, dp(12));
        root.addView(subtitle);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(listContainer);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button add = new Button(this);
        add.setText("Add profile");
        add.setOnClickListener(v -> onAddProfile());
        root.addView(add);

        setContentView(root);
    }

    private void refreshList() {
        listContainer.removeAllViews();
        if (store.usedCount() == 0) {
            TextView empty = new TextView(this);
            empty.setText("No profiles yet. Add one to get started.");
            empty.setTextSize(15);
            empty.setPadding(0, dp(8), 0, dp(8));
            listContainer.addView(empty);
            return;
        }
        for (int slot = 0; slot < ProfileStore.MAX_PROFILES; slot++) {
            if (!store.isUsed(slot)) continue;
            listContainer.addView(buildRow(slot, store.getLabel(slot)));
        }
    }

    private View buildRow(final int slot, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(17);
        name.setOnClickListener(v -> openProfile(slot));
        row.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button rename = new Button(this);
        rename.setText("Rename");
        rename.setOnClickListener(v -> onRenameProfile(slot));
        row.addView(rename);

        Button delete = new Button(this);
        delete.setText("Delete");
        delete.setOnClickListener(v -> onDeleteProfile(slot));
        row.addView(delete);

        return row;
    }

    private void openProfile(int slot) {
        Class<?> cls;
        switch (slot) {
            case 0: cls = WebActivity0.class; break;
            case 1: cls = WebActivity1.class; break;
            case 2: cls = WebActivity2.class; break;
            case 3: cls = WebActivity3.class; break;
            case 4: cls = WebActivity4.class; break;
            case 5: cls = WebActivity5.class; break;
            case 6: cls = WebActivity6.class; break;
            case 7: cls = WebActivity7.class; break;
            case 8: cls = WebActivity8.class; break;
            default: cls = WebActivity9.class; break;
        }
        Intent intent = new Intent(this, cls);
        intent.putExtra(BaseWebActivity.EXTRA_LABEL, store.getLabel(slot));
        startActivity(intent);
    }

    private void onAddProfile() {
        final int slot = store.firstFreeSlot();
        if (slot < 0) {
            Toast.makeText(this, "Maximum of 10 profiles reached.", Toast.LENGTH_SHORT).show();
            return;
        }
        promptLabel("New profile", "", label -> {
            store.setLabel(slot, label);
            refreshList();
            openProfile(slot);
        });
    }

    private void onRenameProfile(final int slot) {
        promptLabel("Rename profile", store.getLabel(slot), label -> {
            store.setLabel(slot, label);
            refreshList();
        });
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

    private interface LabelCallback {
        void onLabel(String label);
    }

    private void promptLabel(String title, String initial, final LabelCallback cb) {
        final EditText input = new EditText(this);
        input.setText(initial);
        input.setHint("e.g. Work, Personal, Studio");
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String label = input.getText().toString().trim();
                    if (label.isEmpty()) label = "Profile";
                    cb.onLabel(label);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
