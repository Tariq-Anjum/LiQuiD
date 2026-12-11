package local.foyer;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

/**
 * Frosted glass over a still picture. The picture is blurred once into a small copy; each pane then shows its own part
 * of it, so glass costs nothing while the screen is idle and works on Android 9, where live blur does not exist.
 * Recipe (tint, sheen, lit edge) from verre and Snipt; the bent rim is our own. Never use it on rows that scroll.
 */
final class Glass extends Drawable {
    /** A wallpaper and what glass needs to know about it. */
    static final class Backdrop {
        private static final int W = 240, H = 135, SPREAD = 5, READABLE = 108, INK = 16;
        Bitmap sharp; // Dropped only when memory runs low; the soft copy stays and is shown until it is back.
        String key = "";
        final Bitmap soft;
        final float tint;
        final float shade;
        final int accent; // The wallpaper's main colour, dark enough for white text, for the Wallpaper colour look.

        /** Slow: call it off the main thread. */
        Backdrop(Bitmap sharp) {
            this.sharp = sharp;
            Bitmap small = sharp;
            while (small.getWidth() > W * 2) {
                Bitmap half = Bitmap.createScaledBitmap(small, small.getWidth() / 2, Math.max(1, small.getHeight() / 2), true);
                if (small != sharp) small.recycle();
                small = half;
            }
            Bitmap exact = Bitmap.createScaledBitmap(small, W, H, true);
            int[] pixels = new int[W * H];
            exact.getPixels(pixels, 0, W, 0, 0, W, H);
            if (small != sharp && small != exact) small.recycle();
            if (exact != sharp) exact.recycle();
            blur(pixels, W, H, SPREAD);
            accent = accent(pixels);
            tint = Math.max(.30f, veil(brightest(pixels, W, H) + 20)); // 20: the sheen on top.
            shade = Math.max(.12f, veil(brightest(pixels, W / 2, H / 3)));
            for (int i = 0; i < pixels.length; i++) pixels[i] = vivid(pixels[i]);
            soft = Bitmap.createBitmap(pixels, W, H, Bitmap.Config.ARGB_8888);
        }

        private static int accent(int[] pixels) {
            float[] hsv = new float[3];
            double x = 0, y = 0, strength = 0;
            for (int p : pixels) {
                android.graphics.Color.colorToHSV(p, hsv);
                float weight = hsv[1] * hsv[2];
                x += Math.cos(Math.toRadians(hsv[0])) * weight; y += Math.sin(Math.toRadians(hsv[0])) * weight; strength += weight;
            }
            float hue = (float) ((Math.toDegrees(Math.atan2(y, x)) + 360) % 360);
            float saturation = (float) Math.min(.65, strength / pixels.length * 1.8);
            return android.graphics.Color.HSVToColor(0xdc, new float[]{hue, saturation, .30f});
        }

        /** How much dark ink brings this brightness down to where near-white text has 4.5:1 contrast. */
        static float veil(int bright) {
            return bright <= READABLE ? 0 : (bright - READABLE) / (float) (bright - INK);
        }

        /** Stronger colour at the same brightness, as through real glass. */
        private static int vivid(int p) {
            int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255, grey = (r * 54 + g * 183 + b * 19) >> 8;
            return 0xff000000 | vivid(r, grey) << 16 | vivid(g, grey) << 8 | vivid(b, grey);
        }
        private static int vivid(int part, int grey) { return Math.max(0, Math.min(255, grey + (part - grey) * 8 / 5)); }

        private static int brightest(int[] pixels, int width, int height) {
            int most = 0;
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int p = pixels[y * W + x];
                most = Math.max(most, ((p >> 16 & 255) * 54 + (p >> 8 & 255) * 183 + (p & 255) * 19) >> 8);
            }
            return most;
        }

        static void blur(int[] pixels, int width, int height, int spread) {
            int[] other = new int[pixels.length];
            for (int pass = 0; pass < 3; pass++) {
                turn(pixels, other, width, height, spread);
                turn(other, pixels, height, width, spread);
            }
        }

        /** Averages along each row and writes it out as a column, so two calls blur both ways. */
        private static void turn(int[] in, int[] out, int width, int height, int spread) {
            int count = spread * 2 + 1;
            for (int y = 0; y < height; y++) {
                int r = 0, g = 0, b = 0;
                for (int x = -spread; x <= spread; x++) {
                    int p = in[y * width + Math.max(0, Math.min(width - 1, x))];
                    r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255;
                }
                for (int x = 0; x < width; x++) {
                    out[x * height + y] = 0xff000000 | r / count << 16 | g / count << 8 | b / count;
                    int add = in[y * width + Math.min(width - 1, x + spread + 1)], cut = in[y * width + Math.max(0, x - spread)];
                    r += (add >> 16 & 255) - (cut >> 16 & 255);
                    g += (add >> 8 & 255) - (cut >> 8 & 255);
                    b += (add & 255) - (cut & 255);
                }
            }
        }
    }

    static Backdrop backdrop;
    /** A video plays underneath: show it through clear tinted glass, as a blurred still would stand out against it. */
    static boolean live;
    /** auto (frosted over pictures, clear over video), frosted, clear, black or colour: chosen in More, Look. */
    static String look = "auto";

    static boolean clear() { return look.equals("clear") || look.equals("auto") && live; }
    private final View view;
    private final float radius;
    private final float unit;
    private final float extra;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF box = new RectF();

    /** extra: more ink for panes that hold a lot of text, less (below 0) for panes that hold only pictures. */
    private Glass(View view, int radius, float extra) {
        this.view = view; this.extra = extra;
        unit = view.getResources().getDisplayMetrics().density; this.radius = radius * unit;
    }

    static void dress(View view, int radius, float extra) {
        view.setBackground(new Glass(view, radius, extra));
        view.setElevation(Panel.dp(view.getContext(), 10));
    }

    /** Least ink under text when nothing is known about what lies behind: 58% gives white text 4.5:1 over white. */
    static final float TEXT_INK = .60f;

    static int ink(float alpha) { return Math.round(Math.min(1, alpha) * 255) << 24 | 0x0b1020; }

    @Override public void draw(Canvas canvas) {
        if (backdrop == null) { fill(canvas, null, ink(.8f), 0); return; }
        // Where the pane rests, without any slide still running.
        float left = 0, top = 0;
        View root = view;
        while (root.getParent() instanceof ViewGroup) {
            left += root.getLeft(); top += root.getTop(); root = (View) root.getParent();
        }
        float w = getBounds().width(), h = getBounds().height();
        if (look.equals("black")) { // Solid black for OLED screens, with only a faint edge.
            fill(canvas, null, 0xf5000000, 0);
            rim(canvas, null, 0x2effffff, 1);
            return;
        }
        if (look.equals("colour")) {
            fill(canvas, null, backdrop.accent, 0);
            fill(canvas, new LinearGradient(0, 0, 0, h, new int[]{0x2effffff, 0x0cffffff, 0x14ffffff}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP), 0xff000000, 0);
            rim(canvas, new LinearGradient(0, 0, w, h, new int[]{0xb3ffffff, 0x30ffffff, 0x24ffffff, 0x80ffffff},
                    new float[]{0, .35f, .65f, 1}, Shader.TileMode.CLAMP), 0xff000000, 1);
            return;
        }
        boolean clear = clear();
        if (clear) { // See-through glass: no tint and no shadow, only a gloss and a bright edge. Menus keep a little shade for their text.
            if (extra > 0) fill(canvas, null, ink(Math.max(TEXT_INK, extra)), 0); // White text keeps 4.5:1 even over a white frame.
            fill(canvas, new LinearGradient(0, 0, 0, h, new int[]{0x26ffffff, 0x00ffffff, 0x0affffff}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP), 0xff000000, 0);
            rim(canvas, new LinearGradient(0, 0, w, h, new int[]{0xd9ffffff, 0x40ffffff, 0x30ffffff, 0xa6ffffff},
                    new float[]{0, .35f, .65f, 1}, Shader.TileMode.CLAMP), 0xff000000, 1);
            return;
        }
        fill(canvas, picture(backdrop.soft, root, left, top, 1), 0xff000000, 0);
        if (backdrop.sharp != null) { // The rim bends in what lies just outside the pane.
            BitmapShader bent = picture(backdrop.sharp, root, left, top, 1.12f);
            rim(canvas, bent, 0x50000000, 9);
            rim(canvas, bent, 0x78000000, 4);
        }
        fill(canvas, null, ink(Math.max(.08f, backdrop.tint + extra)), 0);
        fill(canvas, new LinearGradient(0, 0, 0, h, new int[]{0x2effffff, 0x0cffffff, 0x14ffffff}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP), 0xff000000, 0);
        rim(canvas, new LinearGradient(0, 0, w, h, new int[]{0xb3ffffff, 0x30ffffff, 0x24ffffff, 0x80ffffff},
                new float[]{0, .35f, .65f, 1}, Shader.TileMode.CLAMP), 0xff000000, 1);
    }

    private BitmapShader picture(Bitmap bitmap, View root, float left, float top, float zoom) {
        BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(root.getWidth() / (float) bitmap.getWidth(), root.getHeight() / (float) bitmap.getHeight());
        m.postTranslate(-left, -top);
        m.postScale(1 / zoom, 1 / zoom, getBounds().width() / 2f, getBounds().height() / 2f);
        shader.setLocalMatrix(m);
        return shader;
    }

    private void fill(Canvas canvas, Shader shader, int color, float inset) {
        paint.setStyle(Paint.Style.FILL); paint.setShader(shader); paint.setColor(color);
        box.set(getBounds()); box.inset(inset, inset);
        canvas.drawRoundRect(box, radius - inset, radius - inset, paint);
    }

    private void rim(Canvas canvas, Shader shader, int color, float width) {
        float half = width * unit / 2;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(half * 2); paint.setShader(shader); paint.setColor(color);
        box.set(getBounds()); box.inset(half, half);
        canvas.drawRoundRect(box, radius - half, radius - half, paint);
    }

    @Override public void getOutline(Outline outline) { outline.setRoundRect(getBounds(), radius); outline.setAlpha(clear() && backdrop != null ? 0 : .6f); }
    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
