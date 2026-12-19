package io.freemytv.phone;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.WeakHashMap;

/**
 * One short message at a time, shown as a bar at the bottom of the screen it belongs to: it can be read while a long
 * job runs (a Toast vanishes in two seconds), it can be dismissed with a tap, and a low-end phone never stacks them —
 * the newest message replaces the one before it.
 */
final class Note {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, LinearLayout> BARS = new WeakHashMap<>();
    private static android.widget.Toast last;

    private Note() {}

    /** A plain Toast, for places with no Activity at hand. */
    static void show(Context c, String message) {
        MAIN.post(() -> {
            try {
                if (last != null) last.cancel();
                last = android.widget.Toast.makeText(c.getApplicationContext(), message, android.widget.Toast.LENGTH_SHORT);
                last.show();
            } catch (RuntimeException ignored) {
                // a phone that is going away: nothing to show it on
            }
        });
    }

    /** A bar at the bottom of `a`, which fades after a few seconds. */
    static void bar(Activity a, String message) {
        bar(a, message, 3600);
    }

    /** A bar that stays until the next message (for a step the person has to act on). */
    static void stay(Activity a, String message) {
        bar(a, message, 0);
    }

    private static void bar(Activity a, String message, int hideAfterMs) {
        if (a == null || a.isDestroyed()) return;
        MAIN.post(() -> {
            try {
                LinearLayout found = BARS.get(a);
                final LinearLayout bar;
                if (found == null) {
                    bar = Ui.row(a);
                    bar.setBackground(Ui.box(a, 0xf2151c23, 14, Ui.LINE));
                    int h = Ui.dp(a, 14), v = Ui.dp(a, 11);
                    bar.setPadding(h, v, h, v);
                    bar.setVisibility(View.GONE);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2);
                    lp.gravity = Gravity.BOTTOM;
                    lp.setMargins(Ui.dp(a, 14), 0, Ui.dp(a, 14), Ui.dp(a, 20));
                    ViewGroup root = a.findViewById(android.R.id.content);
                    if (root instanceof ViewGroup) ((ViewGroup) root).addView(bar, lp);
                    BARS.put(a, bar);
                } else {
                    bar = found;
                }
                bar.removeAllViews();
                TextView text = Ui.text(a, message, 13.5f, Ui.TEXT);
                bar.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
                TextView close = Ui.text(a, "\u2715", 15, Ui.FAINT);
                close.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 2), 0);
                close.setOnClickListener(v -> hide(bar));
                bar.addView(close);
                bar.setAlpha(bar.getVisibility() == View.VISIBLE ? 1f : 0f);
                bar.setVisibility(View.VISIBLE);
                bar.animate().alpha(1f).setDuration(160).start();
                bar.animate().cancel();
                if (hideAfterMs > 0) bar.postDelayed(() -> hide(bar), hideAfterMs);
            } catch (RuntimeException ignored) {
                // a window that is closing: the message is lost, the work isn't
            }
        });
    }

    private static void hide(LinearLayout bar) {
        if (bar == null || bar.getVisibility() != View.VISIBLE) return;
        bar.animate().alpha(0f).setDuration(220).withEndAction(() -> bar.setVisibility(View.GONE)).start();
    }
}
