package io.freemytv.phone;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Turns any picture the person picks into the one size a TV wallpaper needs: 2560 × 1440, centre-cropped to 16:9. A
 * portrait photo becomes a wide picture, a tiny photo is enlarged, a huge one is sampled down before it is decoded —
 * so a low-end phone never decodes a 48-megapixel camera image into memory it doesn't have.
 */
final class Crop {
    private Crop() {}

    static final int WIDTH = 2560, HEIGHT = 1440;

    /** The picked picture, ready to send to the TV's photo inbox, as a JPEG. */
    static byte[] wallpaper(Context c, Uri uri) throws IOException {
        if (uri == null) throw new IOException("no picture was picked");

        // A decode pass that only reads the size: no pixels in memory yet.
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("that picture can't be opened");
        try {
            BitmapFactory.decodeStream(in, null, bounds);
        } finally {
            in.close();
        }
        if (bounds.outWidth < 1 || bounds.outHeight < 1) throw new IOException("that file isn't a picture");

        // Sample just enough that the decoded bitmap is around the TV's size, never much larger.
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= WIDTH && bounds.outHeight / (sample * 2) >= HEIGHT) sample *= 2;
        BitmapFactory.Options opt = new BitmapFactory.Options();
        opt.inSampleSize = sample;
        opt.inPreferredConfig = Bitmap.Config.RGB_565;   // half the memory of ARGB; the JPEG is made at full size
        in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("that picture can't be opened again");
        Bitmap decoded;
        try {
            decoded = BitmapFactory.decodeStream(in, null, opt);
        } finally {
            in.close();
        }
        if (decoded == null) throw new IOException("that picture couldn't be read");

        // Camera photos carry a rotation tag: honour it before cropping, so a portrait shot isn't sideways.
        decoded = upright(c, uri, decoded);

        float want = (float) WIDTH / HEIGHT;
        int w = decoded.getWidth(), h = decoded.getHeight();
        int x = 0, y = 0, cw = w, ch = h;
        if (w > h * want) {
            cw = Math.round(h * want);
            x = (w - cw) / 2;
        } else if (h > w / want) {
            ch = Math.round(w / want);
            y = (h - ch) / 2;
        }
        Bitmap cut = Bitmap.createBitmap(decoded, x, y, cw, ch);
        if (cut != decoded) decoded.recycle();
        Bitmap finalBmp = Bitmap.createScaledBitmap(cut, WIDTH, HEIGHT, true);
        if (finalBmp != cut) cut.recycle();

        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
        if (!finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
            finalBmp.recycle();
            throw new IOException("the picture couldn't be saved");
        }
        finalBmp.recycle();
        return out.toByteArray();
    }

    /** Applies the photo's EXIF orientation; on a phone with no EXIF support the bitmap is returned as it is. */
    private static Bitmap upright(Context c, Uri uri, Bitmap bitmap) {
        try {
            InputStream in = c.getContentResolver().openInputStream(uri);
            if (in == null) return bitmap;
            android.media.ExifInterface exif;
            try {
                exif = new android.media.ExifInterface(in);
            } finally {
                in.close();
            }
            int degrees;
            switch (exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL)) {
                case android.media.ExifInterface.ORIENTATION_ROTATE_90: degrees = 90; break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_180: degrees = 180; break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_270: degrees = 270; break;
                default: return bitmap;
            }
            Matrix m = new Matrix();
            m.postRotate(degrees);
            Bitmap turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
            if (turned != bitmap) bitmap.recycle();
            return turned;
        } catch (Exception ignored) {
            return bitmap;   // no EXIF on this build: the photo still becomes a wallpaper
        }
    }
}
