package local.foyer;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** The owner's own video wallpaper, and the still picture every video shows before it starts. */
final class Video {
    private static final long MOST = 2_000_000_000L;
    private Video() { }

    static File mine(Context c) { return new File(c.getFilesDir(), "video.mp4"); }
    static File mineStill(Context c) { return new File(c.getFilesDir(), "video.jpg"); }

    /** Slow. The first frame, so the switch from picture to moving picture cannot be seen. */
    static void still(Context c, File video, File target) throws IOException {
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(video.getPath());
            if (!"yes".equals(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))) throw new IOException("Not a video");
            Bitmap frame = reader.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) throw new IOException("The video could not be read");
            try { ImageFiles.saveCrop(c, frame, target); } finally { frame.recycle(); }
        } catch (RuntimeException e) { throw new IOException("The video could not be read", e); }
        finally { reader.release(); }
    }

    /** Slow: copies the chosen video, checks it and makes its still picture. */
    static void importVideo(Context c, Uri uri) throws IOException {
        File temp = new File(c.getFilesDir(), "video.tmp");
        try {
            try (InputStream in = c.getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(temp)) {
                if (in == null) throw new IOException("File could not open");
                byte[] part = new byte[65536];
                long total = 0;
                for (int n = in.read(part); n >= 0; n = in.read(part)) {
                    if ((total += n) > MOST) throw new IOException("Video too large");
                    out.write(part, 0, n);
                }
            }
            still(c, temp, mineStill(c));
            Files.move(temp.toPath(), mine(c).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { if (temp.exists() && !temp.delete()) temp.deleteOnExit(); }
    }
}
