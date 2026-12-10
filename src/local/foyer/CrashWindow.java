package local.foyer;

import java.util.ArrayList;
import java.util.List;

final class CrashWindow {
    /** Android stops restarting an app after two quick crashes, so the next start must already be safe. */
    static final int LIMIT = 2;
    private CrashWindow() { }
    static List<Long> recent(String saved, long now) {
        List<Long> times = new ArrayList<>();
        for (String part : saved.split(",")) {
            try {
                long time = Long.parseLong(part);
                if (time <= now && now - time <= 60000 && times.size() < 3) times.add(time);
            } catch (NumberFormatException e) { /* An interrupted preference write starts a new window. */ }
        }
        return times;
    }
}
