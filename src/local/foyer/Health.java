package local.foyer;

import android.content.Context;
import java.text.DateFormat;
import java.util.Date;

/** The health check, in plain sentences. */
final class Health {
    private static final int SHOWN = 4;
    private Health() { }

    static String report(Context c, String layoutState) {
        long last = Foyer.prefs(c).getLong("last_home", 0);
        String time = last == 0 ? "No Home press has been handled yet."
                : "Last Home press handled: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(last)) + ".";
        String network = Guard.online(c) ? "The network is on." : "The network is off, so Home takes about five seconds.";
        return helper() + "\n" + network + "\n" + time + "\n" + layoutState + "\n\n"
                + problems(Foyer.prefs(c).getString("problems", "")) + "\n\nLiQuiD " + Update.version(c);
    }

    private static String helper() {
        if (!Guard.isRunning()) return "The Home button helper is off, so Home opens the TV's own home screen. It has to be switched on again from the computer.";
        return Guard.isPaused() ? "The Home button helper is paused while the TV's own home screen is open." : "The Home button helper is on.";
    }

    private static String problems(String saved) {
        if (saved.isEmpty()) return "No problems recorded.";
        String[] lines = saved.split("\n");
        StringBuilder text = new StringBuilder("Latest problems:");
        for (int i = Math.max(0, lines.length - SHOWN); i < lines.length; i++) text.append('\n').append(lines[i]);
        return text.toString();
    }
}
