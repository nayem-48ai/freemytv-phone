package io.freemytv.phone;

import android.app.Activity;
import android.content.Intent;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** The parts every screen shares: the scrolled column inside the main view, and the top bar. */
abstract class Screen extends Activity {
    LinearLayout body;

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
        body = Ui.column(a);
        int side = Ui.dp(a, 14), top = Ui.dp(a, 8);
        body.setPadding(side, top, side, Ui.dp(a, 28));
        body.setFitsSystemWindows(true);
        scroll.addView(body);
        setContentView(scroll);
        if (back) {
            LinearLayout bar = Ui.row(a);
            android.widget.TextView arrow = Ui.text(a, "‹ Back", 16, Ui.ACCENT);
            arrow.setPadding(0, Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10));
            arrow.setOnClickListener(v -> finish());
            bar.addView(arrow);
            if (title != null && !title.isEmpty()) {
                android.widget.TextView t = Ui.text(a, title, 17, Ui.DIM);
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                lp.leftMargin = Ui.dp(a, 8);
                bar.addView(t, lp);
            }
            body.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    /** A "Finding your TV… / Working…" line that can be replaced by `done()`. */
    LinearLayout progressCard(String text) {
        LinearLayout card = Ui.card(this);
        android.widget.TextView t = Ui.body(this, text);
        t.setId(R_ID_STATUS);
        card.addView(t);
        return card;
    }

    void status(String text) {
        android.widget.TextView t = findViewById(R_ID_STATUS);
        if (t != null) t.setText(text);
    }

    /** The screen's one status line, wherever it is (each screen shows a message while it works). */
    android.widget.TextView statusView;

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
