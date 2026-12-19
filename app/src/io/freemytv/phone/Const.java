package io.freemytv.phone;

/** The names the phone and the TV agree on: the TV app's package, its remote endpoint, and the files they swap. */
final class Const {
    private Const() {}

    /** Free My TV on the TV. */
    static final String TV_PKG = "io.freemytv", TV_ACTIVITY = TV_PKG + "/.RemoteActivity";
    /** WalaTV on the TV. */
    static final String WALATV_PKG = "com.walatv.app";

    /** Where the phone puts files for the TV's shell to read (`/data/local/tmp` is writable by adb's shell). */
    static final String TMP = "/data/local/tmp/";
    static final String SETTINGS_FILE = TMP + "freemytv-settings.json";
    static final String WALATV_IN = TMP + "walatv-activation.xml";
    static final String PHOTO_IN = TMP + "freemytv-wallpaper";

    /** The logcat tag the TV's answers arrive on, and the file it also writes them to. */
    static final String LOG_TAG = "FreeMyTVRemote";
    static final String OUT = "/sdcard/Android/data/" + TV_PKG + "/files/remote-out.json";

    /** The TV app's release page (the phone downloads and installs from here; nothing is built on the phone). */
    static final String TV_REPO = "nayem-48ai/freemytv-bhabaniganj-tv";
    static final String TV_RELEASE = "https://api.github.com/repos/" + TV_REPO + "/releases/latest";
    static final String APK_NAME = "FreeMyTV.apk";

    /** ADB's port: 5555 unless the TV's network debugging says otherwise (`service.adb.tcp.port`, e.g. 3333). */
    static final int DEFAULT_PORT = 5555;
    static final int[] PORTS = {5555, 3333, 5037};
}
