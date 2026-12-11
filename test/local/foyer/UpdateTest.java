package local.foyer;

import java.net.URL;

public final class UpdateTest {
    public static void main(String[] args) throws Exception {
        Checks.that(Update.newer("v1.4", "1.3.1"), "1.4 is newer than 1.3.1");
        Checks.that(Update.newer("v1.3.10", "1.3.9"), "numbers, not letters");
        Checks.that(Update.newer("1.3.1.1", "1.3.1"), "a longer version is newer");
        Checks.that(!Update.newer("v1.3.1", "1.3.1"), "the same version is not newer");
        Checks.that(!Update.newer("v1.3", "1.3.1"), "an older version is not newer");
        Checks.that(!Update.newer("v2.0-beta", "1.3.1"), "an unreadable version is not offered");
        String sums = "058f3c7b904fdfeaa60b72dfcee597b149dcf02d2f1cc33333b80f04b3b8d318  LiQuiD.apk\n";
        Checks.that("058f3c7b904fdfeaa60b72dfcee597b149dcf02d2f1cc33333b80f04b3b8d318".equals(Update.hashFor(sums, "LiQuiD.apk")), "finds the app's hash");
        Checks.that(Update.hashFor(sums, "Other.apk") == null, "no hash for another file");
        Checks.that(Update.hashFor("nothex  LiQuiD.apk", "LiQuiD.apk") == null, "a broken line is not a hash");
        Checks.that(Update.trusted(new URL("https://github.com/Tariq-Anjum/LiQuiD/releases/download/v1.4/LiQuiD.apk")), "GitHub");
        Checks.that(Update.trusted(new URL("https://release-assets.githubusercontent.com/x")), "GitHub's file server");
        Checks.that(!Update.trusted(new URL("http://github.com/x")), "never plain http");
        Checks.that(!Update.trusted(new URL("https://github.com.evil.example/x")), "not a look-alike host");
        Checks.that(!Update.trusted(new URL("https://evilgithubusercontent.com/x")), "not a look-alike file server");
        Checks.that("New: updates\nFaster Home".equals(Update.notes("## New: **updates**\r\n\r\n- Faster Home\n")), "plain notes: " + Update.notes("## New: **updates**\r\n\r\n- Faster Home\n"));
        Checks.that(Update.notes("x".repeat(400)).length() == 258, "long notes are cut");
        Checks.that(Update.fits(Update.AddOn.ICONS, "Projectivy_Icon_Pack_1.1.9.apk", "armeabi-v7a"), "the icon pack fits every TV");
        Checks.that(Update.fits(Update.AddOn.LOCALSEND, "LocalSend-1.19.0-android-arm32v7.apk", "armeabi-v7a"), "32-bit LocalSend for a 32-bit TV");
        Checks.that(!Update.fits(Update.AddOn.LOCALSEND, "LocalSend-1.19.0-android-arm64v8.apk", "armeabi-v7a"), "no 64-bit LocalSend for a 32-bit TV");
        Checks.that(Update.fits(Update.AddOn.LOCALSEND, "LocalSend-1.19.0-android-arm64v8.apk", "arm64-v8a"), "64-bit LocalSend for a 64-bit TV");
        Checks.that(!Update.fits(Update.AddOn.LOCALSEND, "LocalSend-1.19.0-android-google-play.apk", "arm64-v8a"), "never the Play Store build");
        Checks.that(!Update.fits(Update.AddOn.LOCALSEND, "LocalSend-1.19.0-windows-x86-64.msix", "x86_64"), "only Android apps");
        System.out.println("UpdateTest PASS");
    }
}
