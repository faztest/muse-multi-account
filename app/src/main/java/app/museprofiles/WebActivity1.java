package app.museprofiles;

/** Profile slot 1 — runs in process :p1 with data directory suffix "profile_1". */
public class WebActivity1 extends BaseWebActivity {
    @Override
    protected int getSlot() {
        return 1;
    }
}
