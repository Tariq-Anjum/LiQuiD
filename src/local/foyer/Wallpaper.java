package local.foyer;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** The picture behind everything, softened when a full page lies on top of it. */
final class Wallpaper extends View {
    static final int BG = Color.rgb(11, 16, 32);
    static final int TEXT = Color.rgb(248, 250, 252);
    static final int MUTED = Color.rgb(226, 232, 240);
    static final int DARK = Color.rgb(11, 18, 32);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF all = new RectF();
    private ValueAnimator fade;
    private float frost;
    private boolean frosted;
    private boolean live; // A video plays underneath, so the picture itself is not drawn.

    Wallpaper(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }

    /** Frees the full picture while an app is in front. */
    void release() {
        Glass.Backdrop now = Glass.backdrop;
        if (now != null && now.sharp != null) { Bitmap old = now.sharp; now.sharp = null; invalidate(); old.recycle(); }
    }

    void live(boolean on) { if (live != on) { live = on; invalidate(); } }

    void frost(boolean on) {
        if (on == frosted) return;
        frosted = on;
        if (fade != null) fade.cancel();
        if (!ValueAnimator.areAnimatorsEnabled() || !isLaidOut()) { frost = on ? 1 : 0; invalidate(); return; }
        fade = ValueAnimator.ofFloat(frost, on ? 1 : 0).setDuration(180);
        fade.addUpdateListener(a -> { frost = (float) a.getAnimatedValue(); invalidate(); });
        fade.start();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Glass.Backdrop now = Glass.backdrop;
        if (now == null) { canvas.drawColor(BG); return; }
        all.set(0, 0, getWidth(), getHeight());
        paint.setShader(null); paint.setAlpha(255);
        if (frost < 1) {
            if (!live) canvas.drawBitmap(now.sharp == null ? now.soft : now.sharp, null, all, paint);
            int ink = Glass.ink(now.shade); // Keeps the clock readable; the rest of the picture stays untouched.
            paint.setShader(new LinearGradient(0, 0, 0, getHeight(), new int[]{ink, ink, ink & 0xffffff},
                    new float[]{0, .25f, .5f}, Shader.TileMode.CLAMP));
            canvas.drawRect(all, paint);
            paint.setShader(null);
        }
        if (frost > 0) {
            paint.setAlpha(Math.round(255 * frost));
            canvas.drawBitmap(now.soft, null, all, paint);
            canvas.drawColor(Glass.ink((now.tint + .12f) * frost));
        }
    }

    static Bitmap drawn(String kind) {
        Bitmap bitmap = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        if (kind.equals("black")) { canvas.drawColor(Color.BLACK); return bitmap; }
        canvas.drawColor(0xff0d1433);
        glow(canvas, 150, 60, 560, 0xff1f7a8c);
        glow(canvas, 820, 40, 520, 0xff5b3fa8);
        glow(canvas, 520, 330, 460, 0xff2452b5);
        glow(canvas, 930, 520, 480, 0xffb0476f);
        glow(canvas, 60, 540, 430, 0xff2b2f86);
        return bitmap;
    }

    private static void glow(Canvas canvas, float x, float y, float radius, int color) {
        Paint paint = new Paint(Paint.DITHER_FLAG);
        paint.setShader(new RadialGradient(x, y, radius, new int[]{color, color & 0xffffff | 0x70000000, color & 0xffffff},
                new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
        canvas.drawPaint(paint);
    }
}
