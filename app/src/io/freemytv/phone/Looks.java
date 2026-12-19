package io.freemytv.phone;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The looks shipped with the app: a set of hand-made 2560 × 1440 wallpapers, each a mood (Aurora, Ember, Ocean…).
 * They live in the APK's assets, so a phone with no internet still has them, and they go to the TV through the same
 * photo inbox a picture from the person's gallery uses: nothing extra to install on the TV.
 */
final class Looks {
    /** One look: the asset path, its name, and the same picture small enough for a list. */
    static final class Look {
        final String file, thumb, name;

        Look(String file, String thumb, String name) {
            this.file = file;
            this.thumb = thumb;
            this.name = name;
        }
    }

    private static List<Look> all;

    private Looks() {}

    /** Every look, in the order the bundle names them; one read, kept for the app's life. */
    static synchronized List<Look> all(android.content.Context c) {
        if (all != null) return all;
        List<Look> out = new ArrayList<>();
        try {
            String json = new String(read(c, "looks.json"), "UTF-8");
            JSONArray list = new JSONArray(json);
            for (int i = 0; i < list.length(); i++) {
                JSONObject one = list.optJSONObject(i);
                if (one == null) continue;
                String file = one.optString("file", "");
                if (file.isEmpty()) continue;
                out.add(new Look("looks/" + file, "thumbs/" + file, one.optString("name", file)));
            }
        } catch (IOException | JSONException ignored) {
            // a bundle without the list: the screen says so instead of listing nothing
        }
        all = out;
        return out;
    }

    /** A bundled file's bytes. */
    static byte[] read(android.content.Context c, String asset) throws IOException {
        try (InputStream in = c.getAssets().open(asset)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    /**
     * A thumbnail decoded at a size the list can show: the JPEGs are 480 × 270, so this only guards against a phone
     * that would otherwise put a full-size bitmap in memory. Decoded on the background lane, never on the main thread.
     */
    static Bitmap thumb(android.content.Context c, String asset, int width) {
        BitmapFactory.Options at = new BitmapFactory.Options();
        at.inJustDecodeBounds = true;
        try (InputStream in = c.getAssets().open(asset)) {
            BitmapFactory.decodeStream(in, null, at);
        } catch (IOException e) {
            return null;
        }
        int sample = 1;
        while (at.outWidth / (sample * 2) >= width) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream in = c.getAssets().open(asset)) {
            return BitmapFactory.decodeStream(in, null, opts);
        } catch (IOException | OutOfMemoryError e) {
            return null;
        }
    }
}
