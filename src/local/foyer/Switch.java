package local.foyer;

/** Home guard decisions. Times are monotonic milliseconds. Adapted from the proven probe. */
final class Switch {
    enum Do { NOTHING, LAUNCH, GIVE_UP }
    static final String AMAZON = "com.amazon.tv.launcher";
    static final String GOOGLE = "com.google.android.tvlauncher"; // Android TV's own home screen, such as on a Mi Box.
    static final long CAP_MS = 8000;
    static final long OFFLINE_WAIT_MS = 6500;
    static final long RETRY_MS = 1500;
    private boolean waiting;
    private boolean amazonInFront;
    private boolean paused;
    private boolean bootChecked;
    private long started;
    private long deadline;
    private int tries;
    private int ticket;
    private boolean ticketValid;

    /** The TV's own home screen: Amazon's on a Fire TV, Google's on an Android TV. */
    static boolean isStockHome(String pkg, String cls) {
        if (cls == null) return false;
        return AMAZON.equals(pkg) && cls.contains("HomeActivity") || GOOGLE.equals(pkg) && cls.endsWith(".MainActivity");
    }

    static boolean ignoreWindow(String pkg, String cls) {
        return pkg == null || cls == null || pkg.equals("local.foyer") || pkg.equals("android")
                || pkg.equals("com.android.systemui") || pkg.equals("com.amazon.vizzini")
                || pkg.equals("com.amazon.tv.ime") || pkg.equals("com.google.android.katniss") // Alexa and Google voice.
                || pkg.equals("com.google.android.inputmethod.latin") || cls.startsWith("android.");
    }

    Do amazonHome(boolean oursFocused, boolean online, long now) {
        if (oursFocused) return Do.NOTHING;
        amazonInFront = true;
        if (paused) return Do.NOTHING;
        if (waiting) return Do.NOTHING; // Repeated window events must never extend the cover cap.
        waiting = true;
        ticket++;
        ticketValid = true;
        tries = 1;
        started = now;
        deadline = now + CAP_MS;
        return Do.LAUNCH;
    }

    Do timeout(boolean oursFocused, boolean online, long now) {
        if (oursFocused) { ourWindowFocused(); return Do.NOTHING; }
        if (!waiting || !amazonInFront || paused) return Do.NOTHING;
        if (now >= deadline) {
            waiting = false;
            ticketValid = false;
            return Do.GIVE_UP;
        }
        if (tries >= 3) return Do.NOTHING;
        tries++;
        return Do.LAUNCH;
    }

    long nextDelay(boolean online, long now) {
        // Offline, the first start is only held back; a second one before that hold ends would be wasted.
        if (!online && tries == 1) return Math.max(1, started + OFFLINE_WAIT_MS - now);
        if (!online || tries >= 3) return Math.max(1, deadline - now); // The last start gets all the time that is left.
        return Math.min(RETRY_MS, Math.max(1, deadline - now));
    }

    void expire() { waiting = false; ticketValid = false; } // Amazon is still in front, so waking tries again.
    void pause() { paused = true; waiting = false; ticketValid = false; }
    void otherWindow() { ourWindowFocused(); ticketValid = false; }
    void ourWindowFocused() { paused = false; amazonInFront = false; waiting = false; }
    void screenOff() { paused = false; waiting = false; ticketValid = false; }
    Do wake(boolean oursFocused, boolean online, long now) {
        return amazonInFront ? amazonHome(oursFocused, online, now) : Do.NOTHING;
    }
    Do connected(long sinceBoot, boolean oursFocused, boolean online, long now) {
        if (bootChecked) return Do.NOTHING;
        bootChecked = true;
        return sinceBoot < 180000 ? amazonHome(oursFocused, online, now) : Do.NOTHING;
    }
    boolean paused() { return paused; }
    boolean waiting() { return waiting; }
    int tries() { return tries; }
    int ticket() { return ticket; }
    boolean accepts(int value) { return ticketValid && ticket == value; }
}
