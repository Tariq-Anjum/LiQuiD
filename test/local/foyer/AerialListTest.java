package local.foyer;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Checks the reader of Apple's aerial list. With a path argument it also reads a real downloaded list. */
public final class AerialListTest {
    public static void main(String[] args) throws Exception {
        String json = "{\"assets\":[{\"url-1080-SDR\":\"https://sylvan.apple.com/Aerials/2x/Videos/A.mov\",\"url-1080-H264\":\"https://sylvan.apple.com/Videos/A_AVC.mov\"},"
                + "{\"url-1080-SDR\":\"https:\\/\\/sylvan.apple.com\\/Aerials\\/B.mov\"},{\"url-1080-SDR\":\"https://evil.example/C.mov\"},"
                + "{\"url-1080-SDR\":\"https://sylvan.apple.com/../x.mov\"},{\"url-1080-SDR\":\"https://sylvan.apple.com/Aerials/2x/Videos/A.mov\"}]}";
        byte[] tar = tar("other.txt", "skip me".getBytes(StandardCharsets.UTF_8), "entries.json", json.getBytes(StandardCharsets.UTF_8));
        byte[] found = AerialList.file(tar, "entries.json");
        Checks.that(found != null && new String(found, StandardCharsets.UTF_8).equals(json), "file found after another file");
        Checks.that(AerialList.file(tar, "missing.json") == null, "missing file is null");
        Checks.that(AerialList.file(new byte[100], "entries.json") == null, "short archive is null");
        byte[] broken = tar.clone(); System.arraycopy(octal(999999), 0, broken, 1024 + 124, 12);
        Checks.that(AerialList.file(broken, "entries.json") == null, "size past the end is refused");
        List<String> sdr = AerialList.videos(json, "url-1080-SDR");
        Checks.that(sdr.equals(List.of("https://sylvan.apple.com/Aerials/2x/Videos/A.mov", "https://sylvan.apple.com/Aerials/B.mov")),
                "only Apple's server, no climbing out, no repeats: " + sdr);
        Checks.that(AerialList.videos(json, "url-1080-H264").equals(List.of("https://sylvan.apple.com/Videos/A_AVC.mov")), "other quality");
        if (args.length == 1) {
            byte[] real = AerialList.file(Files.readAllBytes(Path.of(args[0])), "entries.json");
            int n = real == null ? 0 : AerialList.videos(new String(real, StandardCharsets.UTF_8), "url-1080-SDR").size();
            Checks.that(n > 50, "real list has many videos: " + n);
        }
        System.out.println("AerialListTest PASS (" + Checks.count + " checks)");
    }

    private static byte[] tar(Object... nameAndData) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < nameAndData.length; i += 2) {
            byte[] header = new byte[512], name = ((String) nameAndData[i]).getBytes(StandardCharsets.US_ASCII), data = (byte[]) nameAndData[i + 1];
            System.arraycopy(name, 0, header, 0, name.length);
            System.arraycopy(octal(data.length), 0, header, 124, 12);
            out.write(header); out.write(data); out.write(new byte[(512 - data.length % 512) % 512]);
        }
        out.write(new byte[1024]);
        return out.toByteArray();
    }

    private static byte[] octal(long n) { return String.format("%011o\0", n).getBytes(StandardCharsets.US_ASCII); }
}
