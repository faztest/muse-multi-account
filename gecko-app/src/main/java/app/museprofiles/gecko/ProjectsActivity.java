package app.museprofiles.gecko;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Project list. A project bundles role slots (from a template based
 * on the user's studio structure); each slot is filled by one of the
 * app's profiles, and one profile may fill several slots.
 */
public class ProjectsActivity extends Activity {

    private ProjectStore store;
    private LinearLayout listContainer;
    private List<ProjectStore.Project> projects;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ProjectStore(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(12));
        root.setBackgroundColor(0xFFFAFAFA);

        TextView title = new TextView(this);
        title.setText("Projects");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFF212121);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Setiap proyek punya role yang harus diisi. "
                + "Tunjuk profil untuk tiap role — satu akun boleh "
                + "memegang beberapa role.");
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

        Button add = new Button(this);
        add.setText("＋ New project");
        add.setOnClickListener(v -> onNewProject());
        root.addView(add);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        projects = store.load();
        listContainer.removeAllViews();
        if (projects.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada proyek. Buat satu dari template.");
            empty.setTextSize(15);
            empty.setTextColor(0xFF757575);
            empty.setPadding(0, dp(8), 0, dp(8));
            listContainer.addView(empty);
            return;
        }
        for (ProjectStore.Project p : projects) {
            listContainer.addView(buildRow(p));
        }
    }

    private View buildRow(final ProjectStore.Project project) {
        int filled = 0;
        for (ProjectStore.RoleSlot slot : project.roles) {
            if (slot.assignee >= 0) filled++;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(10), dp(4), dp(10));
        row.setOnClickListener(v -> openProject(project));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(project.name);
        name.setTextSize(17);
        name.setTextColor(0xFF212121);
        texts.addView(name);
        TextView sub = new TextView(this);
        sub.setText(project.roles.isEmpty()
                ? "Belum ada role"
                : filled + "/" + project.roles.size() + " role terisi");
        sub.setTextSize(13);
        sub.setTextColor(0xFF757575);
        texts.addView(sub);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button edit = new Button(this);
        edit.setText("Edit");
        edit.setOnClickListener(v -> onEditProject(project));
        row.addView(edit);
        return row;
    }

    private void openProject(ProjectStore.Project project) {
        Intent intent = new Intent(this, ProjectDetailActivity.class);
        intent.putExtra(ProjectDetailActivity.EXTRA_PROJECT_ID, project.id);
        startActivity(intent);
    }

    private void onNewProject() {
        List<ProjectTemplates.Template> templates = ProjectTemplates.all();
        String[] names = new String[templates.size()];
        for (int i = 0; i < templates.size(); i++) names[i] = templates.get(i).name;
        new AlertDialog.Builder(this)
                .setTitle("New project from template")
                .setItems(names, (d, which) -> {
                    ProjectTemplates.Template t = templates.get(which);
                    promptProjectName(t);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void promptProjectName(final ProjectTemplates.Template template) {
        final EditText input = new EditText(this);
        input.setText(template.name);
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Project name")
                .setView(input)
                .setPositiveButton("Create", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = template.name;
                    ProjectStore.Project p = new ProjectStore.Project();
                    p.id = store.newId();
                    p.name = name;
                    p.template = template.key;
                    for (ProjectStore.RoleSlot slot : template.roles) {
                        ProjectStore.RoleSlot copy = new ProjectStore.RoleSlot();
                        copy.name = slot.name;
                        copy.skills.addAll(slot.skills);
                        p.roles.add(copy);
                    }
                    projects = store.load();
                    projects.add(p);
                    store.save(projects);
                    openProject(p);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void onEditProject(final ProjectStore.Project project) {
        final EditText input = new EditText(this);
        input.setText(project.name);
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Edit project")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) project.name = name;
                    store.save(projects);
                    refresh();
                })
                .setNeutralButton("Delete", (d, w) -> {
                    projects.remove(project);
                    store.save(projects);
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
