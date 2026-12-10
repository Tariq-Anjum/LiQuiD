package local.foyer;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Changing 4K wallpapers from Wallhaven's public service (family-safe pictures only, no account).
 * One picture waits on disk, so a change is instant. Nothing here runs while an app is in front.
 */
final class Feed {
    static final List<String> KINDS = Arrays.asList("nature", "space", "city");
    private static final int PAGES = 4, MOST = 16_000_000, REMEMBER = 60;
    private static final long PAUSE = 5 * 60_000;
    private Feed() { }

    static File current(Context c, String kind) { return new File(c.getFilesDir(), "feed-" + kind + ".jpg"); }
    private static File next(Context c, String kind) { return new File(c.getFilesDir(), "feed-" + kind + "-next.jpg"); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("feed", Context.MODE_PRIVATE); }

    /** every: minutes, or 0 for once after each restart. */
    static boolean due(long changed, long now, long sinceBoot, int every) {
        if (changed > now) return true; // The clock was wrong before.
        return every == 0 ? changed < now - sinceBoot : now - changed >= every * 60_000L;
    }

    /** Puts the waiting picture in place when it is time, or when there is none yet. */
    static void turn(Context c, String kind, int every, boolean force) throws IOException {
        if (!next(c, kind).exists()) return;
        long now = System.currentTimeMillis();
        boolean first = !current(c, kind).exists();
        if (!force && !first && !due(prefs(c).getLong(kind, 0), now, SystemClock.elapsedRealtime(), every)) return;
        Files.move(next(c, kind).toPath(), current(c, kind).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        prefs(c).edit().putLong(kind, now).apply();
    }

    static boolean wanted(Context c, String kind, boolean force) {
        long tried = System.currentTimeMillis() - prefs(c).getLong("tried", 0);
        return !next(c, kind).exists() && (force || tried < 0 || tried > PAUSE || !current(c, kind).exists());
    }

    /** Slow: fetches the picture that will be shown next. */
    static void fetch(Context c, String kind) throws IOException {
        prefs(c).edit().putLong("tried", System.currentTimeMillis()).apply();
        List<String> seen = new ArrayList<>(Arrays.asList(prefs(c).getString("seen", "").split(",")));
        String picked;
        try {
            picked = pick(list(kind, 1 + new Random().nextInt(PAGES)), seen);
            if (picked == null) {
                JSONArray best = list(kind, 1);
                picked = pick(best, seen);
                if (picked == null) { seen.clear(); picked = pick(best, seen); } // All seen: start again.
            }
        } catch (JSONException e) { throw new IOException("Unexpected picture list", e); }
        if (picked == null) throw new IOException("No picture found");
        File raw = new File(c.getCacheDir(), "feed.raw");
        try {
            try (OutputStream out = new FileOutputStream(raw)) { get(picked, out, MOST); }
            ImageFiles.importPicture(c, Uri.fromFile(raw), next(c, kind));
        } finally { if (!raw.delete()) raw.deleteOnExit(); }
        seen.add(picked.substring(picked.lastIndexOf('/') + 1));
        prefs(c).edit().putString("seen", String.join(",", seen.subList(Math.max(0, seen.size() - REMEMBER), seen.size()))).apply();
    }

    private static JSONArray list(String kind, int page) throws IOException, JSONException {
        String words = (kind.equals("space") ? "space -minimalism" : kind.equals("city") ? "cityscape -cyberpunk" : "+nature +landscape -car -vehicle")
                + " -\"digital art\" -artwork -\"fantasy art\" -\"video games\""; // Photographs, not paintings.
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        get("https://wallhaven.cc/api/v1/search?categories=100&purity=100&atleast=3840x2160&ratios=16x9&sorting=toplist"
                + "&topRange=1y&q=" + URLEncoder.encode(words, "UTF-8") + "&page=" + page, out, 1_000_000);
        return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("data");
    }

    private static String pick(JSONArray list, List<String> seen) throws JSONException {
        List<String> good = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.getJSONObject(i);
            String path = item.getString("path");
            if (item.getString("purity").equals("sfw") && item.getString("file_type").equals("image/jpeg")
                    && item.getLong("file_size") < MOST && path.startsWith("https://w.wallhaven.cc/")
                    && !seen.contains(path.substring(path.lastIndexOf('/') + 1))) good.add(path);
        }
        return good.isEmpty() ? null : good.get(new Random().nextInt(good.size()));
    }

    private static void get(String url, OutputStream out, int most) throws IOException {
        HttpURLConnection web = (HttpURLConnection) new URL(url).openConnection();
        try {
            web.setConnectTimeout(10_000); web.setReadTimeout(15_000);
            web.setInstanceFollowRedirects(false);
            web.setRequestProperty("User-Agent", "LiQuiD");
            if (web.getResponseCode() != 200) throw new IOException("Picture service answered " + web.getResponseCode());
            try (InputStream in = web.getInputStream()) {
                byte[] part = new byte[32768];
                int total = 0;
                for (int n = in.read(part); n >= 0; n = in.read(part)) {
                    total += n;
                    if (total > most) throw new IOException("Picture too large");
                    out.write(part, 0, n);
                }
            }
        } finally { web.disconnect(); }
    }
}
