package local.foyer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

final class ImageFiles {
    private ImageFiles() { }
    static int sample(int width, int height, int wantedWidth, int wantedHeight) {
        int sample = 1;
        while (width / (sample * 2) >= wantedWidth && height / (sample * 2) >= wantedHeight) sample *= 2;
        return sample;
    }

    static Bitmap fit(Bitmap raw, int width, int height) {
        if (raw == null) return null;
        float scale = Math.min(1f, Math.min((float) width / raw.getWidth(), (float) height / raw.getHeight()));
        Bitmap small = Bitmap.createScaledBitmap(raw, Math.max(1, Math.round(raw.getWidth() * scale)),
                Math.max(1, Math.round(raw.getHeight() * scale)), true);
        if (small != raw) raw.recycle();
        return small;
    }

    static File photo(Context c) { return new File(c.getFilesDir(), "wallpaper.jpg"); }

    static void importPhoto(Context c, Uri uri) throws IOException { importPicture(c, uri, photo(c)); }

    static void importPicture(Context c, Uri uri, File target) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, options); }
        if (options.outWidth < 1 || options.outHeight < 1 || options.outWidth > 32768 || options.outHeight > 32768
                || (long) options.outWidth * options.outHeight > 120000000L) throw new IOException("Unsupported photo size");
        options.inSampleSize = sample(options.outWidth, options.outHeight, 1920, 1080);
        // Panoramas must also have a bounded decoded allocation before cropping.
        while ((long) (options.outWidth / options.inSampleSize) * (options.outHeight / options.inSampleSize) > 9000000)
            options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap raw;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { raw = BitmapFactory.decodeStream(in, null, options); }
        if (raw == null) throw new IOException("Unsupported photo");
        try { saveCrop(c, raw, target); }
        finally { raw.recycle(); }
    }

    private static void saveCrop(Context c, Bitmap raw, File target) throws IOException {
        int width = Math.min(1920, raw.getWidth());
        int height = Math.min(1080, Math.max(1, Math.round(width * 9f / 16)));
        width = Math.max(1, Math.min(width, Math.round(height * 16f / 9)));
        Bitmap crop = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            float ratio = Math.max((float) width / raw.getWidth(), (float) height / raw.getHeight());
            int w = Math.round(raw.getWidth() * ratio), h = Math.round(raw.getHeight() * ratio);
            new Canvas(crop).drawBitmap(raw, null, new Rect((width - w) / 2, (height - h) / 2,
                    (width + w) / 2, (height + h) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
            File temp = new File(c.getFilesDir(), target.getName() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) {
                if (!crop.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw new IOException("Photo could not be saved");
                out.flush(); out.getFD().sync();
            }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { crop.recycle(); }
    }
}
