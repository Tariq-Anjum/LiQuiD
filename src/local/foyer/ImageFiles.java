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

    static void importPhoto(Context c, Uri uri) throws IOException { importPicture(c, uri, photo(c), true); }

    static void importPicture(Context c, Uri uri, File target) throws IOException { importPicture(c, uri, target, false); }

    /** framed: a photo that is not wide is shown whole over a soft blurred copy of itself, instead of being cut. */
    static void importPicture(Context c, Uri uri, File target, boolean framed) throws IOException {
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
        try {
            float shape = raw.getWidth() / (float) raw.getHeight();
            if (framed && (shape < 1.6f || shape > 1.95f)) saveFramed(c, raw, target); else saveCrop(c, raw, target);
        } finally { raw.recycle(); }
    }

    private static void saveFramed(Context c, Bitmap raw, File target) throws IOException {
        Bitmap frame = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(frame);
            Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
            Bitmap tiny = Bitmap.createScaledBitmap(raw, 32, Math.max(1, Math.round(32f * raw.getHeight() / raw.getWidth())), true);
            float fill = Math.max(1920f / tiny.getWidth(), 1080f / tiny.getHeight());
            int fw = Math.round(tiny.getWidth() * fill), fh = Math.round(tiny.getHeight() * fill);
            canvas.drawBitmap(tiny, null, new Rect((1920 - fw) / 2, (1080 - fh) / 2, (1920 + fw) / 2, (1080 + fh) / 2), smooth);
            tiny.recycle();
            canvas.drawColor(0x66000000); // The soft copy stays behind the photo itself.
            float fit = Math.min(1920f / raw.getWidth(), 1080f / raw.getHeight());
            int w = Math.round(raw.getWidth() * fit), h = Math.round(raw.getHeight() * fit);
            canvas.drawBitmap(raw, null, new Rect((1920 - w) / 2, (1080 - h) / 2, (1920 + w) / 2, (1080 + h) / 2), smooth);
            save(c, frame, target, Bitmap.CompressFormat.JPEG);
        } finally { frame.recycle(); }
    }

    /** An app icon chosen by the user: kept whole, with any see-through parts, at most 640x360. */
    static void importIcon(Context c, Uri uri, File target) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, options); }
        if (options.outWidth < 1 || options.outHeight < 1 || (long) options.outWidth * options.outHeight > 120000000L) throw new IOException("Unsupported picture");
        options.inSampleSize = sample(options.outWidth, options.outHeight, 640, 360);
        options.inJustDecodeBounds = false;
        Bitmap raw;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { raw = BitmapFactory.decodeStream(in, null, options); }
        if (raw == null) throw new IOException("Unsupported picture");
        float scale = Math.min(1, Math.min(640f / raw.getWidth(), 360f / raw.getHeight()));
        Bitmap small = Bitmap.createScaledBitmap(raw, Math.max(1, Math.round(raw.getWidth() * scale)), Math.max(1, Math.round(raw.getHeight() * scale)), true);
        try { save(c, small, target, Bitmap.CompressFormat.PNG); }
        finally { if (small != raw) small.recycle(); raw.recycle(); }
    }

    private static void save(Context c, Bitmap bitmap, File target, Bitmap.CompressFormat format) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Folder could not be made");
        File temp = new File(parent, target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            if (!bitmap.compress(format, 92, out)) throw new IOException("Picture could not be saved");
            out.flush(); out.getFD().sync();
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    static void saveCrop(Context c, Bitmap raw, File target) throws IOException {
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
