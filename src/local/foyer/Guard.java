package local.foyer;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.net.ConnectivityManager;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Route A from home-probe; no alarms, polling, or wake locks. */
public final class Guard extends AccessibilityService {
    private static Guard running;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Switch logic = new Switch();
    private final Runnable retry = () -> act(logic.timeout(Home.focused, online(this), now()));
    private final Runnable cap = this::expired;
    private FrameLayout cover; // Hides Amazon's screen during a switch: our own picture, then a fade to Home.
    private TextView coverText;
    private PendingIntent pending;
    private int requestCode;
    private boolean receiverRegistered;
    private long seenAt;
    private boolean resetHome;
    private Walk walk;
    private long walkEnds;
    private final Runnable walkOn = this::walkOn;
    private final long session = SystemClock.elapsedRealtimeNanos();
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) { logic.screenOff(); settle(); stopWalk(); }
            else begin(logic.wake(Home.focused, online(Guard.this), now()));
        }
    };

    private static long now() { return SystemClock.uptimeMillis(); }

    @Override protected void onServiceConnected() {
        running = this;
        makeCover();
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen, filter);
        receiverRegistered = true;
        Home.guardStarted();
        begin(logic.connected(SystemClock.elapsedRealtime(), Home.focused, online(this), now()));
    }

    private void makeCover() {
        cover = new FrameLayout(this);
        cover.addView(new Wallpaper(this), new FrameLayout.LayoutParams(-1, -1));
        coverText = new TextView(this);
        coverText.setTextSize(22);
        coverText.setTextColor(Wallpaper.TEXT);
        coverText.setGravity(Gravity.CENTER);
        cover.addView(coverText, new FrameLayout.LayoutParams(-1, -1));
        cover.setVisibility(View.GONE);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT); // So its fade shows Home, not black.
        lp.windowAnimations = 0;
        try { getSystemService(WindowManager.class).addView(cover, lp); }
        catch (RuntimeException e) { cover = null; Foyer.problem(this, "The Home cover could not open."); }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        String pkg = event.getPackageName() == null ? null : event.getPackageName().toString();
        String cls = event.getClassName() == null ? null : event.getClassName().toString();
        if (walk != null && pkg != null && !Walk.isSettings(pkg) && !getPackageName().equals(pkg)
                && !"android.widget.Toast$TN".equals(cls)) stopWalk(); // Alexa, a pop-up or another app came in front.
        if (Switch.isAmazonHome(pkg, cls)) {
            stopWalk();
            begin(logic.amazonHome(Home.focused, online(this), now()));
        } else if (!Switch.ignoreWindow(pkg, cls)) {
            logic.otherWindow();
            settle();
        }
    }

    /** Follows a path through Amazon's Settings, which the caller opens right after this. */
    static boolean walk(Walk path) {
        Guard g = running;
        if (g == null) return false;
        g.walk = path; g.walkEnds = now() + Walk.LIMIT_MS;
        g.handler.removeCallbacks(g.walkOn); g.handler.postDelayed(g.walkOn, Walk.STEP_MS);
        return true;
    }
    static void cancelWalk() { if (running != null) running.stopWalk(); }
    private void stopWalk() { walk = null; handler.removeCallbacks(walkOn); }

    private void walkOn() {
        if (walk == null) return;
        boolean pressed = walk.step(getRootInActiveWindow(), this::press);
        if (walk.done()) { stopWalk(); return; }
        if (now() > walkEnds) {
            Foyer.problem(this, "\"" + walk.wanted() + "\" was not found in Amazon's Settings.");
            Toast.makeText(this, "Please choose " + walk.wanted() + " yourself", Toast.LENGTH_LONG).show();
            stopWalk();
            return;
        }
        handler.postDelayed(walkOn, pressed ? Walk.STEP_MS * 2 : Walk.STEP_MS); // A new page needs a moment.
    }

    /** Amazon's first page takes a click. Its Display pages accept a click but ignore it, so those get a tap. */
    private boolean press(AccessibilityNodeInfo row) {
        if (Switch.AMAZON.contentEquals(row.getPackageName())) return row.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        Rect place = new Rect();
        row.getBoundsInScreen(place);
        DisplayMetrics screen = getResources().getDisplayMetrics();
        if (!place.intersect(0, 0, screen.widthPixels, screen.heightPixels)) return false; // The last row can hang off the edge.
        Path tap = new Path();
        tap.moveTo(place.exactCenterX(), place.exactCenterY());
        return dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(tap, 0, 50)).build(), null, null);
    }

    private void begin(Switch.Do action) {
        if (action != Switch.Do.LAUNCH) return;
        seenAt = now();
        resetHome = !Home.leftForApp;
        handler.postDelayed(cap, Switch.CAP_MS);
        if (cover != null) {
            cover.animate().cancel();
            cover.setAlpha(1);
            cover.getChildAt(0).invalidate(); // The picture may have changed since the last switch.
            cover.setVisibility(View.VISIBLE);
        }
        act(action);
    }

    private void act(Switch.Do action) {
        handler.removeCallbacks(retry);
        if (action == Switch.Do.LAUNCH) {
            launch();
            handler.postDelayed(retry, logic.nextDelay(online(this), now()));
        } else if (action == Switch.Do.GIVE_UP) {
            Foyer.problem(this, "Home took too long. Try Home again.");
            expired();
        }
    }

    private Intent homeIntent() {
        return new Intent(this, Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("guard", true).putExtra("reset_home", resetHome)
                .putExtra("switch_session", session).putExtra("switch_ticket", logic.ticket());
    }

    private void launch() {
        cancelPending();
        boolean connected = online(this);
        // A normal switch is too short to read anything; only a slow one explains itself.
        if (cover != null) coverText.setText(connected && logic.tries() == 1 ? "" : "Opening home…");
        if (connected) {
            pending = PendingIntent.getActivity(this, ++requestCode, homeIntent(), PendingIntent.FLAG_ONE_SHOT,
                    ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle());
            try {
                getSystemService(ConnectivityManager.class)
                        .registerNetworkCallback(new NetworkRequest.Builder().build(), pending);
            } catch (RuntimeException e) {
                Foyer.problem(this, "The fast Home switch was unavailable.");
                plainStart();
            }
        }
        if (!connected || logic.tries() > 1) plainStart();
    }

    private void plainStart() {
        try { startActivity(homeIntent()); }
        catch (RuntimeException e) { Foyer.problem(this, "Home could not open. Try Home again."); }
    }

    private void expired() {
        if (logic.waiting()) Foyer.problem(this, "Home took too long. Try Home again.");
        logic.expire();
        settle();
    }

    private void cancelPending() {
        if (pending == null) return;
        try { getSystemService(ConnectivityManager.class).unregisterNetworkCallback(pending); }
        catch (IllegalArgumentException e) { /* A one-shot callback may already have been released. */ }
        pending.cancel();
        pending = null;
    }

    private void settle() {
        handler.removeCallbacks(retry);
        handler.removeCallbacks(cap);
        cancelPending();
        if (cover != null && cover.getVisibility() == View.VISIBLE)
            cover.animate().alpha(0).setDuration(250).withEndAction(() -> cover.setVisibility(View.GONE));
    }

    static boolean online(Context c) {
        try {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            return cm != null && cm.getAllNetworks().length > 0;
        } catch (RuntimeException e) { return false; }
    }

    static void homeFocused() {
        Guard g = running;
        if (g == null) return;
        if (g.seenAt > 0 && g.logic.waiting())
            Foyer.prefs(g).edit().putLong("last_home", System.currentTimeMillis()).apply();
        g.logic.ourWindowFocused();
        g.seenAt = 0;
        g.settle();
    }

    static void pauseForAmazon() {
        if (running == null) return;
        running.logic.pause();
        running.settle();
    }

    static boolean isRunning() { return running != null; }
    static boolean accepts(Intent intent) {
        if (!intent.getBooleanExtra("guard", false)) return true;
        return running != null && intent.getLongExtra("switch_session", 0) == running.session
                && running.logic.accepts(intent.getIntExtra("switch_ticket", 0));
    }
    static boolean isPaused() { return running != null && running.logic.paused(); }
    @Override public void onInterrupt() { logic.otherWindow(); settle(); }
    @Override public void onDestroy() {
        settle(); stopWalk();
        if (receiverRegistered) unregisterReceiver(screen);
        if (cover != null) getSystemService(WindowManager.class).removeView(cover);
        if (running == this) running = null;
        super.onDestroy();
    }
}
