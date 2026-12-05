package app.museprofiles.gecko;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Settings for Muse Profiles GX:
 *  - keep the screen on while a profile is open
 *  - reopen the last used profile when the app starts
 *  - start page (Home) URL for every profile
 *  - about: app + engine versions
 * Per-profile actions (rename, role, group, delete) live in the
 * profile list's Edit dialog; reset/log-out lives in the profile's
 * own Menu while browsing.
 */
public class SettingsActivity extends Activity {

    private AppSettings settings;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new AppSettings(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));
        root.setBackgroundColor(0xFFFAFAFA);

        TextView title = new TextView(this);
        title.setText("Settings");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFF212121);
        root.addView(title);

        CheckBox keepScreen = checkBox(root,
                "Layar tetap menyala saat profil dibuka",
                settings.keepScreenOn());
        keepScreen.setOnCheckedChangeListener(
                (v, checked) -> settings.setKeepScreenOn(checked));

        CheckBox resume = checkBox(root,
                "Buka profil terakhir saat aplikasi dibuka",
                settings.resumeLast());
        resume.setOnCheckedChangeListener(
                (v, checked) -> settings.setResumeLast(checked));

        TextView homeLabel = new TextView(this);
        homeLabel.setText("Halaman awal (Home) untuk semua profil");
        homeLabel.setTextSize(14);
        homeLabel.setTextColor(0xFF212121);
        homeLabel.setPadding(0, dp(20), 0, dp(4));
        root.addView(homeLabel);

        final EditText homeInput = new EditText(this);
        homeInput.setText(settings.homeUrl());
        homeInput.setSingleLine(true);
        homeInput.setHint(AppSettings.DEFAULT_HOME_URL);
        root.addView(homeInput);

        Button save = new Button(this);
        save.setText("Save start page");
        save.setOnClickListener(v -> {
            String url = homeInput.getText().toString().trim();
            if (!url.isEmpty() && !url.contains("://")) {
                url = "https://" + url;
                homeInput.setText(url);
            }
            settings.setHomeUrl(url);
            Toast.makeText(this, "Start page saved.", Toast.LENGTH_SHORT).show();
        });
        root.addView(save);

        TextView about = new TextView(this);
        about.setText(aboutText());
        about.setTextSize(12);
        about.setTextColor(0xFF757575);
        about.setPadding(0, dp(24), 0, 0);
        root.addView(about);

        setContentView(root);
    }

    private CheckBox checkBox(LinearLayout root, String label, boolean checked) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setTextSize(15);
        cb.setChecked(checked);
        cb.setPadding(0, dp(10), 0, dp(2));
        root.addView(cb, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return cb;
    }

    private String aboutText() {
        String version = "?";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = info.versionName;
        } catch (Exception ignored) {
        }
        return "Muse Profiles GX " + version + "\n"
                + "Engine: GeckoView (Firefox), storage per profile dipisah "
                + "dengan contextId.\n"
                + "Reset / log out satu profil: buka profilnya, lalu Menu → "
                + "Reset profile.";
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
