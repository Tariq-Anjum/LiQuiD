package local.foyer;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

public final class Foyer extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try { recordCrash(); }
            finally { if (previous != null) previous.uncaughtException(thread, error); }
        });
    }

    private void recordCrash() {
        SharedPreferences prefs = prefs(this);
        long now = System.currentTimeMillis();
        List<Long> times = CrashWindow.recent(prefs.getString("crashes", ""), now);
        times.add(now);
        String saved = times.stream().map(String::valueOf).collect(Collectors.joining(","));
        prefs.edit().putString("crashes", saved)
                .putBoolean("safe", prefs.getBoolean("safe", false) || times.size() >= CrashWindow.LIMIT).commit();
        problem(this, "LiQuiD stopped unexpectedly.");
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("health", MODE_PRIVATE); }
    static boolean safe(Context c) { return prefs(c).getBoolean("safe", false); }
    static void leaveSafe(Context c) {
        prefs(c).edit().putBoolean("safe", false).remove("crashes").commit();
    }

    static synchronized void problem(Context c, String sentence) {
        String line = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()) + " — " + sentence;
        String prior = prefs(c).getString("problems", "");
        String[] lines = prior.isEmpty() ? new String[0] : prior.split("\n");
        StringBuilder value = new StringBuilder();
        for (int i = Math.max(0, lines.length - 19); i < lines.length; i++) value.append(lines[i]).append('\n');
        value.append(line);
        prefs(c).edit().putString("problems", value.toString()).commit();
    }
}
