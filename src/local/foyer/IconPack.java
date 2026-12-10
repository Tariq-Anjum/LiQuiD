package local.foyer;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.util.Xml;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

/** Icon packs made for other launchers (Projectivy, Nova and the like) declare these actions and an appfilter list. */
final class IconPack {
    private static final String[] ACTIONS = {"org.adw.launcher.THEMES", "com.novalauncher.THEME"};
    final String pkg;
    final Resources res;
    private final IconMap map;

    private IconPack(String pkg, Resources res, IconMap map) { this.pkg = pkg; this.res = res; this.map = map; }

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
            int id = res.getIdentifier("appfilter", "xml", pkg);
            if (id != 0) read(res.getXml(id), map);
            else try (InputStream in = res.getAssets().open("appfilter.xml")) {
                XmlPullParser parser = Xml.newPullParser();
                parser.setInput(in, "UTF-8");
                read(parser, map);
            }
            return map.isEmpty() ? null : new IconPack(pkg, res, map);
        } catch (PackageManager.NameNotFoundException | IOException | XmlPullParserException | RuntimeException e) {
            return null;
        }
    }

    private static void read(XmlPullParser parser, IconMap map) throws IOException, XmlPullParserException {
        for (int event = parser.getEventType(); event != XmlPullParser.END_DOCUMENT; event = parser.next())
            if (event == XmlPullParser.START_TAG && "item".equals(parser.getName())
                    && !map.add(parser.getAttributeValue(null, "component"), parser.getAttributeValue(null, "drawable"))) return;
    }

    /** The pack's picture for this app, or 0. */
    int resource(String app, String activity) {
        String name = map.find(app, activity);
        return name == null ? 0 : res.getIdentifier(name, "drawable", pkg);
    }
}
