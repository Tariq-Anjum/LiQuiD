package local.foyer;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.util.Xml;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

/** Icon packs made for other launchers (Projectivy, Nova and the like) declare these actions and an appfilter list. */
final class IconPack {
    private static final String[] ACTIONS = {"org.adw.launcher.THEMES", "com.novalauncher.THEME"};
    final String pkg;
    final Resources res;
    private final IconMap map;
    private final Set<String> names; // Every picture the pack offers, for choosing one by hand.
    private final Map<String, String> byPlainName = new java.util.HashMap<>();

    private IconPack(String pkg, Resources res, IconMap map, Set<String> names) {
        this.pkg = pkg; this.res = res; this.map = map; this.names = names;
        for (String name : names) byPlainName.putIfAbsent(plain(name), name);
    }

    /** A picture named exactly like the app ("Sony LIV" finds sonyliv), for app versions the pack does not list. */
    int byName(String label) {
        String name = byPlainName.get(plain(label));
        return name == null || plain(label).length() < 3 ? 0 : resource(name);
    }

    /** Installed packs: package name to label. */
    static Map<String, String> installed(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, String> found = new LinkedHashMap<>();
        for (String action : ACTIONS)
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(action), 0))
                found.putIfAbsent(r.activityInfo.packageName, r.loadLabel(pm).toString());
        return found;
    }

    /** Slow: call it off the main thread. Null when the pack is missing or has no usable list. */
    static IconPack load(Context c, String pkg) {
        if (pkg.isEmpty()) return null;
        try {
            Resources res = c.getPackageManager().getResourcesForApplication(pkg);
            IconMap map = new IconMap();
            Set<String> names = new LinkedHashSet<>();
            int id = res.getIdentifier("appfilter", "xml", pkg);
            if (id != 0) read(res.getXml(id), map, names);
            else try (InputStream in = res.getAssets().open("appfilter.xml")) {
                XmlPullParser parser = Xml.newPullParser();
                parser.setInput(in, "UTF-8");
                read(parser, map, names);
            }
            int all = res.getIdentifier("drawable", "xml", pkg); // The pack's full list, when it has one.
            if (all != 0) read(res.getXml(all), new IconMap(), names);
            return map.isEmpty() ? null : new IconPack(pkg, res, map, names);
        } catch (PackageManager.NameNotFoundException | IOException | XmlPullParserException | RuntimeException e) {
            return null;
        }
    }

    private static void read(XmlPullParser parser, IconMap map, Set<String> names) throws IOException, XmlPullParserException {
        for (int event = parser.getEventType(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
            if (event != XmlPullParser.START_TAG || !"item".equals(parser.getName())) continue;
            String drawable = parser.getAttributeValue(null, "drawable");
            if (drawable != null && drawable.matches("[a-z0-9_]{1,100}") && names.size() < IconMap.MOST) names.add(drawable);
            if (!map.add(parser.getAttributeValue(null, "component"), drawable)) return;
        }
    }

    /** The pack's picture for this app, or 0. */
    int resource(String app, String activity) {
        String name = map.find(app, activity);
        return name == null ? 0 : resource(name);
    }

    int resource(String name) { return res.getIdentifier(name, "drawable", pkg); }

    /** Pictures whose name holds the words typed, most alike first. */
    List<String> search(String words, int most) {
        String wanted = plain(words);
        List<String> starts = new ArrayList<>(), contains = new ArrayList<>();
        for (String name : names) {
            String p = plain(name);
            if (wanted.isEmpty() || p.startsWith(wanted)) starts.add(name);
            else if (p.contains(wanted)) contains.add(name);
        }
        starts.addAll(contains);
        return starts.subList(0, Math.min(most, starts.size()));
    }

    static String plain(String text) { return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", ""); }
}
