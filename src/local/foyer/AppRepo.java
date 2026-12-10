package local.foyer;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class AppRepo {
    static final class App {
        final String pkg;
        final String label;
        final boolean startHidden;
        final ApplicationInfo info;
        final ResolveInfo activity;
        final long updated;
        App(String pkg, String label, boolean leanback, ApplicationInfo info, ResolveInfo activity, long updated) {
            this.updated = updated; this.pkg = pkg; this.label = label; this.info = info; this.activity = activity;
            startHidden = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && !leanback
                    && !pkg.equals("com.amazon.venezia") && !pkg.equals("com.amazon.cloud9");
        }
    }
    static boolean same(App a, App b) {
        return a != null && b != null && a.updated == b.updated && a.label.equals(b.label);
    }
    interface Listener {
        void names(List<App> apps);
        void picture(String pkg, Bitmap bitmap, int kind);
        void failed();
    }
    private final Context context;
    private final PackageManager pm;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile int generation;

    AppRepo(Context context) { this.context = context; pm = context.getPackageManager(); }

    void load(Listener listener) {
        int token = ++generation;
        worker.execute(() -> {
            try {
                List<App> apps = query();
                main.post(() -> { if (token == generation) listener.names(apps); });
            } catch (RuntimeException e) {
                main.post(() -> { if (token == generation) listener.failed(); });
            }
        });
    }

    /**
     * glass: the app's icon or a pack's logo, never a banner, as banners cover the glass. packName: the pack chosen
     * for all apps, tried first, then any other installed pack. choices: icons picked by hand for single apps.
     */
    void pictures(List<App> ordered, int width, int height, boolean glass, String packName, Map<String, String> choices, Listener listener) {
        int token = generation;
        worker.execute(() -> {
            Map<String, IconPack> packs = new HashMap<>();
            List<IconPack> automatic = new ArrayList<>();
            if (glass && !packName.isEmpty()) {
                List<String> names = new ArrayList<>(IconPack.installed(context).keySet());
                names.remove(packName); names.add(0, packName);
                for (String name : names) { IconPack pack = pack(packs, name); if (pack != null) automatic.add(pack); }
            }
            for (App app : ordered) {
                if (token != generation) return;
                String choice = choices.get(app.pkg);
                boolean own = "app".equals(choice);
                int kind = Tile.LOGO;
                Bitmap bitmap = chosen(app.pkg, choice, packs, width, height);
                for (int i = 0; bitmap == null && !own && i < automatic.size(); i++) {
                    int logo = automatic.get(i).resource(app.pkg, app.activity.activityInfo.name);
                    if (logo == 0) logo = automatic.get(i).byName(app.label);
                    if (logo != 0) bitmap = picture(automatic.get(i).res, logo, width, height);
                }
                boolean hasBanner = app.activity.activityInfo.banner != 0 || app.info.banner != 0;
                if (bitmap == null && glass && !own && hasBanner) bitmap = logo(picture(app, true, width, height));
                if (bitmap == null && !glass && hasBanner && (bitmap = picture(app, true, width, height)) != null) kind = Tile.BANNER;
                if (bitmap == null) { bitmap = picture(app, false, height, height); kind = Tile.ICON; }
                Bitmap result = bitmap;
                int shown = kind;
                main.post(() -> {
                    if (token == generation && result != null) listener.picture(app.pkg, result, shown);
                });
            }
        });
    }

    private IconPack pack(Map<String, IconPack> packs, String name) {
        if (!packs.containsKey(name)) packs.put(name, IconPack.load(context, name));
        return packs.get(name);
    }

    /** An icon picked by hand: a picture file, or one from a pack. Null when there is none or it is gone. */
    private Bitmap chosen(String app, String choice, Map<String, IconPack> packs, int width, int height) {
        if (choice == null || choice.equals("app")) return null;
        if (choice.equals("file")) {
            File file = iconFile(context, app);
            Bitmap raw = file.exists() ? BitmapFactory.decodeFile(file.getPath()) : null; // Saved by us at 640x360 or less.
            return raw == null ? null : ImageFiles.fit(raw, width, height);
        }
        int slash = choice.indexOf('/');
        IconPack pack = pack(packs, choice.substring(0, slash));
        int resource = pack == null ? 0 : pack.resource(choice.substring(slash + 1));
        return resource == 0 ? null : picture(pack.res, resource, width, height);
    }

    static File iconFile(Context c, String app) { return new File(new File(c.getFilesDir(), "icons"), app + ".png"); }

    /** A pack picture at the given size, for choosing icons by hand. Slow. */
    static Bitmap preview(IconPack pack, String name, int width, int height) {
        int resource = pack.resource(name);
        return resource == 0 ? null : picture(pack.res, resource, width, height);
    }

    private List<App> query() {
        Map<String, App> found = new HashMap<>();
        collect(found, Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        collect(found, Intent.CATEGORY_LAUNCHER, false);
        return sorted(found.values());
    }

    List<App> sorted(Collection<App> found) {
        List<App> apps = new ArrayList<>(found);
        apps.sort(Comparator.comparing((App a) -> a.label, String.CASE_INSENSITIVE_ORDER).thenComparing(a -> a.pkg));
        return apps;
    }

    private void collect(Map<String, App> found, String category, boolean leanback) {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
        for (ResolveInfo result : pm.queryIntentActivities(intent, 0)) {
            String pkg = result.activityInfo.packageName;
            if (found.containsKey(pkg) || pkg.equals("local.foyer") || pkg.equals(Switch.AMAZON)) continue;
            if (!result.activityInfo.enabled || !result.activityInfo.exported) continue;
            ApplicationInfo info = result.activityInfo.applicationInfo;
            if (!info.enabled) continue;
            found.put(pkg, new App(pkg, info.loadLabel(pm).toString(), leanback, info, result, updated(pkg)));
        }
    }

    private long updated(String pkg) {
        try { return pm.getPackageInfo(pkg, 0).lastUpdateTime; }
        catch (PackageManager.NameNotFoundException e) { return 0; } // Removed while the list was being read.
    }

    /** The banner as a see-through logo, or null. */
    private static Bitmap logo(Bitmap banner) {
        if (banner == null) return null;
        try {
            int w = banner.getWidth(), h = banner.getHeight();
            int[] pixels = new int[w * h];
            banner.getPixels(pixels, 0, w, 0, 0, w, h);
            Logo.Cut cut = Logo.cut(pixels, w, h);
            if (cut == null) return null;
            // Room around the logo, so a small one is not blown up to fill the whole card.
            int boxW = Math.round(Math.max(cut.width / .96f, cut.height / .62f * 16 / 9)), boxH = Math.round(boxW * 9 / 16f);
            Bitmap box = Bitmap.createBitmap(boxW, boxH, Bitmap.Config.ARGB_8888);
            box.setPixels(cut.pixels, cut.top * cut.stride + cut.left, cut.stride, (boxW - cut.width) / 2, (boxH - cut.height) / 2, cut.width, cut.height);
            return box;
        } catch (RuntimeException | OutOfMemoryError e) { return null; }
        finally { banner.recycle(); }
    }

    private Bitmap picture(App app, boolean banner, int width, int height) {
        int resource = banner ? app.activity.activityInfo.banner : app.activity.getIconResource();
        if (banner && resource == 0) resource = app.info.banner;
        if (resource == 0) return null;
        try { return picture(pm.getResourcesForApplication(app.info), resource, width, height); }
        catch (PackageManager.NameNotFoundException e) { return null; }
    }

    private static Bitmap picture(Resources res, int resource, int width, int height) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream in = res.openRawResource(resource)) { BitmapFactory.decodeStream(in, null, options); }
            if (options.outWidth > 0 && options.outHeight > 0) {
                options.inSampleSize = ImageFiles.sample(options.outWidth, options.outHeight, width, height);
                options.inJustDecodeBounds = false;
                options.inScaled = false;
                try (InputStream in = res.openRawResource(resource)) {
                    Bitmap raw = BitmapFactory.decodeStream(in, null, options);
                    return ImageFiles.fit(raw, width, height);
                }
            }
            Drawable drawable = res.getDrawable(resource, null);
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            drawable.setBounds(0, 0, width, height);
            drawable.draw(new Canvas(bitmap));
            return bitmap;
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null; // An app can disappear while its picture is loading; its name remains usable.
        }
    }

    void checkEvent(String pkg, boolean known, Runnable reload) {
        worker.execute(() -> {
            boolean launchable = known;
            try {
                launchable |= pm.getLeanbackLaunchIntentForPackage(pkg) != null || pm.getLaunchIntentForPackage(pkg) != null;
            } catch (RuntimeException e) { Foyer.problem(context, "An app change could not be read."); }
            if (launchable) main.post(reload);
        });
    }

    void cancel() { generation++; }
    void close() { cancel(); worker.shutdown(); }
}
