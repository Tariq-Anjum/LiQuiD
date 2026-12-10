package local.foyer;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/**
 * Apple TV's aerial videos, streamed from Apple's server. One plays from disk and the next one waits beside it.
 * Downloads stop when Home is left and carry on from the same byte next time.
 */
final class Aerial {
    private static final long MOST = 700_000_000L, PAUSE = 5 * 60_000;
    private static final int REMEMBER = 40;
    private static SSLSocketFactory apple;
    private Aerial() { }

    static File current(Context c) { return new File(c.getFilesDir(), "aerial.mov"); }
    static File still(Context c) { return new File(c.getFilesDir(), "aerial.jpg"); }
    private static File next(Context c) { return new File(c.getFilesDir(), "aerial-next.mov"); }
    private static File part(Context c) { return new File(c.getFilesDir(), "aerial-next.part"); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("aerial", Context.MODE_PRIVATE); }

    /** Puts the waiting video in place when it is time; makes the still picture shown before the video starts. */
    static void turn(Context c, int every, boolean force) throws IOException {
        long now = System.currentTimeMillis();
        boolean first = !current(c).exists();
        if (next(c).exists() && (force || first || Feed.due(prefs(c).getLong("changed", 0), now, SystemClock.elapsedRealtime(), every))) {
            Files.move(next(c).toPath(), current(c).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            prefs(c).edit().putLong("changed", now).apply();
            Video.still(c, current(c), still(c));
        } else if (current(c).exists() && !still(c).exists()) Video.still(c, current(c), still(c));
    }

    static boolean wanted(Context c, boolean force) {
        long tried = System.currentTimeMillis() - prefs(c).getLong("failed", 0);
        return !next(c).exists() && (force || tried < 0 || tried > PAUSE || !current(c).exists());
    }

    /** Slow. going: false once Home is left; the part fetched so far stays for next time. */
    static void fetch(Context c, BooleanSupplier going) throws IOException {
        try {
            String url = part(c).exists() ? prefs(c).getString("url", null) : null;
            if (url == null) { url = pick(c); part(c).delete(); prefs(c).edit().putString("url", url).apply(); }
            download(c, url, part(c), going);
            Files.move(part(c).toPath(), next(c).toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            List<String> seen = new ArrayList<>(Arrays.asList(prefs(c).getString("seen", "").split(",")));
            seen.add(url.substring(url.lastIndexOf('/') + 1));
            prefs(c).edit().remove("url").putString("seen", String.join(",", seen.subList(Math.max(0, seen.size() - REMEMBER), seen.size()))).apply();
        } catch (IOException e) {
            if (going.getAsBoolean()) prefs(c).edit().putLong("failed", System.currentTimeMillis()).apply();
            throw e;
        }
    }

    private static String pick(Context c) throws IOException {
        ByteArrayOutputStream tar = new ByteArrayOutputStream();
        try (InputStream in = open(c, AerialList.HOST + "Aerials/resources-16.tar", 0)) { copy(in, tar, 20_000_000, () -> true); }
        byte[] json = AerialList.file(tar.toByteArray(), "entries.json");
        if (json == null) throw new IOException("Apple's video list changed");
        List<String> all = AerialList.videos(new String(json, StandardCharsets.UTF_8), hevc() ? "url-1080-SDR" : "url-1080-H264");
        if (all.isEmpty()) throw new IOException("Apple's video list is empty");
        List<String> seen = Arrays.asList(prefs(c).getString("seen", "").split(","));
        List<String> fresh = new ArrayList<>();
        for (String url : all) if (!seen.contains(url.substring(url.lastIndexOf('/') + 1))) fresh.add(url);
        List<String> from = fresh.isEmpty() ? all : fresh;
        return from.get(new Random().nextInt(from.size()));
    }

    /** HEVC files are about 40% smaller; older Fire TVs only have H.264. */
    private static boolean hevc() {
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_HEVC, 1920, 1080);
        return new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format) != null;
    }

    private static void download(Context c, String url, File part, BooleanSupplier going) throws IOException {
        long have = part.length();
        try (InputStream in = open(c, url, have); OutputStream out = new FileOutputStream(part, true)) {
            copy(in, out, MOST - have, going);
        }
    }

    private static InputStream open(Context c, String url, long from) throws IOException {
        if (!url.startsWith(AerialList.HOST)) throw new IOException("Not Apple's server");
        HttpsURLConnection web = (HttpsURLConnection) new URL(url).openConnection();
        web.setSSLSocketFactory(apple(c));
        web.setConnectTimeout(10_000); web.setReadTimeout(20_000);
        web.setInstanceFollowRedirects(false);
        web.setRequestProperty("User-Agent", "LiQuiD");
        if (from > 0) web.setRequestProperty("Range", "bytes=" + from + "-");
        int code = web.getResponseCode();
        if (code != (from > 0 ? 206 : 200)) { web.disconnect(); throw new IOException("Apple's server answered " + code); }
        return web.getInputStream();
    }

    private static void copy(InputStream in, OutputStream out, long most, BooleanSupplier going) throws IOException {
        byte[] part = new byte[65536];
        long total = 0;
        for (int n = in.read(part); n >= 0; n = in.read(part)) {
            if (!going.getAsBoolean()) throw new IOException("Paused");
            total += n;
            if (total > most) throw new IOException("Video too large");
            out.write(part, 0, n);
        }
    }

    /** Apple's server uses Apple's own root, which Android does not list. Only that root is trusted, only here. */
    private static synchronized SSLSocketFactory apple(Context c) throws IOException {
        if (apple != null) return apple;
        try (InputStream cert = c.getResources().openRawResource(R.raw.apple_root)) {
            KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
            store.load(null, null);
            store.setCertificateEntry("apple", CertificateFactory.getInstance("X.509").generateCertificate(cert));
            TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trust.init(store);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trust.getTrustManagers(), null);
            return apple = context.getSocketFactory();
        } catch (GeneralSecurityException e) { throw new IOException("Apple's certificate could not be read", e); }
    }
}
