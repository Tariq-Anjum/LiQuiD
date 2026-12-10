package local.foyer;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import java.util.Random;

/**
 * Bright cartoon wallpapers for children, drawn here so nothing unsuitable can ever arrive from the internet.
 * The middle band stays the busiest: the clock sits top left, the buttons top right, the apps at the bottom.
 */
final class Kids {
    static final int SCENES = 4;
    private static final int W = 1920, H = 1080;
    private Kids() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("kids", Context.MODE_PRIVATE); }

    /** The scene to show, moving on to the next one when it is time. */
    static int scene(Context c, int every, boolean force) {
        SharedPreferences p = prefs(c);
        int scene = p.getInt("scene", 0);
        long now = System.currentTimeMillis();
        if (force || Feed.due(p.getLong("changed", 0), now, SystemClock.elapsedRealtime(), every)) {
            scene = (scene + 1) % SCENES;
            p.edit().putInt("scene", scene).putLong("changed", now).apply();
        }
        return scene;
    }

    static Bitmap draw(int scene) {
        Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Random random = new Random(7 + scene); // The same stars and bubbles each time.
        if (scene == 0) planets(c, random);
        else if (scene == 1) balloons(c);
        else if (scene == 2) sea(c, random);
        else rocket(c, random);
        return bitmap;
    }

    private static Paint fill(int color) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); return p; }

    private static void sky(Canvas c, int top, int bottom) {
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, H, top, bottom, Shader.TileMode.CLAMP));
        c.drawPaint(p);
    }

    private static void stars(Canvas c, Random random, int count) {
        Paint p = fill(0xffffffff);
        for (int i = 0; i < count; i++) {
            p.setAlpha(110 + random.nextInt(145));
            c.drawCircle(random.nextInt(W), random.nextInt(H), 1.5f + random.nextFloat() * 2.5f, p);
        }
    }

    private static void glow(Canvas c, float x, float y, float r, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(x, y, r, color, color & 0xffffff, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }

    /** A planet with a soft shadow on one side, so it looks round. */
    private static void ball(Canvas c, float x, float y, float r, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(x - r * .4f, y - r * .4f, r * 1.6f, new int[]{lighter(color), color, darker(color)},
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }
    private static int lighter(int c) { return mix(c, 0xffffffff, .45f); }
    private static int darker(int c) { return mix(c, 0xff000000, .55f); }
    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xff000000 | r << 16 | g << 8 | bl;
    }

    private static void label(Canvas c, String text, float x, float y) {
        Paint p = fill(0xffffffff);
        p.setTextSize(30); p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); p.setTextAlign(Paint.Align.CENTER);
        p.setShadowLayer(6, 0, 2, 0xaa000000);
        c.drawText(text, x, y, p);
    }

    /** The eight planets in order, each named: a small lesson every time Home opens. */
    private static void planets(Canvas c, Random random) {
        sky(c, 0xff0b1a4a, 0xff1d0f45);
        stars(c, random, 260);
        glow(c, 40, 540, 520, 0x88ffb300);
        ball(c, 40, 540, 230, 0xffffc107);
        String[] names = {"Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune"};
        int[] colors = {0xffb0a59a, 0xffe8b04b, 0xff2e86de, 0xffe0533a, 0xffd99a5b, 0xffe9c46a, 0xff7fdbda, 0xff3f6fd8};
        float[] sizes = {16, 30, 32, 22, 78, 64, 44, 42};
        float[] xs = {360, 465, 590, 705, 870, 1105, 1320, 1500};
        for (int i = 0; i < 8; i++) {
            float x = xs[i], y = 520 - (float) Math.sin(i / 7.0 * Math.PI) * 60, r = sizes[i];
            if (i == 5) ring(c, x, y, r, false);
            ball(c, x, y, r, colors[i]);
            if (i == 2) { Paint land = fill(0xff2ecc71); c.drawCircle(x - 8, y - 6, 11, land); c.drawCircle(x + 10, y + 9, 7, land); }
            if (i == 4) { Paint band = fill(0x66a0522d); for (int b = -2; b <= 2; b++) c.drawRect(x - r, y + b * 22 - 5, x + r, y + b * 22 + 5, band); ball(c, x + 26, y + 20, 11, 0xffc0392b); }
            if (i == 5) ring(c, x, y, r, true);
            label(c, names[i], x, y + Math.max(r, 30) + 44);
        }
    }

    private static void ring(Canvas c, float x, float y, float r, boolean front) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(10); p.setColor(0xccf4e1a1);
        RectF oval = new RectF(x - r * 1.9f, y - r * .45f, x + r * 1.9f, y + r * .45f);
        c.drawArc(oval, front ? 0 : 180, 180, false, p);
    }

    private static void balloons(Canvas c) {
        sky(c, 0xff4fc3f7, 0xffe1f5fe);
        glow(c, 1520, 330, 230, 0x99fff59d); // Low enough to stay clear of the shade behind the clock.
        Paint sun = fill(0xffffd54f); c.drawCircle(1520, 330, 95, sun);
        int[] rainbow = {0xffef5350, 0xffffa726, 0xffffee58, 0xff66bb6a, 0xff42a5f5, 0xff7e57c2};
        Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG); arc.setStyle(Paint.Style.STROKE); arc.setStrokeWidth(34);
        for (int i = 0; i < rainbow.length; i++) {
            float r = 760 - i * 34;
            arc.setColor(rainbow[i] & 0xffffff | 0xd0000000);
            c.drawArc(new RectF(960 - r, 1180 - r, 960 + r, 1180 + r), 180, 180, false, arc);
        }
        cloud(c, 420, 330, 1.2f); cloud(c, 1100, 300, 1f); cloud(c, 780, 560, .8f);
        balloon(c, 640, 470, 1f, 0xffe53935, 0xffffeb3b);
        balloon(c, 1290, 380, 1.25f, 0xff8e24aa, 0xff4dd0e1);
        balloon(c, 1640, 610, .8f, 0xff43a047, 0xffff9800);
        hills(c, 0xff7cb342, 0xff558b2f);
    }

    private static void cloud(Canvas c, float x, float y, float s) {
        Paint p = fill(0xf2ffffff);
        c.drawCircle(x, y, 60 * s, p); c.drawCircle(x + 70 * s, y - 25 * s, 75 * s, p); c.drawCircle(x + 150 * s, y, 60 * s, p);
        c.drawRect(x, y, x + 150 * s, y + 60 * s, p);
    }

    private static void balloon(Canvas c, float x, float y, float s, int main, int stripe) {
        float r = 95 * s;
        Paint line = fill(0xff6d4c41); line.setStrokeWidth(3 * s);
        c.drawLine(x - r * .55f, y + r * .9f, x - 22 * s, y + r + 70 * s, line);
        c.drawLine(x + r * .55f, y + r * .9f, x + 22 * s, y + r + 70 * s, line);
        ball(c, x, y, r, main);
        Paint band = fill(stripe & 0xffffff | 0xcc000000);
        c.drawOval(new RectF(x - r * .32f, y - r, x + r * .32f, y + r), band);
        Paint basket = fill(0xff8d6e63);
        c.drawRoundRect(new RectF(x - 26 * s, y + r + 66 * s, x + 26 * s, y + r + 110 * s), 8 * s, 8 * s, basket);
    }

    private static void hills(Canvas c, int back, int front) {
        Path p = new Path(); p.moveTo(0, 820); p.quadTo(480, 640, 980, 800); p.quadTo(1450, 930, 1920, 760); p.lineTo(1920, 1080); p.lineTo(0, 1080); p.close();
        c.drawPath(p, fill(back));
        Path q = new Path(); q.moveTo(0, 940); q.quadTo(700, 800, 1300, 930); q.quadTo(1650, 990, 1920, 900); q.lineTo(1920, 1080); q.lineTo(0, 1080); q.close();
        c.drawPath(q, fill(front));
    }

    private static void sea(Canvas c, Random random) {
        sky(c, 0xff26c6da, 0xff0d47a1);
        Paint ray = fill(0x1effffff);
        for (int i = 0; i < 5; i++) {
            Path p = new Path(); float x = 300 + i * 340; p.moveTo(x, 0); p.lineTo(x + 120, 0); p.lineTo(x - 140, H); p.lineTo(x - 320, H); p.close();
            c.drawPath(p, ray);
        }
        Paint bubble = new Paint(Paint.ANTI_ALIAS_FLAG); bubble.setStyle(Paint.Style.STROKE); bubble.setStrokeWidth(3); bubble.setColor(0x99ffffff);
        for (int i = 0; i < 40; i++) c.drawCircle(random.nextInt(W), 250 + random.nextInt(650), 6 + random.nextInt(16), bubble);
        fish(c, 560, 470, 1.1f, 0xffff7043, false);
        fish(c, 1000, 600, .8f, 0xffffeb3b, true);
        fish(c, 1380, 420, 1.3f, 0xffec407a, true);
        fish(c, 1680, 640, .7f, 0xff66bb6a, false);
        Paint sand = fill(0xffffe0a3);
        Path p = new Path(); p.moveTo(0, 900); p.quadTo(960, 820, 1920, 900); p.lineTo(1920, 1080); p.lineTo(0, 1080); p.close(); c.drawPath(p, sand);
        Paint weed = new Paint(Paint.ANTI_ALIAS_FLAG); weed.setStyle(Paint.Style.STROKE); weed.setStrokeWidth(18); weed.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 7; i++) {
            float x = 120 + i * 285; weed.setColor(i % 2 == 0 ? 0xff2e7d32 : 0xff43a047);
            Path w = new Path(); w.moveTo(x, 920); w.cubicTo(x - 50, 820, x + 50, 760, x, 640 - (i % 3) * 40); c.drawPath(w, weed);
        }
        star(c, 1520, 950, 46, 0xffff8a65);
    }

    private static void fish(Canvas c, float x, float y, float s, int color, boolean left) {
        c.save(); c.translate(x, y); c.scale(left ? -s : s, s);
        Path tail = new Path(); tail.moveTo(-70, 0); tail.lineTo(-130, -45); tail.lineTo(-130, 45); tail.close();
        c.drawPath(tail, fill(darker(color) | 0xff000000));
        Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
        body.setShader(new RadialGradient(-20, -20, 120, lighter(color), color, Shader.TileMode.CLAMP));
        c.drawOval(new RectF(-85, -50, 85, 50), body);
        Paint fin = fill(mix(color, 0xffffffff, .25f)); c.drawOval(new RectF(-20, -10, 30, 25), fin);
        c.drawCircle(45, -12, 14, fill(0xffffffff)); c.drawCircle(49, -12, 7, fill(0xff1a1a1a));
        c.restore();
    }

    private static void star(Canvas c, float x, float y, float r, int color) {
        Path p = new Path();
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5; float d = i % 2 == 0 ? r : r * .45f;
            float px = x + (float) Math.cos(a) * d, py = y + (float) Math.sin(a) * d;
            if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
        }
        p.close(); c.drawPath(p, fill(color));
    }

    private static void rocket(Canvas c, Random random) {
        sky(c, 0xff311b92, 0xffad1457);
        stars(c, random, 220);
        for (int i = 0; i < 6; i++) star(c, 300 + random.nextInt(1400), 180 + random.nextInt(450), 14, 0xffffee58);
        Path moon = new Path(), bite = new Path();
        moon.addCircle(1500, 330, 120, Path.Direction.CW); bite.addCircle(1555, 290, 120, Path.Direction.CW);
        moon.op(bite, Path.Op.DIFFERENCE); // A crescent with the sky still showing through the bite.
        c.drawPath(moon, fill(0xfffff9c4));
        ring(c, 520, 560, 70, false); ball(c, 520, 560, 70, 0xff26c6da); ring(c, 520, 560, 70, true);
        c.save(); c.translate(1050, 540); c.rotate(35);
        Paint flame = new Paint(Paint.ANTI_ALIAS_FLAG);
        flame.setShader(new LinearGradient(0, 120, 0, 300, 0xffffeb3b, 0x00ff5722, Shader.TileMode.CLAMP));
        Path f = new Path(); f.moveTo(-40, 120); f.quadTo(0, 330, 40, 120); f.close(); c.drawPath(f, flame);
        Path body = new Path(); body.moveTo(0, -200); body.cubicTo(80, -120, 70, 60, 55, 130); body.lineTo(-55, 130); body.cubicTo(-70, 60, -80, -120, 0, -200); body.close();
        c.drawPath(body, fill(0xfff5f5f5));
        Path wing = new Path(); wing.moveTo(55, 40); wing.lineTo(110, 150); wing.lineTo(55, 125); wing.close(); c.drawPath(wing, fill(0xffe53935));
        Path wing2 = new Path(); wing2.moveTo(-55, 40); wing2.lineTo(-110, 150); wing2.lineTo(-55, 125); wing2.close(); c.drawPath(wing2, fill(0xffe53935));
        Path nose = new Path(); nose.moveTo(0, -200); nose.cubicTo(40, -160, 52, -130, 58, -110); nose.lineTo(-58, -110); nose.cubicTo(-52, -130, -40, -160, 0, -200); nose.close();
        c.drawPath(nose, fill(0xffe53935));
        c.drawCircle(0, -30, 34, fill(0xff90a4ae)); c.drawCircle(0, -30, 25, fill(0xff4fc3f7));
        c.restore();
    }
}
