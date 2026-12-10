package local.foyer;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * A slideshow of photos sent to the TV, for example from Google Photos with LocalSend, which saves into Download.
 * Reads Download, Pictures and DCIM (two folders deep) and keeps its own cropped copy of the photo on show.
 */
final class Album {
    private static final int MOST = 2000, DEPTH = 2, REMEMBER = 30;
    private Album() { }

    static File current(Context c) { return new File(c.getFilesDir(), "album.jpg"); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("album", Context.MODE_PRIVATE); }

    static boolean isPhoto(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return !lower.startsWith(".") && (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp"));
    }

    static List<File> photos() {
        List<File> found = new ArrayList<>();
        for (String place : new String[]{Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_PICTURES, Environment.DIRECTORY_DCIM})
            collect(Environment.getExternalStoragePublicDirectory(place), DEPTH, found);
        return found;
    }

    private static void collect(File folder, int depth, List<File> found) {
        File[] items = folder.listFiles();
        if (items == null) return;
        Arrays.sort(items);
        for (File item : items) {
            if (found.size() >= MOST) return;
            String lower = item.getName().toLowerCase(Locale.ROOT);
            boolean skip = lower.startsWith(".") || lower.contains("cache") || lower.contains("thumb"); // Amazon keeps sale pictures in Pictures/SaleImageCache.
            if (item.isDirectory() && depth > 0 && !skip) collect(item, depth - 1, found);
            else if (item.isFile() && isPhoto(item.getName()) && item.length() < 60_000_000) found.add(item);
        }
    }

    /** Slow. Puts the next photo in place when it is time, or when asked. False when there are no photos. */
    static boolean turn(Context c, int every, boolean force) throws IOException {
        SharedPreferences p = prefs(c);
        boolean first = !current(c).exists();
        long now = System.currentTimeMillis();
        if (!force && !first && !Feed.due(p.getLong("changed", 0), now, SystemClock.elapsedRealtime(), every)) return true;
        List<File> photos = photos();
        if (photos.isEmpty()) return false;
        List<String> seen = new ArrayList<>(Arrays.asList(p.getString("seen", "").split("\n")));
        List<File> fresh = new ArrayList<>();
        for (File f : photos) if (!seen.contains(f.getPath())) fresh.add(f);
        if (fresh.isEmpty()) { fresh = photos; seen.clear(); }
        File picked = fresh.get(new Random().nextInt(fresh.size()));
        seen.add(picked.getPath()); // Also when it fails, so one broken file cannot stop the slideshow.
        p.edit().putString("seen", String.join("\n", seen.subList(Math.max(0, seen.size() - REMEMBER), seen.size()))).apply();
        ImageFiles.importPicture(c, Uri.fromFile(picked), current(c), true);
        p.edit().putLong("changed", now).apply();
        return true;
    }
}
