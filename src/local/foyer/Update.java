package local.foyer;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Looks for a newer LiQuiD on GitHub once after each start, the way SmartTube does: fetch, check, then ask.
 * Nothing is installed without the user choosing Install, and Android asks once more.
 */
final class Update {
    static final String LATEST = "https://api.github.com/repos/Tariq-Anjum/LiQuiD/releases/latest";
    private static final int MOST_APK = 8_000_000, MOST_ADD_ON = 80_000_000, MOST_TEXT = 200_000, HOPS = 5;

    /** Free apps LiQuiD can fetch from their makers' own GitHub releases; it does not ship them itself. */
    enum AddOn {
        ICONS("Projectivy Icon Pack", "dev.projectivy.blueprint.app", "SicMundus86/ProjectivyIconPack", "", "about 17 MB"),
        LOCALSEND("LocalSend", "org.localsend.localsend_app", "localsend/localsend", "-android-", "about 40 MB");
        final String label, pkg, repo, tag, size;
        AddOn(String label, String pkg, String repo, String tag, String size) { this.label = label; this.pkg = pkg; this.repo = repo; this.tag = tag; this.size = size; }
    }

    /** Which of a release's apps fits this TV: the icon pack has one; LocalSend has one per processor type. */
    static boolean fits(AddOn addOn, String asset, String abi) {
        if (!asset.endsWith(".apk")) return false;
        if (addOn.tag.isEmpty()) return true;
        String cpu = abi.equals("arm64-v8a") ? "arm64v8" : abi.startsWith("armeabi") ? "arm32v7" : abi.equals("x86_64") ? "x64" : "?";
        return asset.endsWith(addOn.tag + cpu + ".apk");
    }
    private static final long RETRY_MS = 2 * 60_000;
    private static volatile boolean done; // This start has been checked.
    private static volatile long tried;
    private Update() { }

    static final class Found {
        final String version, notes;
        final File apk;
        Found(String version, String notes, File apk) { this.version = version; this.notes = notes; this.apk = apk; }
    }

    /** Once per start; after a failure (no network yet) again a little later. */
    static boolean due(long now) { return !done && (tried == 0 || now - tried > RETRY_MS); }

    static String version(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return "?"; }
    }

    /** "v1.4" is newer than "1.3.1"; anything unreadable is not. */
    static boolean newer(String latest, String mine) {
        String l = latest.replaceFirst("^[vV]", "");
        if (!l.matches("\\d{1,6}(\\.\\d{1,6}){0,4}") || !mine.matches("\\d{1,6}(\\.\\d{1,6}){0,4}")) return false;
        String[] a = l.split("\\."), b = mine.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x, y;
            try { x = i < a.length ? Integer.parseInt(a[i]) : 0; y = i < b.length ? Integer.parseInt(b[i]) : 0; }
            catch (NumberFormatException e) { return false; }
            if (x != y) return x > y;
        }
        return false;
    }

    /** The release notes' first lines, without Markdown signs, short enough for a menu. */
    static String notes(String body) {
        StringBuilder out = new StringBuilder();
        for (String line : body.split("\\r?\\n")) {
            String plain = line.replaceAll("[#*_`>]", "").replaceFirst("^\\s*[-+]\\s+", "").trim();
            if (plain.isEmpty()) continue;
            if (out.length() > 0) out.append('\n');
            out.append(plain);
            if (out.length() > 260) return out.substring(0, 257) + "\u2026";
        }
        return out.toString();
    }

    /** The hash listed for a file in a SHA256SUMS text, or null. */
    static String hashFor(String sums, String name) {
        for (String line : sums.split("\n")) {
            String[] part = line.trim().split("\\s+\\*?");
            if (part.length == 2 && part[1].equals(name) && part[0].matches("[0-9a-fA-F]{64}")) return part[0].toLowerCase(Locale.ROOT);
        }
        return null;
    }

    /** Only GitHub, only https: the download link leads on to GitHub's file server. */
    static boolean trusted(URL url) {
        String host = url.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(url.getProtocol()) && (host.equals("github.com") || host.equals("api.github.com")
                || host.endsWith(".githubusercontent.com"));
    }

    /** Slow. Null when this is the newest version; the new app is downloaded and checked before it is offered. */
    static Found check(Context c) throws IOException {
        tried = System.currentTimeMillis();
        try {
            JSONObject release = new JSONObject(text(LATEST));
            String tag = release.getString("tag_name");
            if (release.optBoolean("draft") || release.optBoolean("prerelease") || !newer(tag, version(c))) { done = true; return null; }
            String apkUrl = null, sumsUrl = null;
            JSONArray assets = release.getJSONArray("assets");
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.getJSONObject(i);
                if (asset.getString("name").equals("LiQuiD.apk")) apkUrl = asset.getString("browser_download_url");
                if (asset.getString("name").equals("SHA256SUMS")) sumsUrl = asset.getString("browser_download_url");
            }
            if (apkUrl == null || sumsUrl == null) throw new IOException("The release has no app");
            String want = hashFor(text(sumsUrl), "LiQuiD.apk");
            if (want == null) throw new IOException("The release lists no checksum");
            File apk = new File(c.getCacheDir(), "update.apk");
            download(apkUrl, want, apk, MOST_APK);
            PackageInfo info = c.getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
            PackageInfo mine = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (info == null || !c.getPackageName().equals(info.packageName) || info.getLongVersionCode() <= mine.getLongVersionCode()) {
                delete(apk); done = true; return null;
            }
            done = true;
            String name = info.versionName == null ? tag.replaceFirst("^[vV]", "") : info.versionName;
            return new Found(name, notes(release.optString("body", "")), apk);
        } catch (JSONException | PackageManager.NameNotFoundException e) {
            throw new IOException("Unexpected answer from GitHub", e);
        }
    }

    /** Slow. Downloads an add-on's newest release and checks it against the SHA-256 that GitHub lists for it. */
    static File addOn(Context c, AddOn addOn) throws IOException {
        try {
            JSONArray assets = new JSONObject(text("https://api.github.com/repos/" + addOn.repo + "/releases/latest")).getJSONArray("assets");
            String url = null, want = null;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.getJSONObject(i);
                if (!fits(addOn, asset.getString("name"), android.os.Build.SUPPORTED_ABIS[0])) continue;
                if (url != null) throw new IOException("The release has more than one app for this TV");
                url = asset.getString("browser_download_url");
                String digest = asset.optString("digest", "");
                want = digest.matches("sha256:[0-9a-f]{64}") ? digest.substring(7) : null;
            }
            if (url == null || want == null) throw new IOException("The release has no checked app for this TV");
            File apk = new File(c.getCacheDir(), "add-on.apk");
            download(url, want, apk, MOST_ADD_ON);
            PackageInfo info = c.getPackageManager().getPackageArchiveInfo(apk.getPath(), 0);
            if (info == null || !addOn.pkg.equals(info.packageName)) { delete(apk); throw new IOException("That is not " + addOn.label); }
            return apk;
        } catch (JSONException e) { throw new IOException("Unexpected answer from GitHub", e); }
    }

    private static void download(String url, String sha256, File to, int most) throws IOException {
        MessageDigest sha;
        try { sha = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IOException(e); }
        try (OutputStream out = new FileOutputStream(to)) { get(url, new DigestOut(out, sha), most); }
        if (!sha256.equals(hex(sha.digest()))) { delete(to); throw new IOException("The download is damaged"); }
    }

    /** Hands a checked app to Android, which asks the user to confirm. UpdateDone shows that question. */
    static void install(Context c, File apk) throws IOException { install(c, apk, c.getPackageName()); }

    static void install(Context c, File apk, String pkg) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(pkg);
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (OutputStream out = session.openWrite("LiQuiD.apk", 0, apk.length()); InputStream in = new FileInputStream(apk)) {
                byte[] part = new byte[65536];
                for (int n = in.read(part); n >= 0; n = in.read(part)) out.write(part, 0, n);
                session.fsync(out);
            }
            Intent result = new Intent(c, UpdateDone.class);
            session.commit(PendingIntent.getBroadcast(c, id, result, PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender());
        } catch (IOException | RuntimeException e) {
            installer.abandonSession(id);
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        } finally { delete(apk); }
    }

    private static String text(String url) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        get(url, out, MOST_TEXT);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void get(String address, OutputStream out, int most) throws IOException {
        URL url = new URL(address);
        for (int hop = 0; hop <= HOPS; hop++) {
            if (!trusted(url)) throw new IOException("Not a GitHub address");
            HttpURLConnection web = (HttpURLConnection) url.openConnection();
            try {
                web.setConnectTimeout(10_000); web.setReadTimeout(20_000);
                web.setInstanceFollowRedirects(false); // Each hop is checked above.
                web.setRequestProperty("User-Agent", "LiQuiD");
                web.setRequestProperty("Accept", url.getHost().equals("api.github.com") ? "application/vnd.github+json" : "*/*");
                int code = web.getResponseCode();
                if (code / 100 == 3 && web.getHeaderField("Location") != null) { url = new URL(url, web.getHeaderField("Location")); continue; }
                if (code != 200) throw new IOException("GitHub answered " + code);
                try (InputStream in = web.getInputStream()) {
                    byte[] part = new byte[32768];
                    int total = 0;
                    for (int n = in.read(part); n >= 0; n = in.read(part)) {
                        total += n;
                        if (total > most) throw new IOException("Answer too large");
                        out.write(part, 0, n);
                    }
                }
                return;
            } finally { web.disconnect(); }
        }
        throw new IOException("Too many redirects");
    }

    private static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder();
        for (byte b : bytes) s.append(String.format(Locale.ROOT, "%02x", b));
        return s.toString();
    }

    private static void delete(File f) { if (!f.delete()) f.deleteOnExit(); }

    private static final class DigestOut extends OutputStream {
        private final OutputStream out;
        private final MessageDigest sha;
        DigestOut(OutputStream out, MessageDigest sha) { this.out = out; this.sha = sha; }
        @Override public void write(int b) throws IOException { out.write(b); sha.update((byte) b); }
        @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); sha.update(b, off, len); }
    }
}
