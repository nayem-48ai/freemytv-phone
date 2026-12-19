package io.freemytv.phone;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Talks to Free My TV on the TV: starts {@code am start -e op <op>} on its remote endpoint, then reads the answer.
 *
 * <p>The answer is written to a JSON file in the TV app's folder and also printed to logcat as
 * {@code FREEMYTV|<token>|<part>|<of>|<text>} lines. logcat is read first because the folder needs root on newer
 * Android; the file is the fallback for a rooted TV whose logcat the phone can't filter.
 */
final class Tv {
    private final Adb.Connection adb;

    Tv(Adb.Connection adb) {
        this.adb = adb;
    }

    /** What the TV is showing now: mode, plan, device, settings-ready lists. */
    JSONObject status() throws IOException, JSONException {
        return call("status", null);
    }

    /** Asks the TV to switch to Free My TV (the same switch its settings screen asks for). */
    JSONObject clean() throws IOException, JSONException {
        return call("clean", null);
    }

    /** Asks the TV to put its own home screen back. */
    JSONObject restore() throws IOException, JSONException {
        return call("restore", null);
    }

    /** The TV's Home Settings as a backup file (the same file its own Export writes). */
    JSONObject settingsGet() throws IOException, JSONException {
        return call("settings-get", null);
    }

    /** Sends a backup file back; the TV's BackupRules check every value before it is kept. */
    JSONObject settingsPut(byte[] file) throws IOException, JSONException {
        IOException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                adb.push(file, Const.SETTINGS_FILE);
                adb.shell("chmod 644 " + Const.SETTINGS_FILE);
                JSONObject answer = call("settings-put", Const.SETTINGS_FILE);
                if (answer.optBoolean("ok", false)) return answer;
                last = new IOException(answer.optString("error", "the TV didn't take the settings file"));
            } catch (IOException e) {
                last = e;
            }
        }
        throw last == null ? new IOException("the settings file couldn't be sent") : last;
    }

    /** The live connection, for the calls that push a file and run one command (the install). */
    Adb.Connection connection() {
        return adb;
    }

    /** Asks the TV for root (adbd restarts); later requests reconnect on their own. */
    void root() throws IOException {
        adb.root();
    }

    /** Whether WalaTV is installed and paid (needs root to read its activation, so the phone asks for adb root first). */
    JSONObject walatvStatus() throws IOException, JSONException {
        return call("walatv-status", null);
    }

    /**
     * Pushes WalaTV's activation file and points the remote's Netflix button at WalaTV. A null activation means
     * "use the file sent last time": the TV still maps the button and reads the Key back.
     */
    JSONObject walatvActivate(byte[] activation) throws IOException, JSONException {
        if (activation == null) return call("walatv-activate", null);
        adb.push(activation, Const.WALATV_IN);
        adb.shell("chmod 644 " + Const.WALATV_IN);
        return call("walatv-activate", Const.WALATV_IN);
    }

    /** Hides WalaTV's promo channel, turns off auto-play and auto-fastest on the TV. */
    JSONObject walatvPrefs() throws IOException, JSONException {
        return call("walatv-prefs", null);
    }

    /** Hands the TV a picture for the photos inbox (the wallpaper behind Free My TV's home screen). */
    JSONObject photoPut(byte[] image, String name) throws IOException, JSONException {
        String path = Const.PHOTO_IN + (name.isEmpty() ? ".jpg" : "-" + name);
        IOException last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                adb.push(image, path);
                adb.shell("chmod 644 " + path);
                JSONObject answer = call("photo-put", path);
                if (answer.optBoolean("ok", false)) return answer;
                last = new IOException(answer.optString("error", "the TV didn't take the picture"));
            } catch (IOException e) {
                last = e;
            }
        }
        throw last == null ? new IOException("the picture couldn't be sent") : last;
    }

    /** One request: markers around logcat, then the op, then the answer out of the markers. */
    private JSONObject call(String op, String inPath) throws IOException, JSONException {
        // The token is what tells this answer from any older one, so logcat's last few hundred lines are enough and
        // `-t` parses the same on every Android version (unlike a time window).
        String token = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String command = "am start -W -n " + Const.TV_ACTIVITY + " -e op " + op + " -e token " + token
                + (inPath == null ? "" : " -e in " + inPath);
        String started = adb.shell(command);
        if (started.contains("Error:") && !started.contains("Warning")) {
            throw new IOException("Free My TV isn't installed on the TV, or its remote endpoint is missing. "
                    + "Install or update it from this app first.");
        }
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            String out = adb.shell("logcat -d -s " + Const.LOG_TAG + ":I -t 400 2>/dev/null");
            JSONObject answer = gather(out, token);
            if (answer != null) return answer;
            // The file, for a rooted TV; cheap, and only tried while logcat has nothing.
            String backup = adb.shell("cat " + Const.OUT + " 2>/dev/null");
            if (backup.contains(token) && backup.trim().startsWith("{")) {
                try {
                    return new JSONObject(backup.trim());
                } catch (JSONException ignored) {
                    // a half-written file: keep polling
                }
            }
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("stopped");
            }
        }
        throw new IOException("The TV didn't answer. Is Free My TV open or installed there?");
    }

    /** The token's parts from logcat lines, joined in order; null until all of them have arrived. */
    static JSONObject gather(String logcat, String token) {
        String prefix = "FREEMYTV|" + token + "|";
        int parts = -1;
        List<String> pieces = new ArrayList<>();
        for (String line : logcat.split("\n")) {
            int at = line.indexOf(prefix);
            if (at < 0) continue;
            String rest = line.substring(at + prefix.length());
            int one = rest.indexOf('|');
            if (one < 0) continue;
            int two = rest.indexOf('|', one + 1);
            if (two < 0) continue;
            int index;
            int total;
            try {
                index = Integer.parseInt(rest.substring(0, one));
                total = Integer.parseInt(rest.substring(one + 1, two));
            } catch (NumberFormatException e) {
                continue;
            }
            if (index < 0 || total <= 0) continue;
            while (pieces.size() < total) pieces.add(null);
            if (index < total) pieces.set(index, rest.substring(two + 1));
            parts = total;
        }
        if (parts <= 0) return null;
        StringBuilder json = new StringBuilder();
        for (String piece : pieces) {
            if (piece == null) return null;
            json.append(piece);
        }
        try {
            return new JSONObject(json.toString());
        } catch (JSONException e) {
            return null;
        }
    }

    /** The plan's package names from a status answer, for the analyse screen. */
    static List<String> planPackages(JSONObject status) {
        List<String> out = new ArrayList<>();
        JSONArray plan = status.optJSONArray("plan");
        if (plan == null) return out;
        for (int i = 0; i < plan.length(); i++) {
            JSONObject one = plan.optJSONObject(i);
            if (one != null) out.add(one.optString("pkg"));
        }
        return out;
    }
}
