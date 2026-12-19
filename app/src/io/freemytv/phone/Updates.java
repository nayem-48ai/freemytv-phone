package io.freemytv.phone;

import android.content.Context;
import android.content.pm.PackageManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Free My TV's release on GitHub: what the newest build is, and downloading it. Nothing is built on the phone; the APK
 * comes from the repository's Release (made by its GitHub Actions) and is installed on the TV through the same ADB
 * connection, so a TV that isn't rooted still gets updates.
 */
final class Updates {
    private static final String APK = Const.APK_NAME, APK_PATH = Const.TMP + APK;
    private static final int MAX_APK = 60 << 20;   // the real APK is about 2 MB; this is only a runaway guard

    private Updates() {}

    /** The newest release: its version name, version code and the APK's download address. */
    static final class Release {
        final String version;
        final int code;
        final String url;
        final long bytes;

        Release(String version, int code, String url, long bytes) {
            this.version = version;
            this.code = code;
            this.url = url;
            this.bytes = bytes;
        }
    }

    /** Reads the latest release from the GitHub API. The tag is "v2.5-12": a name and a version code. */
    static Release latest() throws IOException, JSONException {
        JSONObject json = new JSONObject(get(Const.TV_RELEASE));
        String tag = json.optString("tag_name", "");
        String version = tag;
        int code = 0;
        int dash = tag.lastIndexOf('-');
        if (dash > 0) {
            version = tag.substring(0, dash);
            try {
                code = Integer.parseInt(tag.substring(dash + 1));
            } catch (NumberFormatException ignored) {
                // a tag without a code: only the name is known
            }
        }
        if (version.startsWith("v")) version = version.substring(1);
        JSONArray assets = json.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a == null) continue;
                String name = a.optString("name", "");
                if (name.equals(APK)) return new Release(version, code, a.optString("browser_download_url"), a.optLong("size"));
            }
        }
        throw new IOException("The release doesn't hold " + APK + " yet. Try again after its build finishes.");
    }

    /** Downloads the APK to the phone's cache and returns the file. */
    static File download(Context c, Release r, Progress progress) throws IOException {
        if (r.url == null || r.url.isEmpty()) throw new IOException("the release has no APK address");
        File out = new File(c.getCacheDir(), APK);
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(r.url).openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Accept", "application/octet-stream");
            int status = conn.getResponseCode();
            if (status / 100 != 2) throw new IOException("GitHub answered " + status);
            long total = conn.getContentLengthLong();
            try (InputStream in = conn.getInputStream(); FileOutputStream to = new FileOutputStream(out)) {
                byte[] buf = new byte[64 * 1024];
                long done = 0;
                int n;
                long last = 0;
                while ((n = in.read(buf)) > 0) {
                    to.write(buf, 0, n);
                    done += n;
                    if (done > MAX_APK) throw new IOException("that file is too big to be Free My TV");
                    if (progress != null && done - last > 256 * 1024) {
                        last = done;
                        progress.at(done, total > 0 ? total : r.bytes);
                    }
                }
                to.getFD().sync();
            }
            return out;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Installs a downloaded APK on the TV, over the old one (`-r`), and answers the TV's own words. */
    static String installOnTv(Adb.Connection adb, File apk) throws IOException {
        byte[] data = read(apk);
        adb.push(data, APK_PATH);
        String out = adb.shell("pm install -r " + APK_PATH);
        adb.shell("rm -f " + APK_PATH);
        String trimmed = out.trim();
        if (trimmed.toLowerCase(Locale.US).contains("success")) return "Success";
        throw new IOException(trimmed.isEmpty() ? "the TV didn't answer the install" : trimmed);
    }

    /** Free My TV on the TV: its version code, or 0 when it isn't installed. */
    static int installedCode(Adb.Connection adb) {
        try {
            String out = adb.shell("dumpsys package " + Const.TV_PKG + " | grep -m1 versionCode=");
            String v = out.trim().replaceFirst("^versionCode=", "");
            return Integer.parseInt(v.split(" ")[0]);
        } catch (IOException | NumberFormatException e) {
            return 0;
        }
    }

    /** The TV app's name to show, from the package manager, or "" when it isn't installed on this phone. */
    static String installedOnPhone(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(Const.TV_PKG, 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    interface Progress {
        void at(long done, long total);
    }

    private static String get(String url) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(20_000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "FreeMyTVPhone");
            int status = conn.getResponseCode();
            if (status / 100 != 2) throw new IOException("GitHub answered " + status + " (its limit may be reached: try later)");
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > 1 << 20) throw new IOException("GitHub's answer is too big");
                }
                return out.toString("UTF-8");
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static byte[] read(File f) throws IOException {
        try (InputStream in = new java.io.FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }
}
