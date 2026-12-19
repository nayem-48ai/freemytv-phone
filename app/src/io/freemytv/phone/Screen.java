package io.freemytv.phone;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Every page's frame: one scroll column of cards, an optional back bar, and the bottom bar with the five places. The
 * content view is set exactly once in {@code onCreate} (setting it twice detaches the scroll column and crashes the
 * app, which is what the first 1.3 build did).
 */
abstract class Screen extends Activity {
    LinearLayout body;
    private ScrollView scroll;
    private LinearLayout nav;
    private boolean laid;

    /** The five places. One is lit in the bottom bar; a page that is a step inside one names none. */
    enum Place {
        HOME("Home", "\u25c9"), TV("TV", "\u25a3"), WALATV("WalaTV", "\u25b6"), LOOKS("Looks", "\u25a4"),
        SETTINGS("Settings", "\u2699");

        final String label, glyph;

        Place(String label, String glyph) {
            this.label = label;
            this.glyph = glyph;
        }
    }

    Place place() {
        return null;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        laid = false;
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    /** Each page fills itself here. It may be called often: it only reads a little state. */
    abstract void refresh();

    /** Builds the frame once, then fills `body`. Every page calls this in onCreate. */
    void setUp(Activity a, String title, boolean back) {
        if (laid) return;
        laid = true;

        scroll = new ScrollView(a);
        scroll.setBackgroundColor(0xff0b1016);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);

        body = FixUi.col(a);
        int side = FixUi.dp(a, 16);
        body.setPadding(side, FixUi.dp(a, 8), side, FixUi.dp(a, 30));

        if (back) {
            LinearLayout bar = FixUi.row(a);
            bar.setPadding(0, FixUi.dp(a, 10), 0, FixUi.dp(a, 6));
            TextView arrow = FixUi.strong(a, "\u2039", 30, 0xff40cf8a);
            arrow.setPadding(FixUi.dp(a, 2), 0, FixUi.dp(a, 14), FixUi.dp(a, 6));
            arrow.setOnClickListener(v -> finish());
            bar.addView(arrow);
            if (title != null && !title.isEmpty()) {
                TextView t = FixUi.strong(a, title, 17, 0xffeef5f1);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            }
            body.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        }

        Host.detach(body);
        body.setLayoutParams(new ScrollView.LayoutParams(-1, -2));
        scroll.addView(body);

        if (place() == null) {
            setContentView(scroll);
            return;
        }

        FrameLayout frame = new FrameLayout(a);
        frame.setBackgroundColor(0xff0b1016);
        Host.detach(scroll);
        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        nav = navBar(a);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(FixUi.dp(a, 12), 0, FixUi.dp(a, 12), FixUi.dp(a, 12));
        frame.addView(nav, lp);

        // The column gets the bar's height as padding, so the last card is reachable and never hides under it.
        scroll.setPadding(0, 0, 0, FixUi.dp(a, 92));
        setContentView(frame);
    }

    /** The floating bar: five places, the current one lit. A tap on the lit one scrolls back to the top. */
    private LinearLayout navBar(Activity a) {
        LinearLayout bar = FixUi.row(a);
        bar.setGravity(Gravity.CENTER);
        bar.setBackground(FixUi.round(a, 0xf21a2430, 26, 0xff2b3742));
        bar.setPadding(FixUi.dp(a, 6), FixUi.dp(a, 7), FixUi.dp(a, 6), FixUi.dp(a, 7));
        for (Place p : Place.values()) {
            boolean here = p == place();
            LinearLayout one = FixUi.col(a);
            one.setGravity(Gravity.CENTER);
            one.setPadding(FixUi.dp(a, 2), FixUi.dp(a, 4), FixUi.dp(a, 2), FixUi.dp(a, 4));
            TextView glyph = FixUi.text(a, p.glyph, 19, here ? 0xff40cf8a : 0xff74838d);
            glyph.setGravity(Gravity.CENTER);
            TextView label = FixUi.strong(a, p.label, 10f, here ? 0xff40cf8a : 0xff74838d);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            one.addView(glyph);
            one.addView(label);
            if (here) one.setBackground(FixUi.round(a, FixUi.tint(0xff40cf8a, 0.10f), 16, 0));
            one.setOnClickListener(v -> {
                if (here) {
                    if (scroll != null) scroll.smoothScrollTo(0, 0);
                    return;
                }
                switch (p) {
                    case HOME: open(MainActivity.class); break;
                    case TV: open(AnalyseActivity.class); break;
                    case WALATV: open(WalaActivity.class); break;
                    case LOOKS: open(LooksActivity.class); break;
                    case SETTINGS: open(SettingsActivity.class); break;
                }
            });
            bar.addView(one, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return bar;
    }

    // --- The small pieces pages share -------------------------------------------------------------------------

    /** The top line of a page: a label above a big word, and a pill on the right when there is a state to name. */
    LinearLayout header(String overline, String big) {
        return header(overline, big, null, 0, 0);
    }

    LinearLayout header(String overline, String big, String pill, int pillFg, int pillBg) {
        LinearLayout head = FixUi.row(this);
        head.setPadding(0, FixUi.dp(this, 14), 0, FixUi.dp(this, 4));
        LinearLayout words = FixUi.col(this);
        words.addView(FixUi.label(this, overline));
        words.addView(FixUi.big(this, big));
        head.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        if (pill != null) {
            TextView p = FixUi.pill(this, pill, pillFg, pillBg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = FixUi.dp(this, 8);
            head.addView(p, lp);
        }
        body.addView(head, new LinearLayout.LayoutParams(-1, -2));
        return head;
    }

    /** A line of explanation under the header. */
    void lede(String text) {
        TextView t = FixUi.hint(this, text);
        t.setPadding(0, FixUi.dp(this, 6), 0, FixUi.dp(this, 6));
        body.addView(t, new LinearLayout.LayoutParams(-1, -2));
        FixUi.space(body, 14);
    }

    /** A section title with air above it. */
    void section(String text) {
        TextView t = FixUi.label(this, text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = FixUi.dp(this, 22);
        lp.bottomMargin = FixUi.dp(this, 8);
        lp.leftMargin = FixUi.dp(this, 4);
        body.addView(t, lp);
    }

    /** The one message the page shows at its foot (set by `note`). */
    private TextView noteView;

    /** Adds the page's message slot at the bottom and returns it, so a page can write into it as work runs. */
    TextView noteSlot() {
        noteView = FixUi.hint(this, "");
        noteView.setTextColor(0xff8fe0b8);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = FixUi.dp(this, 10);
        body.addView(noteView, lp);
        return noteView;
    }

    /** The page's message, under other names the older pages use. */
    void statusLine(String text) {
        note(text);
    }

    void note(String text) {
        if (noteView == null) noteSlot();
        noteView.setText(text == null ? "" : text);
    }

    /** A colored block at the top of a page, for the pages that still build their own headline. */
    LinearLayout addHero(int[] mood) {
        LinearLayout hero = FixUi.col(this);
        hero.setBackground(FixUi.round(this, mood[0], 24, 0xff2b3742));
        int p = FixUi.dp(this, 18);
        hero.setPadding(p, p, p, p);
        body.addView(hero, new LinearLayout.LayoutParams(-1, -2));
        FixUi.space(body, 14);
        return hero;
    }

    /** A card whose first line can be replaced by `status(...)`. */
    LinearLayout progressCard(String text) {
        LinearLayout card = FixUi.card(this);
        TextView t = FixUi.hint(this, text);
        t.setId(R_ID_STATUS);
        card.addView(t);
        return card;
    }

    void open(Class<?> target) {
        startActivity(new Intent(this, target));
    }

    void open(Class<?> target, String key, String value) {
        startActivity(new Intent(this, target).putExtra(key, value));
    }

    /** The app's own version, read from the package (never typed in). */
    String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    static final int R_ID_STATUS = 0x7f000001;

    /** Kept for the pages that still use it. */
    void status(String text) {
        View v = findViewById(R_ID_STATUS);
        if (v instanceof TextView) ((TextView) v).setText(text);
    }
}
