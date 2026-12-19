package io.freemytv.phone;

import android.content.Context;
import android.content.SharedPreferences;

/** What the phone remembers between openings: the TV it used, and what it was told about it. A few strings only. */
final class Store {
    private static final String FILE = "phone";

    private final SharedPreferences sp;

    Store(Context c) {
        sp = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    interface Key {
        String HOST = "host", PORT = "port", DEVICE = "device", MODE = "mode", LAST_CHECK = "lastCheck";
    }

    String host() {
        return sp.getString(Key.HOST, "");
    }

    int port() {
        return sp.getInt(Key.PORT, 0);
    }

    void rememberTv(String host, int port) {
        sp.edit().putString(Key.HOST, host).putInt(Key.PORT, port).apply();
    }

    /** "Hisense 43A6G · Android 11", from the TV's own answer. */
    String device() {
        return sp.getString(Key.DEVICE, "");
    }

    void setDevice(String name) {
        sp.edit().putString(Key.DEVICE, name).apply();
    }

    /** The mode the TV reported at the last check ("free" / "original"), for the home screen before a new check. */
    String mode() {
        return sp.getString(Key.MODE, "");
    }

    void setMode(String mode) {
        sp.edit().putString(Key.MODE, mode).apply();
    }

    long lastCheck() {
        return sp.getLong(Key.LAST_CHECK, 0);
    }

    void setLastCheck(long at) {
        sp.edit().putLong(Key.LAST_CHECK, at).apply();
    }

    void forgetTv() {
        sp.edit().remove(Key.HOST).remove(Key.PORT).remove(Key.DEVICE).remove(Key.MODE).remove(Key.LAST_CHECK).apply();
    }
}
