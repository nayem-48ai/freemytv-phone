package io.freemytv.phone;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The app's one background lane for TV work. Every ADB command runs here, one at a time in the order asked, so two
 * screens can never write into the same socket. Results come back on the main thread; a screen that has been closed
 * simply ignores its answer.
 *
 * <p>One thread only, and it is a single thread rather than a pool: ADB is a stream, and the work is seconds long, so
 * keeping one connection per action is both simpler and lighter on a low-end phone than pooling sockets.
 */
final class Talk {
    interface Then<T> {
        void ok(T value);

        void failed(String message);
    }

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "free-my-tv-talk");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** A task that may use the TV's ADB connection. */
    interface WithTv<T> {
        T run(Tv tv) throws Exception;
    }

    private Talk() {}

    /** Connects (showing the TV's permission prompt when it asks for one), runs `work`, then closes. */
    static <T> void onTv(Activity screen, WithTv<T> work, Then<T> then) {
        String host = new Store(screen).host();
        int port = new Store(screen).port();
        if (host.isEmpty() || port == 0) {
            then.failed("No TV yet. Find your TV first.");
            return;
        }
        WORK.execute(() -> {
            Adb.Connection connection = null;
            try {
                connection = Adb.Connection.open(screen, host, port, () -> MAIN.post(() -> {
                    if (isShown(screen)) Note.show(screen, "Allow USB debugging on the TV for \"" + Discovery.phoneName() + "\".");
                }));

                // A TV that has never had Free My TV still works: install it from its GitHub release over this same ADB
                // connection, then carry on with the op the person asked for. No TV-side setup, no computer, no command.
                if (!installed(connection)) bootstrap(screen, connection);
                T answer;
                try {
                    answer = work.run(new Tv(connection));
                } catch (Exception missing) {
                    // An older build can be present without the remote endpoint; update it once and retry the op.
                    String why = missing.getMessage() == null ? "" : missing.getMessage();
                    if (why.contains("remote endpoint is missing") || why.contains("isn't installed on the TV")) {
                        bootstrap(screen, connection);
                        answer = work.run(new Tv(connection));
                    } else {
                        throw missing;
                    }
                }
                final T value = answer;
                MAIN.post(() -> then.ok(value));
            } catch (Exception e) {
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                MAIN.post(() -> then.failed(message));
            } finally {
                if (connection != null) connection.close();
            }
        });
    }

    /** Whether Free My TV's APK is already on the TV. */
    private static boolean installed(Adb.Connection c) {
        try {
            String out = c.shell("pm path " + Const.TV_PKG);
            return out != null && out.contains("package:");
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Puts Free My TV on a TV for the first time (or refreshes an old one), using only the address and file the GitHub
     * release names. Every step is written on the phone screen so a slow TV never looks frozen.
     */
    private static void bootstrap(Activity screen, Adb.Connection c) throws IOException, org.json.JSONException {
        MAIN.post(() -> {
            if (isShown(screen)) Note.stay(screen, "Free My TV isn't on this TV. Getting its release from GitHub…");
        });
        Updates.Release release = Updates.latest();
        java.io.File apk = Updates.download(screen, release, (done, total) -> {
            int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
            MAIN.post(() -> {
                if (isShown(screen)) Note.stay(screen, pct >= 0
                        ? "Downloading Free My TV for the TV… " + pct + "% of " + Updates.bytes(total)
                        : "Downloading Free My TV for the TV…");
            });
        });
        MAIN.post(() -> {
            if (isShown(screen)) Note.stay(screen, "Installing Free My TV on the TV…");
        });
        Updates.installOnTv(c, apk);
        try {
            Thread.sleep(1200);   // let the new package settle before its endpoint is started
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        MAIN.post(() -> {
            if (isShown(screen)) Note.bar(screen, "Free My TV is on the TV. Connecting…");
        });
    }

    /** Runs something that doesn't need the TV (a download, a discovery scan) on the same lane, in order. */
    static <T> void off(Then<T> then, java.util.concurrent.Callable<T> work) {
        WORK.execute(() -> {
            try {
                T value = work.call();
                MAIN.post(() -> then.ok(value));
            } catch (Exception e) {
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                MAIN.post(() -> then.failed(message));
            }
        });
    }

    /** Posts to the main thread without waiting. */
    static void ui(Runnable r) {
        MAIN.post(r);
    }

    static boolean isShown(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed();
    }

    static boolean isAlive(Activity a) {
        return isShown(a);
    }

    /** A short message on screen; a plain Toast, which costs nothing while the work runs. */
    static void toast(Context c, String message) {
        MAIN.post(() -> Note.show(c, message));
    }

    /** The status answer's "device" object as one line: "Hisense 43A6G · Android 11". */
    static String deviceLine(JSONObject status) {
        JSONObject d = status.optJSONObject("device");
        if (d == null) return "";
        String brand = d.optString("manufacturer", "");
        String model = d.optString("model", "");
        String release = d.optString("release", "");
        String head = model.isEmpty() ? brand : (brand.isEmpty() || model.startsWith(brand) ? model : brand + " " + model);
        if (!release.isEmpty()) head += " · Android " + release;
        return head;
    }

    static void closeQuietly(java.io.Closeable c) {
        if (c != null) try { c.close(); } catch (IOException ignored) {}
    }
}
