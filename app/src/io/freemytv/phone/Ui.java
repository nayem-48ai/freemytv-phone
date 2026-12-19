package io.freemytv.phone;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The few views every screen is built from, made in code: the app has no XML layouts and no library, so it stays small
 * and starts fast on a low-end phone. One dark palette, one card shape, one button shape.
 */
final class Ui {
    private Ui() {}

    static final int BG = 0xff0e1114, CARD = 0xff171c21, CARD_2 = 0xff1f262c, LINE = 0xff2a333a,
            TEXT = 0xffedf2f0, DIM = 0xff93a1a8, ACCENT = 0xff4cc38a, ON_ACCENT = 0xff07140d,
            WARN = 0xffe5a54b, DANGER = 0xffe5695b, ACCENT_2 = 0xff58a6ff;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** A rounded box of one color (used for cards, pills and the big buttons). */
    static GradientDrawable box(Context c, int color, float radiusDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        if (strokeColor != 0) d.setStroke(dp(c, 1), strokeColor);
        return d;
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
        l.setBackground(box(c, CARD, 18, LINE));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(dp(c, 2), 1f);
        return t;
    }

    static TextView title(Context c, String s) {
        TextView t = text(c, s, 20, TEXT);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static TextView section(Context c, String s) {
        TextView t = text(c, s.toUpperCase(java.util.Locale.US), 11, DIM);
        t.setLetterSpacing(0.12f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(c, 18);
        lp.bottomMargin = dp(c, 6);
        lp.leftMargin = dp(c, 6);
        t.setLayoutParams(lp);
        return t;
    }

    static TextView body(Context c, String s) {
        return text(c, s, 14, DIM);
    }

    /** A small rounded label, e.g. the mode ("Free My TV") or a count. */
    static TextView pill(Context c, String s, int fg, int bg) {
        TextView t = text(c, s, 12, fg);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setBackground(box(c, bg, 99, 0));
        int h = dp(c, 5), v = dp(c, 2);
        t.setPadding(h, v, h, v);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static Button button(Context c, String s, boolean primary) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(primary ? ON_ACCENT : TEXT);
        int color = primary ? ACCENT : CARD_2;
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary ? 0x33000000 : 0x22ffffff),
                box(c, color, 14, primary ? 0 : LINE), null));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 18), dp(c, 12), dp(c, 18), dp(c, 12));
        return b;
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
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 0.7f)));
        lp.topMargin = dp(c, 2);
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
}
