package local.foyer;

public final class SwitchTest {
    public static void main(String[] args) {
        Checks.that(Switch.isStockHome(Switch.AMAZON, "ui.HomeActivity_vNext"), "Home match");
        Checks.that(!Switch.isStockHome(Switch.AMAZON, "ui.MainSettingsActivity"), "Settings match");
        Checks.that(Switch.isStockHome(Switch.GOOGLE, "com.google.android.tvlauncher.MainActivity"), "Android TV Home match");
        Checks.that(!Switch.isStockHome(Switch.GOOGLE, "com.google.android.tvlauncher.appsview.AppsViewActivity"), "Android TV apps list is not Home");
        Checks.that(!Switch.isStockHome("com.spocky.projengmenu", "com.spocky.projengmenu.ui.home.MainActivity"), "other launchers are not Home");
        Checks.that(!Switch.ignoreWindow("com.lonelycatgames.Xplore", ".Browser"), "X-plore is another app");
        for (String pkg : new String[]{"android", "local.foyer", "com.android.systemui",
                "com.amazon.vizzini", "com.amazon.tv.ime"})
            Checks.that(Switch.ignoreWindow(pkg, ".Overlay"), "ignored overlay " + pkg);
        Checks.that(Switch.ignoreWindow("com.example.app", "android.widget.Toast"), "framework window");
        Switch s = new Switch();
        Checks.that(s.timeout(false, true, 0) == Switch.Do.NOTHING, "idle has no work");
        Checks.that(s.amazonHome(false, true, 0) == Switch.Do.LAUNCH, "Home switches");
        Checks.that(s.amazonHome(false, true, 100) == Switch.Do.NOTHING, "double event shares cap");
        Checks.that(s.timeout(false, true, 1500) == Switch.Do.LAUNCH && s.tries() == 2, "missed event retries");
        Checks.that(s.timeout(false, true, 3000) == Switch.Do.LAUNCH && s.tries() == 3, "last retry");
        Checks.that(s.timeout(false, true, 4500) == Switch.Do.NOTHING, "wait for queued launch");
        Checks.that(s.timeout(false, true, 8000) == Switch.Do.GIVE_UP, "bounded retries");
        Checks.that(s.timeout(false, true, 8001) == Switch.Do.NOTHING, "give up once");
        s.expire();
        Checks.that(s.wake(false, true, 8500) == Switch.Do.LAUNCH, "wake tries again after giving up");
        s.otherWindow();
        s.amazonHome(false, true, 9000);
        s.otherWindow();
        Checks.that(s.timeout(false, true, 10500) == Switch.Do.NOTHING, "app mid-switch wins");
        Checks.that(s.amazonHome(true, true, 11000) == Switch.Do.NOTHING, "late Amazon event ignored");
        s.amazonHome(false, true, 12000);
        Checks.that(s.timeout(true, true, 13500) == Switch.Do.NOTHING && !s.waiting(), "focus stops retry");
        s.amazonHome(false, true, 14000);
        s.ourWindowFocused();
        Checks.that(!s.waiting(), "draw acknowledgement cancels");
        s.pause();
        Checks.that(s.amazonHome(false, true, 15000) == Switch.Do.NOTHING && s.paused(), "Fire Home stays");
        s.otherWindow();
        Checks.that(!s.paused(), "any real app resumes");
        s.pause();
        s.ourWindowFocused();
        Checks.that(!s.paused(), "our screen resumes");
        s.pause();
        s.amazonHome(false, true, 16000);
        s.screenOff();
        Checks.that(s.wake(false, true, 17000) == Switch.Do.LAUNCH, "wake from Amazon resumes");
        s.otherWindow();
        Checks.that(s.wake(false, true, 18000) == Switch.Do.NOTHING, "wake leaves an app alone");
        Switch offline = new Switch();
        Checks.that(offline.amazonHome(false, false, 0) == Switch.Do.LAUNCH, "offline plain launch");
        Checks.that(offline.nextDelay(false, 0) == 6500, "offline waits full window");
        Checks.that(offline.timeout(false, false, 6500) == Switch.Do.LAUNCH, "offline second chance");
        Checks.that(offline.nextDelay(false, 6500) == 1500, "second chance has time to arrive");
        Checks.that(offline.accepts(offline.ticket()), "second chance is still welcome");
        Checks.that(offline.timeout(false, false, 8000) == Switch.Do.GIVE_UP, "offline hard cap");
        Checks.that(!offline.accepts(offline.ticket()), "too late is refused");
        Switch boot = new Switch();
        Checks.that(boot.connected(179999, false, true, 0) == Switch.Do.LAUNCH, "boot switch");
        boot.otherWindow();
        Checks.that(boot.connected(1000, false, true, 1) == Switch.Do.NOTHING, "boot only once per connection");
        Checks.that(new Switch().connected(180000, false, true, 0) == Switch.Do.NOTHING, "late bind leaves app alone");
        System.out.println("SwitchTest PASS (" + Checks.count + " checks)");
    }
}
