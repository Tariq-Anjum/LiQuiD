package local.foyer;

public final class CrashWindowTest {
    public static void main(String[] args) {
        Checks.that(CrashWindow.recent("1000", 3000).size() + 1 >= CrashWindow.LIMIT, "second quick crash enters safe mode");
        Checks.that(CrashWindow.recent("1000", 62001).size() + 1 < CrashWindow.LIMIT, "two slow crashes do not");
        Checks.that(CrashWindow.recent("1000,2000", 62001).isEmpty(), "old crashes expire");
        Checks.that(CrashWindow.recent("90000,broken,1000", 2000).size() == 1, "invalid and future dates ignored");
        Checks.that(CrashWindow.recent("1000,2000,3000,4000", 5000).size() == 3, "history bounded");
        System.out.println("CrashWindowTest PASS (" + Checks.count + " checks)");
    }
}
