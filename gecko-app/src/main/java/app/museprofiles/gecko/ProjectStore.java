package app.museprofiles.gecko;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Projects, their role slots, and which profile fills each slot.
 * Stored as JSON in SharedPreferences. A profile (slot index into
 * ProfileStore) may fill any number of role slots, in the same
 * project or across projects — one account can hold several roles.
 */
public final class ProjectStore {

    public static final class RoleSlot {
        public String name;
        public List<String> skills = new ArrayList<>();
        /** Profile slot index, or -1 when unfilled. */
        public int assignee = -1;
    }

    public static final class Project {
        public String id;
        public String name;
        public String template;
        public List<RoleSlot> roles = new ArrayList<>();
    }

    private static final String PREFS = "projects";
    private static final String KEY = "projects_json";

    private final SharedPreferences prefs;

    public ProjectStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public List<Project> load() {
        List<Project> out = new ArrayList<>();
        String json = prefs.getString(KEY, null);
        if (json == null) return out;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Project p = new Project();
                p.id = o.getString("id");
                p.name = o.getString("name");
                p.template = o.optString("template", "custom");
                JSONArray roles = o.optJSONArray("roles");
                if (roles != null) {
                    for (int j = 0; j < roles.length(); j++) {
                        JSONObject r = roles.getJSONObject(j);
                        RoleSlot slot = new RoleSlot();
                        slot.name = r.getString("name");
                        slot.assignee = r.optInt("assignee", -1);
                        JSONArray skills = r.optJSONArray("skills");
                        if (skills != null) {
                            for (int k = 0; k < skills.length(); k++) {
                                slot.skills.add(skills.getString(k));
                            }
                        }
                        p.roles.add(slot);
                    }
                }
                out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public void save(List<Project> projects) {
        try {
            JSONArray arr = new JSONArray();
            for (Project p : projects) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("template", p.template);
                JSONArray roles = new JSONArray();
                for (RoleSlot slot : p.roles) {
                    JSONObject r = new JSONObject();
                    r.put("name", slot.name);
                    r.put("assignee", slot.assignee);
                    JSONArray skills = new JSONArray();
                    for (String s : slot.skills) skills.put(s);
                    r.put("skills", skills);
                    roles.put(r);
                }
                o.put("roles", roles);
                arr.put(o);
            }
            prefs.edit().putString(KEY, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public Project find(List<Project> projects, String id) {
        for (Project p : projects) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    public String newId() {
        return "p" + System.currentTimeMillis();
    }
}
