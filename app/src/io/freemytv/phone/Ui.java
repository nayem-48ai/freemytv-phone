package io.freemytv.phone;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The few views every screen is built from, made in code: the app has no XML layouts and no library, so it stays small
 * and starts fast on a low-end phone.
 *
 * <p>The shape follows the TV app's own screens (and the Clean Your TV app beside it): a dark, slightly blue-black
 * ground, a hero at the top with the TV's name and one big number or word, cards with soft corners and a hairline,
 * full-width action tiles with a colored icon square, and one green button per screen that does the next thing.
 */
final class Ui {
    private Ui() {}

    static final int BG = 0xff0b0f13, BG_2 = 0xff0e141a,
            CARD = 0xff151c23, CARD_2 = 0xff1d262f, LINE = 0xff2a3540,
            TEXT = 0xffeef3f1, DIM = 0xff8fa0a9, FAINT = 0xff61707a,
            ACCENT = 0xff4cc38a, ON_ACCENT = 0xff05150c,
            WARN = 0xffe5b054, DANGER = 0xffe5695b, ACCENT_2 = 0xff5aa9ff,
            PURPLE = 0xffb48cf2, PINK = 0xffef7ba8;

    /** The palette the hero's gradient walks through, per screen mood. */
    static final int[][] HERO = {
            {0xff103c2c, 0xff0b0f13},   // green: the TV, everything healthy
            {0xff2a1d44, 0xff0b0f13},   // violet: looks, settings
            {0xff0d2c44, 0xff0b0f13},   // blue: downloads, updates
            {0xff3c2418, 0xff0b0f13},   // amber: WalaTV, attention
    };

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** A rounded box of one color (used for cards, pills and the big buttons). */
    static GradientDrawable box(Context c, int color, float radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        if (strokeColor != 0) d.setStroke(Math.max(1, dp(c, 1)), strokeColor);
        return d;
    }

    /** A two-stop gradient box: the hero, a selected card, the progress track. */
    static GradientDrawable shade(Context c, int from, int to, float radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{from, to});
        d.setCornerRadius(dp(c, radiusDp));
        if (strokeColor != 0) d.setStroke(Math.max(1, dp(c, 1)), strokeColor);
        return d;
    }

    /** The screen's hero: a tall gradient block with an overline, a big line and a quiet one under it. */
    static LinearLayout hero(Context c, int[] mood) {
        LinearLayout h = column(c);
        h.setBackground(shade(c, mood[0], mood[1], 26, LINE));
        int p = dp(c, 20);
        h.setPadding(p, dp(c, 18), p, dp(c, 20));
        return h;
    }

    /** The small line above a hero's big line ("THIS PHONE'S TV"). */
    static TextView overline(Context c, String s) {
        TextView t = text(c, s.toUpperCase(java.util.Locale.US), 10.5f, DIM);
        t.setLetterSpacing(0.16f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** The hero's big word: a count, a mode, a name. */
    static TextView display(Context c, String s) {
        TextView t = text(c, s, 30, TEXT);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setLetterSpacing(-0.02f);
        t.setPadding(0, dp(c, 4), 0, dp(c, 2));
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** A card: the container every group of rows sits in. */
    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(box(c, CARD, 20, LINE));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    /** A card with no padding, for lists that draw their own dividers edge to edge. */
    static LinearLayout list(Context c) {
        LinearLayout l = column(c);
        l.setBackground(box(c, CARD, 20, LINE));
        return l;
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(dp(c, 2.5f), 1f);
        return t;
    }

    static TextView title(Context c, String s) {
        TextView t = text(c, s, 21, TEXT);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static TextView section(Context c, String s) {
        TextView t = text(c, s.toUpperCase(java.util.Locale.US), 10.5f, FAINT);
        t.setLetterSpacing(0.14f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(c, 20);
        lp.bottomMargin = dp(c, 8);
        lp.leftMargin = dp(c, 6);
        t.setLayoutParams(lp);
        return t;
    }

    static TextView body(Context c, String s) {
        return text(c, s, 13.5f, DIM);
    }

    /** A small rounded label, e.g. the mode ("FREE MY TV") or a count. */
    static TextView pill(Context c, String s, int fg, int bg) {
        TextView t = text(c, s, 11, fg);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setLetterSpacing(0.06f);
        t.setBackground(box(c, bg, 99, 0));
        int h = dp(c, 9), v = dp(c, 4);
        t.setPadding(h, v, h, v);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    static Button button(Context c, String s, boolean primary) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15.5f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(primary ? ON_ACCENT : TEXT);
        int color = primary ? ACCENT : CARD_2;
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary ? 0x33000000 : 0x22ffffff),
                box(c, color, 16, primary ? 0 : LINE), null));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 50));
        b.setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13));
        return b;
    }

    static Button ghost(Context c, String s) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14.5f);
        b.setTextColor(ACCENT);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff), box(c, 0, 16, LINE), null));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 46));
        return b;
    }

    /**
     * One full-width action row: a colored icon square, a title and a quiet line, and a chevron. The whole row is the
     * tap (a Button would bring its own frame into the card).
     */
    static LinearLayout actionRow(Context c, String icon, int iconColor, String title, String hint, Runnable tap) {
        LinearLayout row = row(c);
        int p = dp(c, 16), v = dp(c, 14);
        row.setPadding(p, v, dp(c, 12), v);
        row.addView(icon(c, icon, iconColor));
        LinearLayout words = column(c);
        TextView t = text(c, title, 15.5f, TEXT);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        words.addView(t);
        if (hint != null && !hint.isEmpty()) words.addView(body(c, hint));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = dp(c, 14);
        row.addView(words, lp);
        row.addView(text(c, "›", 22, FAINT));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x14ffffff), null, null));
        if (tap != null) {
            row.setOnClickListener(v2 -> tap.run());
            row.setClickable(true);
        } else {
            row.setAlpha(0.42f);
        }
        return row;
    }

    /** A 40 dp rounded square with one character in it: the row's color mark, no icon font or bitmap needed. */
    static TextView icon(Context c, String glyph, int color) {
        TextView t = text(c, glyph, 17, color);
        t.setGravity(Gravity.CENTER);
        int s = dp(c, 40);
        t.setBackground(box(c, tint(color, 0.16f), 12, 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return t;
    }

    /** `color` at `alpha` over the screen's ground, for the icon squares and selected states. */
    static int tint(int color, float alpha) {
        return Color.argb(Math.round(alpha * 255), Color.red(color), Color.green(color), Color.blue(color));
    }

    /** A label on the left and a value (or a row of controls) on the right. */
    static LinearLayout settingRow(Context c) {
        LinearLayout l = row(c);
        int v = dp(c, 12);
        l.setPadding(0, v, 0, v);
        return l;
    }

    static TextView label(Context c, String s) {
        TextView t = text(c, s, 15, TEXT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        t.setLayoutParams(lp);
        return t;
    }

    static void divider(Context c, LinearLayout into) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 0.6f)));
        lp.leftMargin = dp(c, 16);
        into.addView(v, lp);
    }

    /** A divider that starts after the icon column (inside a padded list). */
    static void insetDivider(Context c, LinearLayout into) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 0.6f)));
        lp.leftMargin = dp(c, 70);
        into.addView(v, lp);
    }

    static void space(Context c, LinearLayout into, float dp) {
        View v = new View(c);
        into.addView(v, new LinearLayout.LayoutParams(-1, dp(c, dp)));
    }

    /** Margins for a screen's cards: the padding around the scroll column. */
    static LinearLayout.LayoutParams cardLp(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(c, 12);
        return lp;
    }

    /** A body that can be long: wrapped, selectable, and never cut off. */
    static void addBody(LinearLayout into, TextView t) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(t.getContext(), 6);
        into.addView(t, lp);
    }

    static void add(LinearLayout into, View v) {
        into.addView(v, new LinearLayout.LayoutParams(-1, -2));
    }

    static void addWithTop(LinearLayout into, View v, float dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(v.getContext(), dp);
        into.addView(v, lp);
    }

    /** The whole screen: dark background and an inset-safe scroll column. */
    static LinearLayout screen(Activity a) {
        LinearLayout root = column(a);
        root.setBackgroundColor(BG);
        if (Build.VERSION.SDK_INT >= 21) root.setFitsSystemWindows(true);
        int side = dp(a, 14), top = dp(a, 10), bottom = dp(a, 28);
        root.setPadding(side, top, side, bottom);
        return root;
    }

    static void weight(View v, int weight) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) ((LinearLayout.LayoutParams) lp).weight = weight;
        v.setLayoutParams(lp);
    }

    /** A thin line of color, e.g. under a section heading. */
    static View accentLine(Context c, int color) {
        View v = new View(c);
        v.setBackground(box(c, color, 99, 0));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 34), Math.max(2, dp(c, 3))));
        return v;
    }
}
