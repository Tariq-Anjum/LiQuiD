package local.foyer;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads Apple's aerial list. Plain Java, so the PC tests can check it. */
final class AerialList {
    static final String HOST = "https://sylvan.apple.com/";
    private AerialList() { }

    /** One file out of a plain tar archive, or null. */
    static byte[] file(byte[] tar, String name) {
        for (int at = 0; at + 512 <= tar.length; ) {
            String entry = text(tar, at, 100);
            if (entry.isEmpty()) return null; // The end of the archive.
            long size = Long.parseLong(text(tar, at + 124, 12).trim().isEmpty() ? "0" : text(tar, at + 124, 12).trim(), 8);
            int start = at + 512;
            if (size < 0 || start + size > tar.length) return null;
            if (entry.equals(name) || entry.endsWith("/" + name)) {
                byte[] out = new byte[(int) size];
                System.arraycopy(tar, start, out, 0, out.length);
                return out;
            }
            at = start + (int) ((size + 511) / 512 * 512);
        }
        return null;
    }

    private static String text(byte[] tar, int at, int length) {
        int end = at;
        while (end < at + length && tar[end] != 0) end++;
        return new String(tar, at, end - at, StandardCharsets.US_ASCII);
    }

    /** Video addresses of one quality, such as url-1080-SDR. Only Apple's own server is accepted. */
    static List<String> videos(String json, String quality) {
        List<String> found = new ArrayList<>();
        Matcher m = Pattern.compile("\"" + Pattern.quote(quality) + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        while (m.find()) {
            String url = m.group(1).replace("\\/", "/");
            if (url.startsWith(HOST) && !url.contains("..") && !found.contains(url)) found.add(url);
        }
        return found;
    }
}
