package io.freemytv.phone;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The parts every screen shares: the scrolled column, the top bar, the hero, the bottom navigation and the one-line
 * status. One screen = one scroll column of cards, so a low-end phone measures a dozen views, never a grid of them.
 */
abstract class Screen extends Activity {
    LinearLayout body;

    /** The five destinations the bottom bar shows; each screen names itself so the right one is lit. */
    enum Place {
        HOME("Home", "\u25c9"), TV("TV", "\u25a3"), WALATV("WalaTV", "\u25b6"), LOOKS("Looks", "\u25a4"),
        SETTINGS("Settings", "\u2699");

        final String label, glyph;

        Place(String label, String glyph) {
            this.label = label;
            this.glyph = glyph;
        }
    }

    /** Which destination this screen is; null for screens that are a step inside one (Find TV, Download). */
    Place place() {
        return null;
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    /** Each screen builds itself again here (cheap: a handful of views). */
    abstract void refresh();

    /** Sets up the scrolled column; every screen calls this in onCreate before it fills `body`. */
    void setUp(Activity a, String title, boolean back) {
        ScrollView scroll = new ScrollView(a);
        scroll.setBackgroundColor(Ui.BG);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        body = Ui.column(a);
        int side = Ui.dp(a, 14), top = Ui.dp(a, 6);
        body.setPadding(side, top, side, Ui.dp(a, 26));
        body.setFitsSystemWindows(true);
        if (back) {
            LinearLayout bar = Ui.row(a);
            int v = Ui.dp(a, 12);
            bar.setPadding(0, v, 0, v);
            TextView arrow = Ui.text(a, "\u2039", 26, Ui.ACCENT);
            arrow.setPadding(Ui.dp(a, 2), 0, Ui.dp(a, 12), Ui.dp(a, 4));
            arrow.setOnClickListener(v2 -> finish());
            bar.addView(arrow);
            if (title != null && !title.isEmpty()) {
                TextView t = Ui.text(a, title, 16.5f, Ui.TEXT);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                bar.addView(t, lp);
            }
            body.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        }
        scroll.addView(body);
        setContentView(scroll);

        if (place() != null) {
            // The bottom bar floats over the scroll column: it never scrolls with the cards, and the column gets bottom
            // padding the size of the bar so its last card can still be read.
            android.widget.FrameLayout frame = new android.widget.FrameLayout(a);
            frame.setBackgroundColor(Ui.BG);
            frame.addView(scroll, new android.widget.FrameLayout.LayoutParams(-1, -1));
            scroll.setPadding(0, 0, 0, Ui.dp(a, 84));
            nav = navBar(a);
            android.widget.FrameLayout.LayoutParams lp =
                    new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            lp.setMargins(Ui.dp(a, 10), 0, Ui.dp(a, 10), Ui.dp(a, 10));
            frame.addView(nav, lp);
            setContentView(frame);
        }
    }

    private LinearLayout nav;

    /** The floating bottom bar: five destinations, the current one lit. */
    private LinearLayout navBar(Activity a) {
        LinearLayout bar = Ui.row(a);
        bar.setGravity(Gravity.CENTER);
        bar.setBackground(Ui.shade(a, 0xf71a232c, 0xf7121a21, 22, Ui.LINE));
        bar.setPadding(Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8));
        for (Place place : Place.values()) {
            LinearLayout one = Ui.column(a);
            one.setGravity(Gravity.CENTER);
            one.setPadding(Ui.dp(a, 2), Ui.dp(a, 2), Ui.dp(a, 2), Ui.dp(a, 2));
            boolean here = place == place();
            TextView glyph = Ui.text(a, place.glyph, 18, here ? Ui.ACCENT : Ui.FAINT);
            glyph.setGravity(Gravity.CENTER);
            TextView label = Ui.text(a, place.label, 10, here ? Ui.ACCENT : Ui.FAINT);
            label.setGravity(Gravity.CENTER);
            one.addView(glyph);
            one.addView(label);
            one.setBackground(here ? Ui.box(a, Ui.tint(Ui.ACCENT, 0.10f), 14, 0) : null);
            one.setOnClickListener(v -> {
                if (place == place()) return;
                switch (place) {
                    case HOME: open(MainActivity.class); break;
                    case TV: open(AnalyseActivity.class); break;
                    case WALATV: open(WalaActivity.class); break;
                    case LOOKS: open(LooksActivity.class); break;
                    case SETTINGS: open(SettingsActivity.class); break;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            bar.addView(one, lp);
        }
        return bar;
    }

    /** The screen's hero at the top: already inside the scroll column, full width. */
    LinearLayout addHero(int[] mood) {
        LinearLayout hero = Ui.hero(this, mood);
        body.addView(hero, new LinearLayout.LayoutParams(-1, -2));
        Ui.space(this, body, 14);
        return hero;
    }

    /** A "Finding your TV… / Working…" line that can be replaced by `done()`. */
    LinearLayout progressCard(String text) {
        LinearLayout card = Ui.card(this);
        TextView t = Ui.body(this, text);
        t.setId(R_ID_STATUS);
        card.addView(t);
        return card;
    }

    void status(String text) {
        TextView t = findViewById(R_ID_STATUS);
        if (t != null) t.setText(text);
    }

    /** The screen's one status line, wherever it is (each screen shows a message while it works). */
    TextView statusView;

    void statusLine(String text) {
        if (statusView != null) statusView.setText(text);
    }

    /** A plain navigation button row for the screens' feet. */
    void open(Class<?> target) {
        startActivity(new Intent(this, target));
    }

    /** The same, with one word for the screen to read (which app a download is for). */
    void open(Class<?> target, String key, String value) {
        startActivity(new Intent(this, target).putExtra(key, value));
    }

    static final int R_ID_STATUS = 0x7f000001;
}
