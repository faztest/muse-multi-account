package app.museprofiles.gecko;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Project templates seeded from the user's real studio structure
 * (~/workspace/studio/ROLES.md, audit 2 Dec 2026): each template is a
 * kind of work the user actually runs, with the roles that must be
 * filled and the headline skills each role works from. Skill gaps are
 * hunted outside the app (GitHub harvest per the studio skill rule);
 * the app's job is to make roles, people, and required skills visible.
 */
public final class ProjectTemplates {

    public static final class Template {
        public final String key;
        public final String name;
        public final List<ProjectStore.RoleSlot> roles = new ArrayList<>();

        Template(String key, String name) {
            this.key = key;
            this.name = name;
        }

        Template role(String name, String... skills) {
            ProjectStore.RoleSlot slot = new ProjectStore.RoleSlot();
            slot.name = name;
            slot.skills.addAll(Arrays.asList(skills));
            roles.add(slot);
            return this;
        }
    }

    public static List<Template> all() {
        List<Template> out = new ArrayList<>();

        out.add(new Template("youtube", "YouTube")
                .role("Riset", "market_scan_breadth", "wide-research",
                        "verify_cited_claims")
                .role("Penulis", "youtube_title_formulas",
                        "metadata-management", "social_publishing",
                        "claude-youtube")
                .role("Editor Video", "remotion_best_practices",
                        "video_editing_skill", "verify_finished_short_video",
                        "sound_design")
                .role("Visual/Desain", "canvas-design", "image_search",
                        "frontend-design")
                .role("QC", "qc_skill", "release-checklist",
                        "verify_finished_short_video"));

        out.add(new Template("faztest", "FazTest")
                .role("Riset", "market_scan_breadth", "verify_cited_claims")
                .role("Penulis", "faztest_article_checklist", "better_seo")
                .role("QC", "faztest_article_checklist", "qc_skill"));

        out.add(new Template("kompetisi", "Kompetisi & Hackathon")
                .role("Riset", "market_scan_breadth", "verify_cited_claims")
                .role("Developer", "makefun_playbook", "agentic_kaggle",
                        "strict_transcript_competition",
                        "remote_user_machine_work")
                .role("QC", "qc_skill", "release-checklist",
                        "batch_scope_readback"));

        out.add(new Template("microstock", "Microstock")
                .role("Riset", "microstock_research_qa", "market_scan_breadth")
                .role("Visual/Desain", "microstock_research_qa",
                        "code_rendered_stock", "canvas-design")
                .role("QC", "qc_skill", "microstock_research_qa"));

        out.add(new Template("pod", "POD")
                .role("Riset", "market_scan_breadth", "microstock_research_qa")
                .role("Visual/Desain", "faztcher_pod_design", "canvas-design")
                .role("Penulis", "metadata-management", "social_publishing")
                .role("QC", "qc_skill", "release-checklist"));

        out.add(new Template("custom", "Proyek Custom"));

        return out;
    }

    private ProjectTemplates() {
    }
}
