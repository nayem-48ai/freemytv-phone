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
 *
 * <p>The same class finds the two APKs that go on the phone: this app's own release, and WalaTV from walatv.top. They
 * are all downloaded here, on the one background lane, and all find their address in the release (or the file named on
 * the page), never in the app: a new build is published on GitHub and every phone sees it.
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

    /** The APK behind the repository's newest release: its name, its download address and its size. */
    static final class Asset {
        final String url;
        final long bytes;

        Asset(String url, long bytes) {
            this.url = url;
            this.bytes = bytes;
        }
    }

    /** An asset of a GitHub release found by file name (e.g. "FreeMyTVPhone.apk"). */
    static Asset asset(String api, String page, String downloads, String file) throws IOException, JSONException {
        JSONObject json = release(api, page, downloads, file);
        JSONArray assets = json.optJSONArray("assets");
        for (int i = 0; assets != null && i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null) continue;
            if (a.optString("name", "").equals(file)) return new Asset(a.optString("browser_download_url"), a.optLong("size"));
        }
        throw new IOException("The release doesn't hold " + file + " yet.");
    }

    /**
     * The newest release, as the API describes it. GitHub's API allows only a few dozen questions an hour per address
     * (and a phone behind a shared connection is often already over it), so when it says 403 or 429 the release page
     * is read instead: it redirects to /releases/tag/v2.8-15, which names the tag, and the APK's size comes from a
     * one-byte range request. Either way the phone learns the same three things.
     */
    private static JSONObject release(String api, String page, String downloads, String file) throws IOException {
        try {
            JSONObject json = new JSONObject(get(api));
            if (json.optString("tag_name", "").isEmpty()) throw new IOException("the release has no tag");
            return json;
        } catch (IOException | JSONException e) {
            // The API is out of requests (or unreachable): the page answers the same question without a limit.
        }
        String tag = tagOf(page);
        String url = downloads + tag + "/" + file;
        long size = sizeOf(url);
        if (size <= 0) throw new IOException(file + " isn't in " + tag + " yet. Try again after its build finishes.");
        try {
            return new JSONObject().put("tag_name", tag).put("assets", new JSONArray()
                    .put(new JSONObject().put("name", file).put("browser_download_url", url).put("size", size)));
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** The newest tag, from the release page's redirect ("/releases/tag/v2.8-15"); no API request is counted. */
    private static String tagOf(String page) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(page).openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(20_000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "FreeMyTVPhone");
            int status = conn.getResponseCode();
            String where = null;
            if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                where = conn.getHeaderField("Location");
            } else if (status / 100 == 2) {
                where = conn.getURL().getPath();   // followed it after all: the path has the tag
            }
            if (where == null) throw new IOException("GitHub's release page answered " + status);
            where = where.replaceAll("/+$", "");
            String tag = where.substring(where.lastIndexOf('/') + 1);
            if (tag.isEmpty()) throw new IOException("GitHub's release page names no tag");
            return tag;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** A file's size from a range request ("bytes 0-0/66118"); 0 when it isn't there. */
    private static long sizeOf(String url) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(20_000);
            conn.setRequestProperty("Range", "bytes=0-0");
            conn.setRequestProperty("User-Agent", "FreeMyTVPhone");
            int status = conn.getResponseCode();
            String range = conn.getHeaderField("Content-Range");
            if (range != null) {
                int slash = range.lastIndexOf('/');
                if (slash > 0) try {
                    return Long.parseLong(range.substring(slash + 1).trim());
                } catch (NumberFormatException ignored) {
                    // fall through to the length
                }
            }
            if (status == 200 || status == 206) return conn.getContentLengthLong();
            return 0;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** "v1.2-3" as version 1.2 and code 3 (the asset's tag is the same as the app's own). */
    static String version(String tag) {
        int dash = tag.lastIndexOf('-');
        String v = dash > 0 ? tag.substring(0, dash) : tag;
        return v.startsWith("v") || v.startsWith("V") ? v.substring(1) : v;
    }

    static int code(String tag) {
        try {
            return Integer.parseInt(tag.substring(tag.lastIndexOf('-') + 1));
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Free My TV's newest release on the TV: the tag ("v2.8-15") is a name and a version code. */
    static Release latest() throws IOException, JSONException {
        JSONObject json = release(Const.TV_RELEASE, Const.TV_PAGE, Const.TV_DOWNLOADS, Const.APK_NAME);
        return from(json, Const.APK_NAME);
    }

    /** This phone app's latest release: its version name and code, from the repository's latest release tag. */
    static Release phoneLatest() throws IOException, JSONException {
        JSONObject json = release(Const.PHONE_RELEASE, Const.PHONE_PAGE, Const.PHONE_DOWNLOADS, Const.PHONE_APK);
        return from(json, Const.PHONE_APK);
    }

    private static Release from(JSONObject json, String file) throws IOException, JSONException {
        String tag = json.optString("tag_name", "");
        JSONArray assets = json.optJSONArray("assets");
        Release found = null;
        for (int i = 0; assets != null && i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null || !a.optString("name", "").equals(file)) continue;
            found = new Release(version(tag), code(tag), a.optString("browser_download_url"), a.optLong("size"));
        }
        if (found == null) throw new IOException("The release doesn't hold " + file + " yet. Try again after its build finishes.");
        return found;
    }

    /** Where the two phone APKs wait: the app's own folder, which Android doesn't empty like the cache. */
    static File phoneFile(Context c, String name) {
        return new File(c.getFilesDir(), name);
    }

    /** Downloads any APK to `out` and returns it. */
    static File fetch(Context c, String url, long bytes, File out, Progress progress) throws IOException {
        if (url == null || url.isEmpty()) throw new IOException("the release has no APK address");
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Accept", "application/octet-stream");
            int status = conn.getResponseCode();
            if (status / 100 != 2) throw new IOException("GitHub answered " + status);
            long total = conn.getContentLengthLong();
            if (progress != null) progress.at(0, total > 0 ? total : bytes);
            try (InputStream in = conn.getInputStream(); FileOutputStream to = new FileOutputStream(out)) {
                byte[] buf = new byte[64 * 1024];
                long done = 0, last = 0;
                for (int n; (n = in.read(buf)) > 0; ) {
                    to.write(buf, 0, n);
                    done += n;
                    if (done > MAX_APK) throw new IOException("that file is too big");
                    if (progress != null && done - last > 128 * 1024) {
                        last = done;
                        progress.at(done, total > 0 ? total : bytes);
                    }
                }
                to.getFD().sync();
            }
            return out;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Downloads Free My TV's APK to the phone's cache and returns the file. */
    static File download(Context c, Release r, Progress progress) throws IOException {
        File out = new File(c.getCacheDir(), APK);
        return fetch(c, r.url, r.bytes, out, progress);
    }

    /**
     * WalaTV: the APK behind walatv.top, where its own page names the file. Read from the page's first .apk link, so
     * the address is never written into this app: whoever runs the site moves it and phones follow.
     */
    static Asset walatv() throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(Const.WALATV_PAGE).openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(20_000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "FreeMyTVPhone");
            int status = conn.getResponseCode();
            if (status / 100 != 2) throw new IOException("walatv.top answered " + status);
            String page;
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > 1 << 20) break;
                }
                page = out.toString("UTF-8");
            }
            String link = firstApk(page);
            if (link == null) throw new IOException("walatv.top doesn't name its APK any more");
            return new Asset(link.startsWith("http") ? link : Const.WALATV_PAGE + (link.startsWith("/") ? "" : "/") + link, 0);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** The first ".apk" address in a page's HTML, made absolute against its site; null when there is none. */
    static String firstApk(String html) {
        if (html == null) return null;
        String lower = html.toLowerCase(Locale.US);
        int at = 0;
        while ((at = lower.indexOf(".apk", at)) >= 0) {
            int end = at + 4, start = at;
            while (start > 0) {
                char ch = html.charAt(start - 1);
                if (ch == '"' || ch == '\'' || ch == '>' || ch == '(' || ch == ' ' || ch == '\n' || ch == '\r' || ch == '=') break;
                start--;
            }
            if (end > start) return html.substring(start, end);
            at = end;
        }
        return null;
    }

    /**
     * Hands a downloaded APK to Android's installer for this phone, which asks before anything changes (the first time
     * it also asks to allow installs from Free My TV Phone). The download stays where it is until it is installed.
     */
    static void installOnPhone(Context c, File apk, Progress progress) throws IOException {
        PackageManager pm = c.getPackageManager();
        android.content.pm.PackageInstaller installer = pm.getPackageInstaller();
        android.content.pm.PackageInstaller.SessionParams params =
                new android.content.pm.PackageInstaller.SessionParams(android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setSize(apk.length());
        int id;
        try {
            // An earlier unanswered question is abandoned first, so only one is ever open.
            for (android.content.pm.PackageInstaller.SessionInfo s : installer.getMySessions()) installer.abandonSession(s.getSessionId());
            id = installer.createSession(params);
            try (android.content.pm.PackageInstaller.Session session = installer.openSession(id)) {
                try (InputStream in = new java.io.FileInputStream(apk);
                     java.io.OutputStream out = session.openWrite("apk", 0, apk.length())) {
                    byte[] buf = new byte[64 * 1024];
                    long done = 0;
                    for (int n; (n = in.read(buf)) > 0; ) {
                        out.write(buf, 0, n);
                        done += n;
                        if (progress != null) progress.at(done, apk.length());
                    }
                    session.fsync(out);
                }
                android.content.Intent done = new android.content.Intent(c, MainActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("installed", apk.getName());
                int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT
                        | (android.os.Build.VERSION.SDK_INT >= 31 ? android.app.PendingIntent.FLAG_MUTABLE : 0);
                session.commit(android.app.PendingIntent.getActivity(c, id, done, flags).getIntentSender());
            }
        } catch (Exception e) {
            throw new IOException(e.getMessage() == null ? "the phone's installer refused it" : e.getMessage());
        }
    }

    /** Installs a downloaded APK on the TV, over the old one (`-r`), and answers the TV's own words. */
    static String installOnTv(Adb.Connection adb, File apk) throws IOException {
        byte[] data = read(apk);
        // A network install can be interrupted once while adbd restarts (root) or the TV drops a socket. A fresh path
        // and a fresh connection each time makes the first attempt count instead of leaving a half-written file behind.
        IOException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            String path = Const.TMP + "freemytv-install-" + attempt + ".apk";
            try {
                adb.push(data, path);
                String out = adb.shell("pm install -r " + path);
                String trimmed = out == null ? "" : out.trim();
                try { adb.shell("rm -f " + path); } catch (IOException ignored) {}
                if (trimmed.toLowerCase(Locale.US).contains("success")) return "Success";
                last = new IOException(trimmed.isEmpty() ? "the TV didn't answer the install" : trimmed);
            } catch (IOException e) {
                last = e;
                try { adb.shell("rm -f " + path); } catch (IOException ignored) {}
            }
        }
        throw last;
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

    /** This app on this phone: its version code (0 when the package manager won't say). */
    @SuppressWarnings("deprecation")   // versionCode: getLongVersionCode is Android 9+; this app runs from 8
    static int thisApp(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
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

    /** A byte count as a person reads it: "1.2 MB". */
    static String bytes(long n) {
        if (n >= 1 << 20) return String.format(Locale.US, "%.1f MB", n / (double) (1 << 20));
        if (n >= 1 << 10) return String.format(Locale.US, "%.0f KB", n / (double) (1 << 10));
        return n + " B";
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
