package local.foyer;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.Environment;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/** My video: videos on the TV (Download, Movies, DCIM), one at a time, and the still every video shows before it starts. */
final class Video {
    private static final List<String> VIDEOS = Arrays.asList(".mp4", ".mkv", ".webm", ".mov", ".3gp", ".m4v");
    private Video() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("video", Context.MODE_PRIVATE); }
    static File mine(Context c) { return new File(prefs(c).getString("file", "/nonexistent")); }
    static File mineStill(Context c) { return new File(c.getFilesDir(), "video.jpg"); }

    /** Slow. Moves on to another video when it is time, or when asked. False when the TV has no videos. */
    static boolean turn(Context c, int every, boolean force) throws IOException {
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        boolean first = !mine(c).exists() || !mineStill(c).exists();
        if (!force && !first && !Feed.due(p.getLong("changed", 0), now, SystemClock.elapsedRealtime(), every)) return true;
        List<File> videos = Album.find(VIDEOS, Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_MOVIES, Environment.DIRECTORY_DCIM);
        if (videos.isEmpty()) return false;
        File picked = Album.pick(p, videos);
        still(c, picked, mineStill(c));
        p.edit().putString("file", picked.getPath()).putLong("changed", now).apply();
        return true;
    }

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
}
