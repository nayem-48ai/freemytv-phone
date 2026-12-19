package io.freemytv.phone;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The screen kit, sized for a hand: one big card that says what to do next, then quiet rows under it. Values are the
 * app's own, so it is unchanged when the app is opened on a low-end phone at a small size.
 *
 * <p>This is a separate class from {@link Ui} on purpose: the pages that step into a task (find the TV, install it,
 * download) keep their frame, only the main pages are rebuilt around this.
 */
final class FixUi {
    private FixUi() {}

    /** The sizes every page agrees on, so the type does not jump between screens. */
    static final float H1 = 34, H2 = 22, BODY = 15, HINT = 13.5f, LABEL = 11;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** The app's ground, a hair lighter at the top so a tall phone does not look like a hole. */
    static GradientDrawable ground(Context c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff101820, 0xff0b1016});
        d.setCornerRadius(0);
        return d;
    }

    /** A card: rounded, one step above the ground, with a hairline so it reads on a dull screen. */
    static GradientDrawable cardBg(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0xff18212a);
        d.setCornerRadius(dp(c, 22));
        d.setStroke(Math.max(1, dp(c, 1)), 0xff2b3742);
        return d;
    }

    static GradientDrawable round(Context c, int color, float radiusDp, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) d.setStroke(Math.max(1, dp(c, 1)), stroke);
        return d;
    }

    static LinearLayout page(Activity a) {
        LinearLayout l = new Host(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(0xff0b1016);
        return l;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new Host(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new Host(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(dp(c, 3), 1f);
        return t;
    }

    static TextView strong(Context c, String s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static TextView big(Context c, String s) {
        TextView t = text(c, s, H1, 0xffeef5f1);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setLetterSpacing(-0.025f);
        t.setLineSpacing(dp(c, 2), 1f);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    static TextView label(Context c, String s) {
        TextView t = strong(c, s.toUpperCase(java.util.Locale.US), LABEL, 0xff7d8d97);
        t.setLetterSpacing(0.14f);
        return t;
    }

    static TextView hint(Context c, String s) {
        return text(c, s, HINT, 0xff94a4ae);
    }

    static TextView body(Context c, String s) {
        return text(c, s, BODY, 0xffc9d5da);
    }

    static TextView pill(Context c, String s, int fg, int bg) {
        TextView t = strong(c, s, 11.5f, fg);
        t.setLetterSpacing(0.05f);
        t.setBackground(round(c, bg, 99, 0));
        int h = dp(c, 10), v = dp(c, 4);
        t.setPadding(h, v, h, v);
        t.setSingleLine(true);
        t.setMaxWidth(dp(c, 200));
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    /**
     * The one thing to do on this page: a tall, green button. It is a real Button because the page may need to disable
     * it, but it is flat and full width so it reads as part of the card.
     */
    static Button primary(Context c, String s) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(0xff06210f);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), round(c, 0xff40cf8a, 18, 0), null));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 56));
        b.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14));
        return b;
    }

    /** A second choice, quiet, beside or under the primary one. */
    static Button quiet(Context c, String s) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15.5f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(0xffd7e2e6);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff), round(c, 0xff202b35, 18, 0xff2b3742), null));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 16), dp(c, 13), dp(c, 16), dp(c, 13));
        return b;
    }

    /**
     * One row that is the tap: a colored dot, a title, a hint and a chevron. `tap == null` renders it dimmed (a step
     * that needs the TV first), which is how the locked rows teach the order of the app.
     */
    static LinearLayout row(Context c, String mark, int color, String title, String hint, Runnable tap) {
        LinearLayout r = row(c);
        int h = dp(c, 16), v = dp(c, 13);
        r.setPadding(h, v, dp(c, 12), v);
        TextView m = strong(c, mark, 16, color);
        m.setGravity(Gravity.CENTER);
        int s = dp(c, 38);
        m.setBackground(round(c, tint(color, 0.15f), 12, 0));
        r.addView(m, new LinearLayout.LayoutParams(s, s));
        LinearLayout words = col(c);
        TextView t = strong(c, title, 16, 0xffeef5f1);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(t);
        if (hint != null && !hint.isEmpty()) words.addView(hint(c, hint));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = dp(c, 14);
        r.addView(words, lp);
        r.addView(text(c, "\u203a", 22, 0xff5d6c76));
        if (tap != null) {
            r.setBackground(new RippleDrawable(ColorStateList.valueOf(0x18ffffff), null, null));
            r.setOnClickListener(v2 -> tap.run());
            r.setClickable(true);
        } else {
            r.setAlpha(0.45f);
        }
        return r;
    }

    static int tint(int color, float alpha) {
        return android.graphics.Color.argb(Math.round(alpha * 255),
                android.graphics.Color.red(color), android.graphics.Color.green(color), android.graphics.Color.blue(color));
    }

    static void divider(Context c, LinearLayout into) {
        View v = new View(c);
        v.setBackgroundColor(0xff232e38);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 0.7f)));
        lp.leftMargin = dp(c, 68);
        into.addView(v, lp);
    }

    static void space(LinearLayout into, float dp) {
        View v = new View(into.getContext());
        into.addView(v, new LinearLayout.LayoutParams(-1, dp(into.getContext(), dp)));
    }

    static void add(LinearLayout into, View v) {
        into.addView(v, new LinearLayout.LayoutParams(-1, -2));
    }

    static void addWithTop(LinearLayout into, View v, float dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(into.getContext(), dp);
        into.addView(v, lp);
    }

    /** A card with standard padding, ready for a stack of rows. */
    static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(cardBg(c));
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        return l;
    }

    /** A card with no padding, for rows that draw their own dividers edge to edge. */
    static LinearLayout sheet(Context c) {
        LinearLayout l = col(c);
        l.setBackground(cardBg(c));
        return l;
    }

    static LinearLayout.LayoutParams full(Context c, float bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(c, bottomDp);
        return lp;
    }
}
