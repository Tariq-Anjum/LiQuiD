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
        void picture(String pkg, Bitmap bitmap, boolean banner);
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

    void pictures(List<App> ordered, int width, int height, Listener listener) {
        int token = generation;
        worker.execute(() -> {
            for (App app : ordered) {
                if (token != generation) return;
                boolean banner = app.activity.activityInfo.banner != 0 || app.info.banner != 0;
                Bitmap bitmap = banner ? picture(app, true, width, height) : null;
                boolean usedBanner = banner && bitmap != null;
                if (bitmap == null) bitmap = picture(app, false, height, height);
                Bitmap result = bitmap;
                main.post(() -> {
                    if (token == generation && result != null) listener.picture(app.pkg, result, usedBanner);
                });
            }
        });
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

    private Bitmap picture(App app, boolean banner, int width, int height) {
        int resource = banner ? app.activity.activityInfo.banner : app.activity.getIconResource();
        if (banner && resource == 0) resource = app.info.banner;
        if (resource == 0) return null;
        try {
            Resources res = pm.getResourcesForApplication(app.info);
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
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException | OutOfMemoryError e) {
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
