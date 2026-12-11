package local.foyer;

import android.Manifest;
import android.content.pm.PackageManager;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Home extends Activity implements AppRepo.Listener {
    static boolean focused;
    static boolean leftForApp;
    private static Home shown;
    private enum Screen { HOME, APPS, HIDDEN }
    private static final int SAVE = 2, RESTORE = 3, READ = 5, ICON = 6, COLUMNS = 6;
    private static final int SIDE = 48, TOP = 30, GRID = 6 * Tile.WIDTH; // The outer 5% can be cut off by a TV.
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService disk = Executors.newSingleThreadExecutor();
    private final ExecutorService web = Executors.newSingleThreadExecutor();
    private final Map<String, AppRepo.App> apps = new HashMap<>();
    private final Map<String, Bitmap> pictures = new HashMap<>();
    private final Map<String, Integer> kinds = new HashMap<>();
    private final List<String> current = new ArrayList<>();
    private final List<Tile> tiles = new ArrayList<>();
    private final Map<Screen, String> selected = new EnumMap<>(Screen.class);
    private final Deque<Panel> panels = new ArrayDeque<>();
    private final Runnable reload = this::reload;
    private final List<View> buttons = new ArrayList<>();
    private final List<Runnable> buttonActions = new ArrayList<>();
    private final Runnable clearMessage = () -> this.message.setVisibility(View.GONE);
    private final Runnable fetch = () -> fetchPicture(false);
    private AppRepo repo;
    private Layout layout;
    private LayoutStore store;
    private FrameLayout page;
    private TextView message;
    private Wallpaper wallpaper;
    private Screen screen = Screen.HOME;
    private String moving;
    private int index;
    private int button = -1; // The lit quick button, or -1 while the tiles have the focus.
    private TextView tag;
    private boolean fetching;
    private boolean showFetched;
    private boolean loaded;
    private boolean active;
    private volatile boolean going; // Read by a video download, which stops when Home is left.
    private Live live;
    private TextView weatherLine;
    private String iconApp; // The app a picture is being chosen for.
    private boolean okDown;
    private int photoGeneration;
    private static volatile String shownKey; // Which picture Glass.backdrop holds, so an unchanged one is not read again.
    private final BroadcastReceiver packageEvents = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { packageEvent(intent); }
    };

    // ---- Life cycle

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        // A switch the user has already overtaken must not open us; a restored screen carries an old switch.
        if (state == null && !Guard.accepts(getIntent())) { finish(); return; }
        store = new LayoutStore(getFilesDir()); layout = store.load();
        repo = new AppRepo(this);
        FrameLayout root = new FrameLayout(this);
        live = new Live(this, () -> moving(true), () -> moving(false));
        root.addView(live.view, new FrameLayout.LayoutParams(-1, -1)); // Under the picture, which turns see-through once the video shows.
        wallpaper = new Wallpaper(this); root.addView(wallpaper, new FrameLayout.LayoutParams(-1, -1));
        page = new FrameLayout(this); page.setClipChildren(false);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        message = pill(18); message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setElevation(dp(30)); message.setVisibility(View.GONE);
        root.addView(message, at(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 150)); // Clear of the clock, buttons and dock.
        setContentView(root);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (state != null) selected.put(Screen.HOME, state.getString("selected"));
    }

    @Override protected void onStart() {
        super.onStart(); active = true; going = true; shown = this;
        IntentFilter filter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED); filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package"); registerReceiver(packageEvents, filter);
        reload(); loadWallpaper(); checkUpdate(false);
    }

    @Override protected void onResume() {
        super.onResume(); render();
        if (waiting != null && !updating) { Update.Found found = waiting; waiting = null; if (found.apk.exists()) offer(found); }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!Guard.accepts(intent)) {
            if (!focused) moveTaskToBack(true);
            return;
        }
        setIntent(intent);
        dropMove(); panels.clear(); screen = Screen.HOME; index = 0; button = -1;
        // From an app: back to the tile it was opened from. From our own screen: the first favourite.
        if (!intent.getBooleanExtra("guard", false) || intent.getBooleanExtra("reset_home", false)) selected.clear();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus); focused = hasFocus;
        if (hasFocus) { leftForApp = false; Guard.homeFocused(); Guard.cancelWalk(); }
    }

    /** The helper can start just after the screen does; the "helper is off" line must not stay behind. */
    static void guardStarted() { if (shown != null && shown.panels.isEmpty()) shown.render(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state); state.putString("selected", selected.get(Screen.HOME));
    }

    @Override protected void onStop() {
        focused = false; active = false; going = false; live.play(null); if (shown == this) shown = null; photoGeneration++; okDown = false;
        main.removeCallbacks(reload); main.removeCallbacks(fetch); repo.cancel();
        dropMove(); // The picture stays, so Home comes back sharp at once; onTrimMemory frees it if memory runs low.
        unregisterReceiver(packageEvents);
        super.onStop();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level != TRIM_MEMORY_UI_HIDDEN && level >= TRIM_MEMORY_RUNNING_LOW) wallpaper.release();
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (repo != null) repo.close();
        disk.shutdown(); web.shutdownNow(); super.onDestroy();
    }

    // ---- Apps

    private void packageEvent(Intent intent) {
        Uri data = intent.getData();
        if (data == null || !active) return;
        if (Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction()) && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
        String pkg = data.getSchemeSpecificPart();
        if (pkg.equals(getPackageName()) || pkg.equals(Switch.AMAZON)) return;
        repo.checkEvent(pkg, apps.containsKey(pkg), () -> {
            if (!active) return;
            main.removeCallbacks(reload); main.postDelayed(reload, 350);
        });
    }

    private void reload() { if (active) repo.load(this); }

    @Override public void names(List<AppRepo.App> found) {
        boolean same = loaded && found.size() == apps.size();
        Map<String, AppRepo.App> before = new HashMap<>(apps);
        apps.clear();
        for (AppRepo.App app : found) {
            apps.put(app.pkg, app);
            if (AppRepo.same(before.get(app.pkg), app)) continue;
            same = false; pictures.remove(app.pkg); kinds.remove(app.pkg);
        }
        pictures.keySet().retainAll(apps.keySet());
        loaded = true;
        if (!same) {
            mergeApps();
            if (moving != null && !apps.containsKey(moving)) { dropMove(); say("The app was removed."); }
            if (panels.isEmpty()) render(); // An open menu is redrawn when it closes.
        }
        loadPictures(found);
    }

    private void mergeApps() {
        boolean changed = false;
        for (AppRepo.App app : repo.sorted(apps.values())) changed |= layout.discover(app.pkg, app.startHidden);
        if (!layout.initialized) { layout.firstRun(apps.keySet()); changed = true; }
        if (changed) saveLayout();
    }

    private void loadPictures(List<AppRepo.App> found) {
        if (Foyer.safe(this)) return;
        List<AppRepo.App> missing = new ArrayList<>();
        for (String pkg : layout.favourites)
            if (apps.containsKey(pkg) && !pictures.containsKey(pkg)) missing.add(apps.get(pkg));
        for (AppRepo.App app : found)
            if (!layout.favourites.contains(app.pkg) && !pictures.containsKey(app.pkg)) missing.add(app);
        repo.pictures(missing, dp(Tile.CARD_W * 1.12f), dp(Tile.CARD_H * 1.12f), glass(), layout.pack, new HashMap<>(layout.iconChoice), this); // Sharp when lifted.
    }

    @Override public void picture(String pkg, Bitmap bitmap, int kind) {
        pictures.put(pkg, bitmap); kinds.put(pkg, kind);
        for (Tile tile : tiles) if (tile.pkg.equals(pkg)) tile.picture(bitmap, kind, glass());
    }

    private boolean glass() { return layout.icons.equals("glass"); }

    /** After the icon style or pack changes. */
    private void reloadPictures() {
        repo.cancel(); pictures.clear(); kinds.clear();
        loadPictures(new ArrayList<>(apps.values()));
    }

    @Override public void failed() { problem("The app list could not be read."); }

    private String label(String pkg) {
        AppRepo.App app = apps.get(pkg);
        return layout.names.getOrDefault(pkg, app == null ? pkg : app.label);
    }

    private void openApp(String pkg) {
        Intent intent = getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if (intent == null) intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) { problem("This app is no longer available."); reload(); return; }
        if (layout.favourites.contains(pkg)) selected.put(Screen.HOME, pkg);
        open(intent);
    }

    private boolean open(Intent intent) {
        leftForApp = true;
        try { startActivity(intent); return true; }
        catch (RuntimeException e) { leftForApp = false; problem("That could not be opened on this TV."); return false; }
    }

    // ---- Drawing

    private int dp(float value) { return Panel.dp(this, value); }

    private void render() {
        page.removeAllViews(); tiles.clear(); current.clear(); buttons.clear(); buttonActions.clear(); tag = null;
        Glass.look = layout.look; Tile.ringStyle = layout.ring;
        boolean home = screen == Screen.HOME, menu = !panels.isEmpty();
        wallpaper.frost(!home);
        playLive();
        for (String pkg : home ? layout.favourites : layout.order)
            if (apps.containsKey(pkg) && layout.hidden.contains(pkg) == (screen == Screen.HIDDEN)) current.add(pkg);
        int chosen = current.indexOf(selected.get(screen));
        index = chosen >= 0 ? chosen : Math.max(0, Math.min(index, current.size() - 1)); // A removed tile leaves focus on its neighbour.
        if (home) homeHeader(); else page.addView(Panel.title(this, gridTitle()), at(-2, -2, Gravity.TOP, SIDE - 4, TOP - 6));
        if (!home || !menu) { // A menu over Home has the picture to itself.
            if (home) quickButtons();
            if (!current.isEmpty()) buildTiles(menu); else if (loaded) empty();
        }
        if (menu) {
            page.addView(panels.peek().view(this), at(Panel.WIDTH, -2, Gravity.END | Gravity.CENTER_VERTICAL, 0, 0));
            panels.peek().focus();
        } else if (button >= 0) focusButton(button);
        else if (!current.isEmpty()) focusIndex(index);
    }

    private FrameLayout.LayoutParams at(int width, int height, int gravity, int side, int edge) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width > 0 ? dp(width) : width, height > 0 ? dp(height) : height, gravity);
        boolean right = (gravity & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) == Gravity.END;
        if (right) lp.setMarginEnd(dp(side > 0 ? side : 30)); else lp.setMarginStart(dp(side));
        if ((gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) lp.bottomMargin = dp(edge); else lp.topMargin = dp(edge);
        return lp;
    }

    private TextView pill(int size) {
        TextView pill = Panel.text(this, "", size);
        pill.setTypeface(Typeface.DEFAULT_BOLD); pill.setGravity(Gravity.CENTER); pill.setSingleLine();
        pill.setPadding(dp(16), dp(6), dp(16), dp(7)); pill.setBackground(Panel.box(this, 0xd9101626, 20));
        return pill;
    }

    private void homeHeader() {
        LinearLayout header = new LinearLayout(this); header.setOrientation(LinearLayout.VERTICAL);
        header.addView(clock("EEEE, d MMMM", "EEEE, d MMMM", 19));
        header.addView(clock("h:mm", "HH:mm", 76));
        weatherLine = null;
        if (!Weather.place(this).isEmpty() && !Foyer.safe(this)) {
            weatherLine = Panel.text(this, Weather.shown(this), 22); weatherLine.setTextColor(Wallpaper.TEXT);
            weatherLine.setShadowLayer(dp(8), 0, dp(1), 0x73000000); weatherLine.setPadding(dp(2), dp(6), 0, 0);
            header.addView(weatherLine);
            checkWeather();
        }
        if (!Guard.isRunning()) header.addView(line("The Home button helper is off. Press Up, then More, then Health check."));
        if (Foyer.safe(this)) header.addView(line("Safe mode: names only. Press Up, then More, then Health check."));
        if (moving != null) header.addView(line("Left and Right move it. OK when done."));
        page.addView(header, at(-2, -2, Gravity.TOP, SIDE, TOP));
    }

    private void quickButtons() {
        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(5), dp(5), dp(5), dp(5)); bar.setClipChildren(false); bar.setClipToPadding(false);
        Glass.dress(bar, 26, -.1f);
        if (fireTv()) quickButton(bar, R.drawable.ic_hdr, "Picture: " + modeName(mode()), this::switchPicture); // Walk knows only Amazon's Settings.
        quickButton(bar, R.drawable.ic_picture, "Wallpaper", this::wallpaperPanel);
        quickButton(bar, R.drawable.ic_wifi, "Wi-Fi", () -> open(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        quickButton(bar, R.drawable.ic_settings, "Settings", this::settings);
        quickButton(bar, R.drawable.ic_more, "More", this::morePanel);
        page.addView(bar, at(-2, -2, Gravity.TOP | Gravity.END, SIDE, TOP));
    }

    private void quickButton(LinearLayout bar, int icon, String label, Runnable action) {
        ImageView view = new ImageView(this);
        int space = dp(icon == R.drawable.ic_hdr ? 5 : 10);
        view.setImageResource(icon); view.setPadding(space, space, space, space); view.setContentDescription(label);
        view.setFocusable(true); view.setFocusableInTouchMode(true); view.setDefaultFocusHighlightEnabled(false);
        view.setColorFilter(Wallpaper.TEXT, PorterDuff.Mode.SRC_IN);
        view.setOnFocusChangeListener((ignored, focus) -> {
            view.setBackground(focus ? Panel.box(this, 0xf5ffffff, 21) : null);
            view.setColorFilter(focus ? Wallpaper.DARK : Wallpaper.TEXT, PorterDuff.Mode.SRC_IN);
        });
        view.setOnClickListener(ignored -> action.run());
        buttons.add(view); buttonActions.add(action);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
        if (buttons.size() > 1) lp.setMarginStart(dp(4));
        bar.addView(view, lp);
    }

    private void focusButton(int next) {
        button = next;
        View view = buttons.get(button); view.requestFocus();
        showTag(view, view.getContentDescription(), true);
    }

    /** One small name tag: above the chosen app in the dock, or below the chosen quick button. */
    private void showTag(View owner, CharSequence text, boolean below) {
        if (tag == null) { tag = pill(15); tag.setElevation(dp(24)); tag.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); page.addView(tag, at(-2, -2, Gravity.TOP, 0, 0)); }
        tag.setText(text); tag.setVisibility(View.INVISIBLE);
        TextView mine = tag;
        mine.post(() -> {
            if (mine != tag || !mine.getText().equals(text) || !owner.isAttachedToWindow()) return;
            mine.measure(0, 0);
            float x = owner.getWidth() / 2f, y = 0;
            for (View v = owner; v != page; v = (View) v.getParent()) { x += v.getLeft(); y += v.getTop(); }
            x = Math.max(dp(SIDE), Math.min(page.getWidth() - dp(SIDE) - mine.getMeasuredWidth(), x - mine.getMeasuredWidth() / 2f));
            mine.setTranslationX(x);
            mine.setTranslationY(below ? y + owner.getHeight() + dp(13) : y - mine.getMeasuredHeight() - dp(20));
            mine.setVisibility(View.VISIBLE);
        });
    }

    private TextClock clock(String half, String full, int size) {
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour(half); clock.setFormat24Hour(full);
        clock.setTextSize(size); clock.setTextColor(Wallpaper.TEXT); clock.setIncludeFontPadding(false);
        clock.setTypeface(Typeface.create(size > 20 ? "sans-serif" : "sans-serif-medium", Typeface.NORMAL));
        clock.setShadowLayer(dp(8), 0, dp(1), 0x73000000);
        return clock;
    }

    private TextView line(String value) {
        TextView line = Panel.text(this, value, 18); line.setPadding(0, dp(10), 0, 0); line.setShadowLayer(dp(6), 0, dp(1), 0xa6000000);
        return line;
    }

    private String gridTitle() {
        if (moving != null) return "Move with the arrows. OK when done.";
        return screen == Screen.HIDDEN ? "Hidden apps" : "All apps";
    }

    private void empty() {
        TextView empty = Panel.text(this, screen == Screen.HOME ? "Press Down to add apps"
                : screen == Screen.HIDDEN ? "No hidden apps" : "No apps found", 20);
        page.addView(empty, screen == Screen.HOME ? at(-2, -2, Gravity.BOTTOM, SIDE, 72) : at(-2, -2, Gravity.TOP, SIDE + 8, 90));
    }

    private void buildTiles(boolean behindMenu) {
        boolean home = screen == Screen.HOME;
        GridLayout grid = new GridLayout(this); grid.setColumnCount(COLUMNS);
        grid.setClipChildren(false); grid.setClipToPadding(false);
        for (int i = 0; i < current.size(); i++) {
            String pkg = current.get(i);
            Tile tile = new Tile(this, pkg, label(pkg), home); tiles.add(tile);
            if (pictures.containsKey(pkg) && !Foyer.safe(this)) tile.picture(pictures.get(pkg), kinds.getOrDefault(pkg, Tile.ICON), glass());
            tile.moving(pkg.equals(moving));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(i / COLUMNS), GridLayout.spec(i % COLUMNS));
            lp.width = dp(Tile.WIDTH); lp.height = dp(home ? Tile.DOCK_HEIGHT : Tile.HEIGHT);
            grid.addView(tile, lp);
            tile.setOnClickListener(view -> openApp(pkg)); // Screen readers and mice; the remote goes through center().
        }
        if (home) {
            grid.setPadding(dp(10), dp(10), dp(10), dp(10));
            Glass.dress(grid, 29, -.22f); // 14 for the cards, 15 for the space around them.
            page.addView(grid, at(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, TOP));
            return;
        }
        grid.setPadding(dp(12), 0, dp(12), dp(14)); // Room for a lifted tile and its border at the sides; its name is a little lower.
        ScrollView scroll = new ScrollView(this); scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false); scroll.setFocusable(false);
        int side = Math.max(0, (getResources().getDisplayMetrics().widthPixels - dp(GRID)) / 2 - dp(12));
        scroll.setPadding(side, dp(8), side, dp(24)); scroll.setClipChildren(true); scroll.setVerticalFadingEdgeEnabled(true); scroll.setFadingEdgeLength(dp(18));
        scroll.addView(grid, new ViewGroup.LayoutParams(-2, -2));
        if (behindMenu) {
            scroll.setAlpha(.35f); scroll.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            scroll.post(() -> { if (index < tiles.size() && tiles.get(index).isAttachedToWindow()) reveal(tiles.get(index)); });
        }
        page.addView(scroll, at(-1, -1, Gravity.TOP, 0, 62));
    }

    private void focusIndex(int next) {
        index = next; selected.put(screen, current.get(index));
        Tile tile = tiles.get(index); tile.requestFocus();
        if (screen == Screen.HOME) showTag(tile, tile.getContentDescription(), false);
        else tile.post(() -> { if (tile.isAttachedToWindow()) reveal(tile); });
    }

    private void reveal(Tile tile) {
        tile.requestRectangleOnScreen(new Rect(0, -dp(8), dp(Tile.WIDTH), dp(Tile.HEIGHT + 24)), false); // Names stay clear of a TV's cut-off edge.
    }

    // ---- Remote keys

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (!panels.isEmpty() && panels.peek().hasField()) return super.dispatchKeyEvent(event);
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) return center(event);
        if (event.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event);
        switch (key) {
            case KeyEvent.KEYCODE_MENU: if (panels.isEmpty() && moving == null && button < 0) appMenu(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: arrow(-1, 0); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: arrow(1, 0); return true;
            case KeyEvent.KEYCODE_DPAD_UP: arrow(0, -1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: arrow(0, 1); return true;
            default: return super.dispatchKeyEvent(event);
        }
    }

    /** Acts on release, and only if the press began here: an app closing on OK must not open a tile. */
    private boolean center(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() == 0) okDown = true;
            else if (event.isLongPress()) heldOk();
            return true;
        }
        boolean press = okDown && !event.isCanceled();
        okDown = false;
        if (!press) return true;
        if (!panels.isEmpty()) panels.peek().click();
        else if (button >= 0) buttonActions.get(button).run();
        else if (moving != null) { dropMove(); render(); }
        else if (!current.isEmpty()) openApp(current.get(index));
        return true;
    }

    private void heldOk() {
        if (!okDown || moving != null || button >= 0 || !panels.isEmpty()) return;
        okDown = false; appMenu();
    }

    private void arrow(int dx, int dy) {
        if (!panels.isEmpty()) { panels.peek().move(dy); return; }
        if (button >= 0) {
            if (dy > 0) { button = -1; if (current.isEmpty()) show(Screen.APPS); else focusIndex(index); }
            else if (dx != 0) focusButton(Math.max(0, Math.min(buttons.size() - 1, button + dx)));
            return;
        }
        if (moving == null && dy != 0 && screen == Screen.HOME) {
            if (dy > 0) show(Screen.APPS); else focusButton(0);
            return;
        }
        if (moving == null && dy < 0 && index < COLUMNS) { show(Screen.HOME); return; }
        if (current.isEmpty()) return;
        int next = Layout.navigate(index, current.size(), COLUMNS, dx, screen == Screen.HOME ? 0 : dy);
        if (next == index) return;
        if (moving == null) { focusIndex(next); return; }
        Layout.move(screen == Screen.HOME ? layout.favourites : layout.order, current, index, next);
        render();
    }

    private void show(Screen next) { screen = next; index = 0; button = -1; render(); }

    @Override public void onBackPressed() {
        if (!panels.isEmpty()) close();
        else if (moving != null) { dropMove(); render(); }
        else {
            if (screen == Screen.HOME) selected.remove(Screen.HOME);
            show(Screen.HOME);
        }
    }

    private void dropMove() { if (moving != null) { moving = null; saveLayout(); } }

    // ---- Menus

    private void open(Panel panel) {
        panels.push(panel); render();
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        View sheet = page.getChildAt(page.getChildCount() - 1);
        sheet.setTranslationX(dp(36)); sheet.setAlpha(0);
        sheet.animate().translationX(0).alpha(1).setDuration(180);
    }
    private void close() { panels.poll(); render(); }
    private void closeAll() { panels.clear(); render(); }

    private void appMenu() {
        if (current.isEmpty()) return;
        String pkg = current.get(index);
        boolean hidden = layout.hidden.contains(pkg);
        Panel menu = new Panel(label(pkg), null);
        if (!hidden) menu.row("Move", () -> { moving = pkg; closeAll(); });
        menu.row("Rename", () -> rename(pkg));
        menu.row("Change icon", () -> iconFor(pkg));
        if (layout.favourites.contains(pkg)) menu.row("Remove from favourites", () -> { layout.favourites.remove(pkg); changed(); });
        else menu.row("Add to favourites", () -> addFavourite(pkg));
        menu.row(hidden ? "Show" : "Hide", () -> {
            if (hidden) layout.hidden.remove(pkg); else layout.hide(pkg);
            changed();
        });
        menu.row("App info", () -> { panels.clear(); open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))); }); // The app may be gone on return.
        open(menu);
    }

    private void changed() { saveLayout(); closeAll(); }

    private void addFavourite(String pkg) {
        if (layout.favourite(pkg, apps.keySet())) { changed(); say("Added to favourites."); }
        else say("All 6 favourite places are used. Remove one first.");
    }

    private void rename(String pkg) {
        Panel panel = new Panel("Rename " + label(pkg), "Leave it empty to get the original name back.").field(label(pkg));
        open(panel.row("Save", () -> {
            Layout candidate = layout.copy(); candidate.rename(pkg, panel.typed().trim());
            try { LayoutStore.encode(candidate); }
            catch (IOException e) { say("That name cannot be used."); return; }
            layout = candidate; changed();
        }).row("Cancel", this::close));
    }

    private void morePanel() {
        Panel more = new Panel("More", null)
                .row("Display and sound", () -> walk(Walk.displayAndSound()))
                .row("Look", this::lookPanel)
                .row("App icons", this::iconPanel)
                .row("Weather", this::weatherPanel)
                .row("Hidden apps", () -> { panels.clear(); show(Screen.HIDDEN); })
                .row("Backup", this::backupPanel)
                .row("Add-ons", this::addOnsPanel)
                .row("Health check", this::healthPanel)
                .row("Updates", () -> checkUpdate(true));
        // The installer switches Android TV's home screen off; then there is nothing to open.
        if (fireTv() || enabled(Switch.GOOGLE)) more.row(stockName(), () -> open(new Panel(stockName(),
                "This opens the TV's own home screen. To come back, open any app there and press Home.")
                .row("Open it", this::fireHome).row("Cancel", this::close)));
        open(more);
    }

    private boolean fireTv() { return installed(Switch.AMAZON); }
    private String stockName() { return fireTv() ? "Fire TV Home" : "Android TV Home"; }

    /** Amazon's current HDR choice: adaptive, forced or forcedsdr, or empty on a device without it. */
    private static String mode() {
        try {
            return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class)
                    .invoke(null, "persist.sys.hdmi.hdr.enable");
        } catch (ReflectiveOperationException e) { return ""; }
    }
    private static String modeName(String mode) {
        return mode.equals("forcedsdr") ? "SDR" : mode.equals("forced") ? "always HDR" : mode.equals("adaptive") ? "automatic HDR" : "HDR or SDR";
    }

    /** The Cube offers two choices, Adaptive and Always HDR, so one press goes to the other. Amazon then asks to Confirm. */
    private void switchPicture() { walk(Walk.picture(mode().equals("forced") ? "Adaptive" : "Always HDR")); }

    private static String tick(String label, boolean on) { return on ? label + "  \u2713" : label; }

    private void walk(Walk path) {
        panels.clear(); render();
        if (settings() && !Guard.walk(path)) say("The Home button helper is off, so please choose it yourself.");
    }

    /** Amazon's main Settings page is the one it lets other apps open. */
    private boolean settings() {
        Intent amazon = new Intent("amazon.intent.action.MAINSETTINGS").setComponent(new ComponentName(
                Switch.AMAZON, "com.amazon.tv.launcher.ui.MainSettingsActivity"));
        boolean there = getPackageManager().resolveActivity(amazon, 0) != null;
        return open(there ? amazon : new Intent(Settings.ACTION_SETTINGS));
    }

    private void fireHome() {
        Guard.pauseForAmazon();
        String stock = fireTv() ? Switch.AMAZON : Switch.GOOGLE;
        if (!open(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(stock))) Guard.homeFocused();
    }

    private boolean updating;
    private static Update.Found waiting; // Found while Home was away; offered when Home is back.

    /** After each start, and when asked in More: a newer LiQuiD from GitHub is fetched and checked, then offered. */
    private void checkUpdate(boolean asked) {
        if (updating || !(asked || Update.due(System.currentTimeMillis()))) return;
        updating = true;
        if (asked) say("Looking for a newer LiQuiD\u2026");
        web.execute(() -> {
            Update.Found found = null;
            boolean failed = false;
            try { found = Update.check(this); }
            catch (IOException | RuntimeException e) { failed = true; }
            Update.Found result = found;
            boolean bad = failed;
            main.post(() -> {
                updating = false;
                if (result != null && active) offer(result);
                else if (result != null) waiting = result;
                else if (asked && active) say(bad ? "GitHub could not be reached. Check the internet connection."
                        : "LiQuiD " + Update.version(this) + " is the newest version.");
            });
        });
    }

    private void offer(Update.Found found) {
        String note = (found.notes.isEmpty() ? "" : found.notes + "\n\n") + "Your layout stays. The TV asks once more before it installs.";
        open(new Panel("LiQuiD " + found.version + " is ready", note)
                .row("Install now", () -> {
                    closeAll(); say("Installing\u2026");
                    disk.execute(() -> {
                        try { Update.install(this, found.apk); }
                        catch (IOException | RuntimeException e) { main.post(() -> problem("The update could not start. Try again from More \u2192 Updates.")); }
                    });
                })
                .row("Later", this::close));
    }

    private void checkWeather() {
        if (!active || !Weather.due(this)) return;
        web.execute(() -> {
            try { Weather.refresh(this); }
            catch (IOException | RuntimeException e) { return; } // Tried again in ten minutes; the old reading stays a while.
            main.post(() -> { if (weatherLine != null) weatherLine.setText(Weather.shown(this)); });
        });
    }

    private void weatherPanel() {
        String place = Weather.place(this);
        Panel panel = new Panel("Weather", (place.isEmpty() ? "" : "Now: " + place + ". ")
                + "Type your city, then choose Search. Weather data by Open-Meteo.com.").field("");
        panel.row("Search", () -> {
            String name = panel.typed().trim();
            if (name.length() < 2 || name.length() > 80) { say("Type the name of your city."); return; }
            say("Searching\u2026");
            web.execute(() -> {
                List<String[]> found;
                try { found = Weather.search(name); }
                catch (IOException | RuntimeException e) { found = null; }
                List<String[]> result = found;
                main.post(() -> places(result));
            });
        });
        if (!place.isEmpty()) panel.row("Turn weather off", () -> { Weather.off(this); changed(); });
        open(panel.row("Cancel", this::close));
    }

    private void places(List<String[]> found) {
        if (isDestroyed()) return;
        clearMessage.run();
        if (found == null) { say("The weather service could not be reached. Check the internet connection."); return; }
        if (found.isEmpty()) { say("No place with that name was found."); return; }
        Panel panel = new Panel("Choose your place", null);
        for (String[] p : found) panel.row(p[0], () -> { Weather.choose(this, p); closeAll(); });
        open(panel.row("Cancel", this::close));
    }

    private String wantedKind; // "photo" or "video" while the TV asks for permission.

    /** My photo and My video read the TV's own folders, which needs permission, asked for once. */
    private void mine(String kind) {
        if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) { wallpaper(kind); return; }
        wantedKind = kind;
        requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, READ);
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        if (request != READ || wantedKind == null) return;
        if (results.length == 1 && results[0] == PackageManager.PERMISSION_GRANTED) wallpaper(wantedKind);
        else say("LiQuiD needs to see the TV's photos and videos to show them.");
    }

    private void iconFor(String pkg) {
        String choice = layout.iconChoice.get(pkg);
        Panel panel = new Panel("Icon for " + label(pkg), null);
        panel.row(tick("Automatic", choice == null), () -> chooseIcon(pkg, null));
        panel.row(tick("The app's own icon", "app".equals(choice)), () -> chooseIcon(pkg, "app"));
        panel.row(tick("A picture on the TV\u2026", "file".equals(choice)), () -> {
            iconApp = pkg; pick(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), ICON);
        });
        IconPack.installed(this).forEach((pack, name) -> panel.row("Find in " + name + "\u2026", () -> findIcon(pkg, pack, name)));
        open(panel);
    }

    private void findIcon(String pkg, String pack, String packName) {
        Panel panel = new Panel(packName, "Type part of a name, then choose Search.").field(label(pkg));
        panel.row("Search", () -> {
            String words = panel.typed().trim();
            say("Searching\u2026");
            int w = dp(64), h = dp(36);
            disk.execute(() -> {
                IconPack loaded = IconPack.load(this, pack);
                List<String> found = loaded == null ? new ArrayList<>() : loaded.search(words, 7);
                List<Bitmap> previews = new ArrayList<>();
                for (String name : found) previews.add(AppRepo.preview(loaded, name, w, h));
                main.post(() -> iconResults(pkg, pack, packName, found, previews));
            });
        });
        open(panel.row("Cancel", this::close));
    }

    private void iconResults(String pkg, String pack, String packName, List<String> found, List<Bitmap> previews) {
        if (isDestroyed()) return;
        clearMessage.run();
        if (found.isEmpty()) { say("Nothing has that name. Try fewer letters."); return; }
        Panel panel = new Panel(packName, null);
        for (int i = 0; i < found.size(); i++) {
            String name = found.get(i);
            panel.row(name.replace('_', ' '), previews.get(i), () -> chooseIcon(pkg, pack + "/" + name));
        }
        open(panel.row("Cancel", this::close));
    }

    private void chooseIcon(String pkg, String choice) {
        if (choice == null) layout.iconChoice.remove(pkg); else layout.iconChoice.put(pkg, choice);
        pictures.remove(pkg); kinds.remove(pkg);
        changed();
        if (apps.containsKey(pkg)) loadPictures(new ArrayList<>(apps.values()));
    }

    private void lookPanel() {
        String[][] looks = {{"auto", "Automatic"}, {"frosted", "Frosted"}, {"clear", "Clear"}, {"black", "Black"}, {"colour", "Wallpaper colour"}};
        Panel panel = new Panel("Look", "Glass for the bars, tiles and menus, and the border around the chosen app.");
        for (String[] look : looks) panel.row(tick(look[1], layout.look.equals(look[0])), () -> { layout.look = look[0]; changed(); });
        String[][] rings = {{"white", "Border: white"}, {"logo", "Border: app colour"}, {"wallpaper", "Border: wallpaper colour"}};
        for (String[] ring : rings) panel.row(tick(ring[1], layout.ring.equals(ring[0])), () -> { layout.ring = ring[0]; changed(); });
        open(panel);
    }

    private void iconPanel() {
        Map<String, String> packs = IconPack.installed(this);
        boolean glass = glass(), none = !packs.containsKey(layout.pack);
        Panel panel = new Panel("App icons", glass && packs.isEmpty()
                ? "For matching logos, get the free Projectivy Icon Pack. LiQuiD fetches it from its maker's GitHub page." : null);
        panel.row(tick("Glass", glass), () -> icons("glass", layout.pack));
        panel.row(tick("App banners", !glass), () -> icons("banners", layout.pack));
        if (glass && !packs.isEmpty()) {
            panel.row(tick("No icon pack", none), () -> icons("glass", ""));
            packs.forEach((pkg, name) -> panel.row(tick(name, pkg.equals(layout.pack)), () -> icons("glass", pkg)));
        }
        if (!packs.containsKey(Update.AddOn.ICONS.pkg)) panel.row("Get Projectivy Icon Pack", () -> getAddOn(Update.AddOn.ICONS));
        open(panel);
    }

    private void addOnsPanel() {
        Panel panel = new Panel("Add-ons", "Free apps that work well with LiQuiD. LiQuiD fetches them from their makers' GitHub pages, checks them, then the TV asks you.");
        for (Update.AddOn addOn : Update.AddOn.values()) {
            boolean there = installed(addOn.pkg);
            panel.row(there ? addOn.label + "  \u2713" : "Get " + addOn.label, there ? this::close : () -> getAddOn(addOn));
        }
        open(panel.row("Back", this::close));
    }

    private boolean enabled(String pkg) {
        try { return getPackageManager().getApplicationInfo(pkg, 0).enabled; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { return false; }
    }

    private boolean installed(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { return false; }
    }

    private void getAddOn(Update.AddOn addOn) {
        closeAll(); say("Getting " + addOn.label + "\u2026 " + addOn.size + ".");
        web.execute(() -> {
            try {
                Update.install(this, Update.addOn(this, addOn), addOn.pkg);
                main.post(clearMessage);
            } catch (IOException | RuntimeException e) {
                main.post(() -> problem(addOn.label + " could not be fetched. Check the internet connection."));
            }
        });
    }

    private void icons(String style, String pack) { layout.icons = style; layout.pack = pack; reloadPictures(); changed(); }

    private void wallpaperPanel() {
        Panel panel = new Panel("Wallpaper", null);
        String[][] kinds = {{"nature", "Nature"}, {"space", "Space"}, {"city", "Cities"}, {"kids", "Kids"}, {"aurora", "Aurora"}, {"black", "Black"}};
        for (String[] kind : kinds) panel.row(tick(kind[1], layout.wallpaper.equals(kind[0])), () -> wallpaper(kind[0]));
        panel.row(tick("Aerial videos", layout.wallpaper.equals("aerial")), () -> {
            wallpaper("aerial");
            if (!Aerial.current(this).exists()) say("The first video is on its way. It is about 170 MB, so it can take a few minutes.");
        });
        panel.row(tick("My photo", layout.wallpaper.equals("photo")), () -> mine("photo"));
        panel.row(tick("My video", layout.wallpaper.equals("video")), () -> mine("video"));
        boolean aerial = layout.wallpaper.equals("aerial");
        if (aerial || Arrays.asList("kids", "photo", "video").contains(layout.wallpaper) || Feed.KINDS.contains(layout.wallpaper))
            panel.row(aerial ? "Next video" : "Next picture", () -> { closeAll(); nextPicture(); }).row("Change: " + timeName(layout.every), this::timePanel);
        open(panel);
    }

    private static String timeName(int every) {
        return every == 0 ? "after a restart" : every == 20 ? "every 20 minutes" : every == 60 ? "every hour" : "every day";
    }

    private void timePanel() {
        Panel panel = new Panel("Change the picture", "It changes when you come back to Home, never while you watch something.");
        for (int every : Layout.TIMES) panel.row(tick(timeName(every), layout.every == every), () -> { layout.every = every; changed(); });
        open(panel);
    }

    private void wallpaper(String kind) { layout.wallpaper = kind; screen = Screen.HOME; button = -1; changed(); loadWallpaper(); }

    private void backupPanel() {
        open(new Panel("Backup", "Keeps your favourites, names, order, hidden apps and wallpaper choice. Your own photo and video are not included.")
                .row("Save", () -> pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream")
                        .putExtra(Intent.EXTRA_TITLE, "liquid.properties"), SAVE))
                .row("Restore", () -> pick(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), RESTORE)));
    }

    private void healthPanel() {
        Panel panel = new Panel("Health check", Health.report(this, store.state()));
        if (Foyer.safe(this)) panel.row("Leave safe mode", () -> { Foyer.leaveSafe(this); loadWallpaper(); closeAll(); reload(); });
        open(panel.row("Open Settings", this::settings).row("Back", this::close));
    }

    // ---- Files

    private void loadWallpaper() { loadWallpaper(false); }

    private void loadWallpaper(boolean turn) {
        int generation = ++photoGeneration;
        String kind = Foyer.safe(this) ? "black" : layout.wallpaper;
        int every = layout.every;
        disk.execute(() -> {
            Glass.Backdrop made = null;
            try { made = backdrop(kind, every, turn); }
            catch (OutOfMemoryError e) { Foyer.problem(this, "There was no memory left for the wallpaper."); }
            Glass.Backdrop result = made;
            main.post(() -> {
                if (!active || generation != photoGeneration) { if (result != null) result.sharp.recycle(); return; }
                if (result != null) { wallpaper.release(); Glass.backdrop = result; shownKey = result.key; redraw(page); wallpaper.invalidate(); }
                playLive();
                main.removeCallbacks(fetch); main.postDelayed(fetch, 2500); // Opening Home comes first.
            });
        });
    }

    /** Runs off the main thread. Null when the picture on screen is already the right one. */
    private Glass.Backdrop backdrop(String kind, int every, boolean turn) {
        File source = null;
        if (Feed.KINDS.contains(kind)) {
            try { Feed.turn(this, kind, every, turn); }
            catch (IOException e) { Foyer.problem(this, "The next wallpaper could not be put in place."); }
            source = Feed.current(this, kind); // Saved by us at 1920x1080 or less.
        } else if (kind.equals("aerial")) {
            try { Aerial.turn(this, every, turn); }
            catch (IOException e) { Foyer.problem(this, "The next video could not be put in place."); }
            source = Aerial.still(this);
        } else if (kind.equals("video")) {
            boolean any = true;
            try { any = Video.turn(this, every, turn); }
            catch (IOException | RuntimeException e) { Foyer.problem(this, "A video could not be opened, so another one is shown next time."); }
            if (!any) main.post(() -> say("No videos found in Download, Movies or the camera folder."));
            source = Video.mineStill(this);
        } else if (kind.equals("photo")) {
            boolean any = true;
            try { any = Album.turn(this, every, turn); }
            catch (IOException | RuntimeException e) { Foyer.problem(this, "A photo could not be opened, so another one is shown next time."); }
            if (!any) main.post(() -> say("No photos found. Send some to the TV with LocalSend; Download and Pictures are read."));
            source = Album.current(this);
        }
        int scene = kind.equals("kids") ? Kids.scene(this, every, turn) : 0;
        String key = kind + ":" + (source == null ? scene : source.lastModified());
        Glass.Backdrop now = Glass.backdrop;
        if (key.equals(shownKey) && now != null && now.sharp != null) return null;
        Bitmap picture = source == null ? null : BitmapFactory.decodeFile(source.getPath());
        if (picture == null && kind.equals("kids")) picture = Kids.draw(scene);
        Glass.Backdrop made = new Glass.Backdrop(picture != null ? picture : Wallpaper.drawn(kind));
        made.key = key;
        return made;
    }

    private void moving(boolean on) {
        if (Glass.live == on) return;
        Glass.live = on; wallpaper.live(on); redraw(page);
    }

    private static void redraw(View view) {
        if (view.getBackground() instanceof Glass) { view.invalidate(); view.invalidateOutline(); }
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) redraw(((ViewGroup) view).getChildAt(i));
    }

    /** Moving wallpapers play only on the home screen itself, and never in safe mode. */
    private void playLive() {
        String kind = layout.wallpaper;
        File file = kind.equals("aerial") ? Aerial.current(this) : kind.equals("video") ? Video.mine(this) : null;
        live.play(active && screen == Screen.HOME && !Foyer.safe(this) ? file : null);
    }

    private void nextPicture() {
        if (Arrays.asList("kids", "photo", "video").contains(layout.wallpaper)) { loadWallpaper(true); return; } // Already on the TV.
        say(layout.wallpaper.equals("aerial") ? "Getting the next video\u2026 This can take a few minutes." : "Getting the next picture\u2026");
        fetchPicture(true);
    }

    /** Keeps one picture waiting; show: the user asked for it now. */
    private void fetchPicture(boolean show) {
        String kind = layout.wallpaper;
        boolean aerial = kind.equals("aerial");
        if (!active || Foyer.safe(this) || !(aerial || Feed.KINDS.contains(kind))) return;
        showFetched |= show;
        if (fetching) return;
        fetching = true;
        web.execute(() -> {
            boolean first = !(aerial ? Aerial.current(this) : Feed.current(this, kind)).exists(), ready = true;
            try {
                if (aerial) { if (Aerial.wanted(this, show)) Aerial.fetch(this, () -> going); }
                else if (Feed.wanted(this, kind, show)) Feed.fetch(this, kind);
            }
            catch (IOException | RuntimeException | OutOfMemoryError e) { ready = false; }
            boolean good = ready;
            main.post(() -> {
                fetching = false;
                boolean asked = showFetched; showFetched = false;
                if (!active || !kind.equals(layout.wallpaper)) { if (active) main.post(fetch); return; }
                if (good && (asked || first)) { if (asked) main.post(clearMessage); loadWallpaper(asked); }
                else if (!good && asked) say("No " + (aerial ? "video" : "picture") + " could be fetched. Check the internet connection.");
            });
        });
    }

    private void pick(Intent intent, int code) {
        leftForApp = true;
        try { startActivityForResult(intent.addCategory(Intent.CATEGORY_OPENABLE), code); }
        catch (RuntimeException e) { leftForApp = false; problem("This TV has no file picker."); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) { problem("That file could not be opened safely."); return; }
        Layout snapshot = layout.copy();
        disk.execute(() -> {
            Runnable done;
            try { done = transfer(request, uri, snapshot); }
            catch (IOException | RuntimeException | OutOfMemoryError e) {
                done = () -> problem("That file could not be used. Nothing was changed.");
            }
            main.post(done);
        });
    }

    /** Runs off the main thread; returns what to do on it afterwards. */
    private Runnable transfer(int request, Uri uri, Layout snapshot) throws IOException {
        if (request == ICON && iconApp != null) {
            String app = iconApp;
            ImageFiles.importIcon(this, uri, AppRepo.iconFile(this, app));
            return () -> { if (!isDestroyed()) chooseIcon(app, "file"); };
        }
        if (request == SAVE) {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("File could not open");
                out.write(LayoutStore.encode(snapshot));
            }
            return () -> { closeAll(); say("Backup saved."); };
        }
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            Layout candidate = LayoutStore.decode(in);
            Panel ask = new Panel("Restore this backup?", "It replaces your favourites, names, order, hidden apps and wallpaper choice.")
                    .row("Restore", () -> restore(candidate)).row("Cancel", this::close);
            return () -> { if (active) open(ask); }; // Not if the user has moved on meanwhile.
        }
    }

    private void restore(Layout candidate) {
        layout = candidate; selected.clear(); screen = Screen.HOME;
        mergeApps(); reloadPictures(); loadWallpaper(); changed(); say("Backup restored.");
    }

    private void saveLayout() {
        Layout snapshot = layout.copy();
        disk.execute(() -> {
            try { store.save(snapshot); }
            catch (IOException | RuntimeException e) { main.post(() -> problem("Your changes could not be saved.")); }
        });
    }

    private void say(String text) {
        message.setText(text); message.setVisibility(View.VISIBLE);
        main.removeCallbacks(clearMessage); main.postDelayed(clearMessage, 4000);
    }
    private void problem(String text) { Foyer.problem(this, text); say(text); }
}
