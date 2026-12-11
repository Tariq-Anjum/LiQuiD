package local.foyer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Persisted package identities include absent apps, so reinstalling keeps their places. */
final class Layout {
    static final int MAX_PACKAGES = 512;
    static final List<String> FIRST = Arrays.asList("com.netflix.ninja", "com.amazon.firebat",
            "com.amazon.amazonvideo.livingroom", "org.smarttube.stable", "com.stremio.one", "in.startv.hotstar",
            "com.onemainstream.sonyliv.android", "com.sonyliv"); // Fire TV and Android TV names of the same apps.
    /** Helpers and Amazon extras that start hidden on a new TV, or when installed later. Unhiding one sticks. */
    static final Set<String> HIDDEN_FIRST = new HashSet<>(Arrays.asList("com.amazon.smarthomemapviewapp",
            "com.amazon.firetv.youtube", "com.amazon.venezia", "com.android.providers.downloads.ui",
            "com.android.documentsui", "com.amazon.ftv.profilepicker", "com.amazon.hedwig", "com.amazon.ftv.screensaver",
            "com.amazon.cloud9", "com.amazon.ssm", "com.amazon.vizzini.ftvcds", "dev.projectivy.blueprint.app",
            "com.android.vending", "com.mitv.tvhome.atv")); // Android TV: Play Store, Xiaomi's PatchWall entry.
    final List<String> order = new ArrayList<>();
    final List<String> favourites = new ArrayList<>();
    final Set<String> hidden = new HashSet<>();
    final Map<String, String> names = new HashMap<>();
    /** A chosen icon per app: "app" (its own), "file" (a picture), or "pack.name/drawable" from an icon pack. */
    final Map<String, String> iconChoice = new HashMap<>();
    static final List<Integer> TIMES = Arrays.asList(20, 60, 1440, 0);
    String wallpaper = "nature";
    int every = 60; // Minutes between changing wallpapers; 0 = after a restart.
    String icons = "glass"; // Or "banners": the pictures the apps bring, which cover the glass.
    String pack = ""; // An installed icon pack, used with glass icons.
    static final List<String> LOOKS = Arrays.asList("auto", "frosted", "clear", "black", "colour");
    String look = "auto";
    static final List<String> RINGS = Arrays.asList("white", "logo", "wallpaper");
    String ring = "white";
    boolean initialized;

    Layout copy() {
        Layout result = new Layout();
        result.order.addAll(order);
        result.favourites.addAll(favourites);
        result.hidden.addAll(hidden);
        result.names.putAll(names);
        result.iconChoice.putAll(iconChoice);
        result.wallpaper = wallpaper;
        result.every = every;
        result.icons = icons;
        result.pack = pack;
        result.look = look;
        result.ring = ring;
        result.initialized = initialized;
        return result;
    }

    boolean discover(String pkg, boolean startHidden) {
        if (order.contains(pkg) || order.size() >= MAX_PACKAGES) return false;
        order.add(pkg);
        if (startHidden || HIDDEN_FIRST.contains(pkg)) hidden.add(pkg);
        return true;
    }

    void firstRun(Set<String> installed) {
        if (initialized) return;
        for (String pkg : FIRST) if (installed.contains(pkg) && favourites.size() < 6) favourites.add(pkg);
        initialized = true;
    }

    /** An uninstalled app keeps its place until that place is needed. */
    boolean favourite(String pkg, Set<String> installed) {
        if (favourites.contains(pkg)) return true;
        for (int i = 0; favourites.size() >= 6 && i < favourites.size(); i++)
            if (!installed.contains(favourites.get(i))) favourites.remove(i);
        if (favourites.size() >= 6) return false;
        favourites.add(pkg);
        hidden.remove(pkg);
        return true;
    }

    void hide(String pkg) { hidden.add(pkg); favourites.remove(pkg); }

    void rename(String pkg, String text) {
        if (text.isEmpty()) names.remove(pkg); else names.put(pkg, text);
    }

    static int navigate(int index, int size, int columns, int dx, int dy) {
        if (size == 0) return 0;
        if (dy < 0) return index >= columns ? index - columns : index;
        if (dy > 0) return Math.min(size - 1, index + columns);
        int col = index % columns;
        if (dx < 0 && col > 0) return index - 1;
        if (dx > 0 && col < columns - 1) return Math.min(size - 1, index + 1);
        return index;
    }

    static void move(List<String> savedOrder, List<String> visible, int from, int to) {
        if (from == to) return;
        String item = visible.get(from);
        String target = visible.get(to);
        int source = savedOrder.indexOf(item);
        int destination = savedOrder.indexOf(target);
        savedOrder.remove(source);
        savedOrder.add(destination, item);
    }

    Properties properties() {
        Properties p = new Properties();
        p.setProperty("version", "1");
        p.setProperty("initialized", Boolean.toString(initialized));
        p.setProperty("order", String.join(",", order));
        p.setProperty("favourites", String.join(",", favourites));
        List<String> sortedHidden = new ArrayList<>(hidden);
        java.util.Collections.sort(sortedHidden);
        p.setProperty("hidden", String.join(",", sortedHidden));
        p.setProperty("wallpaper", wallpaper);
        p.setProperty("every", Integer.toString(every));
        p.setProperty("icons", icons);
        p.setProperty("pack", pack);
        p.setProperty("look", look);
        p.setProperty("ring", ring);
        names.forEach((pkg, name) -> p.setProperty("name." + pkg, name));
        iconChoice.forEach((pkg, icon) -> p.setProperty("icon." + pkg, icon));
        return p;
    }

    static Layout parse(Properties p) throws IOException {
        if (!"1".equals(p.getProperty("version"))) throw new IOException("Unsupported layout version");
        Layout l = new Layout();
        readList(p, "order", l.order, MAX_PACKAGES);
        readList(p, "favourites", l.favourites, 6);
        List<String> hiddenList = new ArrayList<>();
        readList(p, "hidden", hiddenList, MAX_PACKAGES);
        l.hidden.addAll(hiddenList);
        if (!l.order.containsAll(l.favourites) || !l.order.containsAll(l.hidden))
            throw new IOException("Unknown layout package");
        if (l.favourites.stream().anyMatch(l.hidden::contains)) throw new IOException("Hidden favourite");
        l.wallpaper = wallpaper(p.getProperty("wallpaper", ""));
        String every = p.getProperty("every", "60"); // Version 1.0 had no such field.
        l.every = TIMES.stream().filter(t -> t.toString().equals(every)).findFirst()
                .orElseThrow(() -> new IOException("Unknown wallpaper time"));
        l.icons = p.getProperty("icons", "glass"); // Older versions had no such fields.
        if (!l.icons.equals("glass") && !l.icons.equals("banners")) throw new IOException("Unknown icon style");
        l.pack = p.getProperty("pack", "");
        if (!l.pack.isEmpty() && (l.pack.length() > 180 || !l.pack.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")))
            throw new IOException("Invalid icon pack");
        l.look = p.getProperty("look", "auto");
        if (!LOOKS.contains(l.look)) throw new IOException("Unknown look");
        l.ring = p.getProperty("ring", "white");
        if (!RINGS.contains(l.ring)) throw new IOException("Unknown border");
        String init = p.getProperty("initialized", "");
        if (!init.equals("true") && !init.equals("false")) throw new IOException("Invalid layout state");
        l.initialized = Boolean.parseBoolean(init);
        for (String key : p.stringPropertyNames()) readProperty(l, p, key);
        if (!l.initialized && (!l.order.isEmpty() || !l.favourites.isEmpty()))
            throw new IOException("Invalid first-run state");
        return l;
    }

    private static String wallpaper(String name) throws IOException {
        if (name.equals("hills")) return "nature"; // Version 1.0 drew these three itself.
        if (name.equals("graphite") || name.equals("midnight")) return "aurora";
        if (name.equals("album")) return "photo"; // A test build named the photo slideshow so.
        if (!Arrays.asList("nature", "space", "city", "kids", "aurora", "black", "photo", "aerial", "video").contains(name)) throw new IOException("Unknown wallpaper");
        return name;
    }

    private static void readProperty(Layout l, Properties p, String key) throws IOException {
        if (Arrays.asList("version", "initialized", "order", "favourites", "hidden", "wallpaper", "every", "icons", "pack", "look", "ring").contains(key)) return;
        if (key.startsWith("icon.")) {
            String pkg = key.substring(5), icon = p.getProperty(key);
            if (!l.order.contains(pkg) || !validIcon(icon)) throw new IOException("Invalid app icon");
            l.iconChoice.put(pkg, icon);
            return;
        }
        if (!key.startsWith("name.")) throw new IOException("Unknown layout field");
        String pkg = key.substring(5);
        String name = p.getProperty(key);
        if (!l.order.contains(pkg) || name.isEmpty() || name.length() > 160 || hasBadControl(name))
            throw new IOException("Invalid app name");
        l.names.put(pkg, name);
    }

    static boolean validIcon(String icon) {
        return icon.equals("app") || icon.equals("file")
                || icon.length() < 290 && icon.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+/[a-z0-9_]{1,100}");
    }

    private static boolean hasBadControl(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isISOControl(c) && c != '\n' && c != '\t') return true;
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(++i))) return true;
            } else if (Character.isLowSurrogate(c)) return true;
        }
        return false;
    }

    private static void readList(Properties p, String key, List<String> target, int max) throws IOException {
        String value = p.getProperty(key);
        if (value == null) throw new IOException("Missing layout field");
        if (!value.isEmpty()) target.addAll(Arrays.asList(value.split(",", -1)));
        if (target.size() > max || new HashSet<>(target).size() != target.size())
            throw new IOException("Invalid package list");
        for (String pkg : target) {
            if (pkg.length() > 180 || !pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
                    || pkg.equals("local.foyer") || pkg.equals(Switch.AMAZON))
                throw new IOException("Invalid package identity");
        }
    }
}
