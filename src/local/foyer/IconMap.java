package local.foyer;

import java.util.HashMap;
import java.util.Map;

/** Which picture an icon pack gives each app, read from its appfilter list. Pure Java, so it can be tested. */
final class IconMap {
    static final int MOST = 20_000;
    private final Map<String, String> byActivity = new HashMap<>();
    private final Map<String, String> byPackage = new HashMap<>();

    /** raw: ComponentInfo{package/activity}. Returns false once the list is full. */
    boolean add(String raw, String drawable) {
        if (byActivity.size() + byPackage.size() >= MOST) return false;
        if (raw == null || drawable == null || !drawable.matches("[a-z0-9_]{1,100}")) return true;
        if (!raw.startsWith("ComponentInfo{") || !raw.endsWith("}")) return true;
        String inner = raw.substring(14, raw.length() - 1);
        int slash = inner.indexOf('/');
        if (slash <= 0) return true;
        String pkg = inner.substring(0, slash), activity = inner.substring(slash + 1);
        if (activity.startsWith(".")) activity = pkg + activity;
        if (!activity.isEmpty()) byActivity.putIfAbsent(pkg + "/" + activity, drawable);
        byPackage.putIfAbsent(pkg, drawable);
        return true;
    }

    String find(String pkg, String activity) {
        String exact = byActivity.get(pkg + "/" + activity);
        return exact != null ? exact : byPackage.get(pkg);
    }

    boolean isEmpty() { return byPackage.isEmpty(); }
}
