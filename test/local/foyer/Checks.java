package local.foyer;

final class Checks {
    static int count;
    static void that(boolean ok, String name) {
        count++;
        if (!ok) throw new AssertionError(name);
    }
    interface Failing { void run() throws Exception; }
    static void rejects(Failing action, String name) throws Exception {
        try { action.run(); }
        catch (java.io.IOException e) { that(true, name); return; }
        throw new AssertionError("Accepted: " + name);
    }
}
