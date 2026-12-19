package io.freemytv.phone;

import android.content.Context;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Files the person picked (a wallpaper, a WalaTV activation file): read into memory, small and bounded. */
final class Files {
    private Files() {}

    /** The picked file's bytes, or throws when it can't be read or is bigger than `max`. */
    static byte[] read(Context c, Uri uri, int max) throws IOException {
        if (uri == null) throw new IOException("no file was picked");
        InputStream in = null;
        try {
            in = c.getContentResolver().openInputStream(uri);
            if (in == null) throw new IOException("that file can't be opened");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > max) throw new IOException("that file is too big (" + (max >> 20) + " MB at most)");
            }
            return out.toByteArray();
        } finally {
            if (in != null) try { in.close(); } catch (IOException ignored) {}
        }
    }

    /** A small file bundled in the APK (the WalaTV Key), read without touching the file system. */
    static byte[] asset(Context c, String name) throws IOException {
        java.io.InputStream in = null;
        try {
            in = c.getAssets().open(name);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            if (in != null) try { in.close(); } catch (IOException ignored) {}
        }
    }

    /** The bundled asset's bytes, or null when this build doesn't carry it. */
    static byte[] assetOrNull(Context c, String name) {
        try {
            return asset(c, name);
        } catch (IOException e) {
            return null;
        }
    }

    /** The picked file's name (the last part of its URI or its display name), cleaned for a shell path. */
    static String name(Context c, Uri uri) {
        String shown = null;
        android.database.Cursor cur = null;
        try {
            cur = c.getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cur != null && cur.moveToFirst()) shown = cur.getString(0);
        } catch (Exception ignored) {
            // no display name: fall back to the path's last part
        } finally {
            if (cur != null) cur.close();
        }
        String name = shown != null ? shown : String.valueOf(uri.getLastPathSegment());
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) name = name.substring(slash + 1);
        return name.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    /** Where a settings file goes on the phone, for sharing it out (the TV's own backup file). */
    static File writeCache(Context c, String name, byte[] data) throws IOException {
        File f = new File(c.getCacheDir(), name);
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(data);
            out.getFD().sync();
        }
        return f;
    }
}
