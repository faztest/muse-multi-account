package app.museprofiles.gecko;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * One project's role slots. Tap a role to assign a profile (one
 * profile may hold several roles), clear the assignment, or delete
 * the role. Each role lists the skills it works from, per the studio
 * skill map; missing-skill hunting happens outside the app.
 */
public class ProjectDetailActivity extends Activity {

    public static final String EXTRA_PROJECT_ID = "project_id";

    private static final int[] SLOT_COLORS = {
            0xFF1E88E5, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFFE53935,
            0xFF00ACC1, 0xFF3949AB, 0xFF7CB342, 0xFFF4511E, 0xFF6D4C41
    };

    private ProjectStore store;
    private ProfileStore profileStore;
    private String projectId;
    private ProjectStore.Project project;
    private LinearLayout listContainer;
    private TextView titleView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ProjectStore(this);
        profileStore = new ProfileStore(this);
        projectId = getIntent().getStringExtra(EXTRA_PROJECT_ID);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(12));
        root.setBackgroundColor(0xFFFAFAFA);

        titleView = new TextView(this);
        titleView.setTextSize(22);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setTextColor(0xFF212121);
        root.addView(titleView);

        TextView subtitle = new TextView(this);
        subtitle.setText("Tap role untuk menunjuk profil. Satu akun "
                + "boleh memegang beberapa role.");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFF757575);
        subtitle.setPadding(0, dp(4), 0, dp(12));
        root.addView(subtitle);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(listContainer);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button addRole = new Button(this);
        addRole.setText("＋ Add role");
        addRole.setOnClickListener(v -> onAddRole());
        root.addView(addRole);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        List<ProjectStore.Project> all = store.load();
        project = store.find(all, projectId);
        listContainer.removeAllViews();
        if (project == null) {
            titleView.setText("Project");
            return;
        }
        titleView.setText(project.name);
        if (project.roles.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada role. Tambahkan role pertama.");
            empty.setTextSize(15);
            empty.setTextColor(0xFF757575);
            empty.setPadding(0, dp(8), 0, dp(8));
            listContainer.addView(empty);
            return;
        }
        for (ProjectStore.RoleSlot slot : project.roles) {
            listContainer.addView(buildRoleRow(slot));
        }
    }

    private void save() {
        List<ProjectStore.Project> all = store.load();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(project.id)) {
                all.set(i, project);
                break;
            }
        }
        store.save(all);
    }

    private View buildRoleRow(final ProjectStore.RoleSlot slot) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(10), dp(4), dp(10));
        row.setOnClickListener(v -> onRoleTapped(slot));

        if (slot.assignee >= 0 && profileStore.isUsed(slot.assignee)) {
            String label = profileStore.getLabel(slot.assignee);
            TextView avatar = new TextView(this);
            avatar.setText(label == null || label.isEmpty()
                    ? "?" : label.substring(0, 1).toUpperCase());
            avatar.setTextColor(Color.WHITE);
            avatar.setTextSize(16);
            avatar.setTypeface(Typeface.DEFAULT_BOLD);
            avatar.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(SLOT_COLORS[slot.assignee % SLOT_COLORS.length]);
            avatar.setBackground(circle);
            row.addView(avatar, new LinearLayout.LayoutParams(dp(40), dp(40)));
        } else {
            TextView avatar = new TextView(this);
            avatar.setText("—");
            avatar.setTextColor(0xFF9E9E9E);
            avatar.setTextSize(16);
            avatar.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(0xFFE0E0E0);
            avatar.setBackground(circle);
            row.addView(avatar, new LinearLayout.LayoutParams(dp(40), dp(40)));
        }

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);

        TextView name = new TextView(this);
        name.setText(slot.name);
        name.setTextSize(16);
        name.setTextColor(0xFF212121);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(name);

        TextView assignee = new TextView(this);
        if (slot.assignee >= 0 && profileStore.isUsed(slot.assignee)) {
            assignee.setText(profileStore.getLabel(slot.assignee));
            assignee.setTextColor(0xFF1E88E5);
        } else {
            assignee.setText("Belum diisi — tap untuk menunjuk");
            assignee.setTextColor(0xFF9E9E9E);
        }
        assignee.setTextSize(13);
        texts.addView(assignee);

        if (!slot.skills.isEmpty()) {
            TextView skills = new TextView(this);
            skills.setText("Skills: " + TextUtils.join(", ", slot.skills));
            skills.setTextSize(12);
            skills.setTextColor(0xFF757575);
            texts.addView(skills);
        }

        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private void onRoleTapped(final ProjectStore.RoleSlot slot) {
        String[] actions = {"Tunjuk profil", "Kosongkan", "Hapus role"};
        new AlertDialog.Builder(this)
                .setTitle(slot.name)
                .setItems(actions, (d, which) -> {
                    if (which == 0) {
                        pickProfile(slot);
                    } else if (which == 1) {
                        slot.assignee = -1;
                        save();
                        reload();
                    } else if (which == 2) {
                        project.roles.remove(slot);
                        save();
                        reload();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickProfile(final ProjectStore.RoleSlot slot) {
        final List<Integer> slots = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < ProfileStore.MAX_PROFILES; i++) {
            if (profileStore.isUsed(i)) {
                slots.add(i);
                String role = profileStore.getRole(i);
                labels.add(profileStore.getLabel(i)
                        + (role.isEmpty() ? "" : " · " + role));
            }
        }
        if (slots.isEmpty()) {
            Toast.makeText(this, "Belum ada profil. Buat profil dulu di "
                    + "layar utama.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Tunjuk profil untuk " + slot.name)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    slot.assignee = slots.get(which);
                    save();
                    reload();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void onAddRole() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);

        final EditText nameInput = new EditText(this);
        nameInput.setHint("Nama role, e.g. Editor Video");
        nameInput.setSingleLine(true);
        form.addView(nameInput);

        final EditText skillsInput = new EditText(this);
        skillsInput.setHint("Skills (pisahkan koma), boleh kosong");
        skillsInput.setSingleLine(true);
        form.addView(skillsInput);

        new AlertDialog.Builder(this)
                .setTitle("Add role")
                .setView(form)
                .setPositiveButton("Add", (d, w) -> {
                    String name = nameInput.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "Nama role tidak boleh kosong.",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    ProjectStore.RoleSlot slot = new ProjectStore.RoleSlot();
                    slot.name = name;
                    String skillsRaw = skillsInput.getText().toString().trim();
                    if (!skillsRaw.isEmpty()) {
                        for (String s : skillsRaw.split(",")) {
                            String skill = s.trim();
                            if (!skill.isEmpty()) slot.skills.add(skill);
                        }
                    }
                    project.roles.add(slot);
                    save();
                    reload();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
