package local.foyer;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Checks the banner-to-logo cut. With a folder argument it also cuts real banners named by package. */
public final class LogoTest {
    public static void main(String[] args) throws Exception {
        int w = 64, h = 36;
        int[] plain = new int[w * h];
        for (int i = 0; i < plain.length; i++) {
            int x = i % w, y = i / w;
            boolean letter = x > 20 && x < 44 && y > 12 && y < 24;
            plain[i] = letter ? 0xff202020 : 0xffffffff; // Dark lettering on white.
        }
        Logo.Cut cut = Logo.cut(plain, w, h);
        Checks.that(cut != null && cut.width == 23 && cut.height == 11, "white background taken out, logo trimmed");
        int middle = cut.pixels[18 * w + 32], corner = cut.pixels[0];
        Checks.that(middle >>> 24 == 255 && (middle & 0xffffff) == 0xffffff, "dark grey lettering turns white");
        Checks.that(corner >>> 24 == 0, "background is see-through");
        int[] noisy = new int[w * h];
        java.util.Random random = new java.util.Random(3);
        for (int i = 0; i < noisy.length; i++) noisy[i] = 0xff000000 | (100 + random.nextInt(155)) << 16 | random.nextInt(256) << 8 | random.nextInt(256);
        Checks.that(Logo.cut(noisy, w, h) == null, "a photo banner keeps the app icon");
        Checks.that(Logo.cut(new int[10], 2, 5) == null, "tiny picture refused");
        if (args.length == 1) {
            for (String pkg : new String[]{"com.amazon.minitv.android.app", "com.firestick.shemaroome", "com.ht.ottplay", "playboxtv.tv.firestick.in"})
                Checks.that(cut(new File(args[0], pkg + ".png")) != null, "real logo: " + pkg);
            Checks.that(cut(new File(args[0], "com.zee5.amazon.png")) == null, "gradient banner keeps the icon");
        }
        System.out.println("LogoTest PASS (" + Checks.count + " checks)");
    }

    private static Logo.Cut cut(File file) throws Exception {
        BufferedImage image = ImageIO.read(file);
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        return Logo.cut(pixels, image.getWidth(), image.getHeight());
    }
}
