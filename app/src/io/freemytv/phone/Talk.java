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
                T value = work.run(new Tv(connection));
                MAIN.post(() -> then.ok(value));
            } catch (Exception e) {
                String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                MAIN.post(() -> then.failed(message));
            } finally {
                if (connection != null) connection.close();
            }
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
