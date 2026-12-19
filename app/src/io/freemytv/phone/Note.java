package io.freemytv.phone;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/** One short line at a time: a low-end phone shows the newest message and cancels the rest. */
final class Note {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static android.widget.Toast last;

    private Note() {}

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
}
