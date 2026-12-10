package local.foyer;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** A 132x74 dp card that lifts up when chosen. In the grid its name stands under it; the dock shows names itself. */
final class Tile extends FrameLayout {
    static final int BANNER = 0, ICON = 1, LOGO = 2; // LOGO: an icon pack's see-through picture.
    static final int WIDTH = 142, HEIGHT = 110, DOCK_HEIGHT = 84, CARD_W = 132, CARD_H = 74;
    private static final int EDGE = 5, ICON_SIZE = 40, GLASS_ICON = 54, ROUND = 14;
    final String pkg;
    private final FrameLayout card;
    private final ImageView picture;
    private final TextView name;
    private final TextView caption;
    private final View ring;
    private final boolean dock;
    private boolean banner;
    private boolean moving;

    Tile(Context c, String pkg, String label, boolean dock) {
        super(c);
        this.pkg = pkg; this.dock = dock;
        setFocusable(true); setFocusableInTouchMode(true); setDefaultFocusHighlightEnabled(false);
        setContentDescription(label);
        setClipChildren(false);
        card = new FrameLayout(c);
        card.setBackground(Panel.box(c, 0x40ffffff, ROUND)); card.setClipToOutline(true);
        picture = new ImageView(c);
        card.addView(picture, new LayoutParams(-1, -1));
        name = label(c, label, 15, 2);
        card.addView(name, new LayoutParams(-1, -1));
        addView(card, at(CARD_W, CARD_H, EDGE, EDGE));
        ring = new View(c);
        addView(ring, at(CARD_W, CARD_H, EDGE, EDGE));
        caption = label(c, label, 15, 1);
        addView(caption, at(WIDTH, 22, 0, CARD_H + 2 * EDGE + 3));
        setPivotX(dp(WIDTH) / 2f); setPivotY(dp(EDGE + CARD_H / 2f));
        setOnFocusChangeListener((view, focus) -> update());
        update();
    }

    private int dp(float value) { return Panel.dp(getContext(), value); }
    private LayoutParams at(int width, int height, int left, int top) {
        LayoutParams lp = new LayoutParams(dp(width), dp(height));
        lp.leftMargin = dp(left); lp.topMargin = dp(top);
        return lp;
    }
    private TextView label(Context c, String value, int size, int lines) {
        TextView text = Panel.text(c, value, size);
        text.setTypeface(Typeface.DEFAULT_BOLD); text.setGravity(Gravity.CENTER);
        text.setMaxLines(lines); text.setEllipsize(TextUtils.TruncateAt.END); text.setPadding(dp(6), 0, dp(6), 0);
        text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return text;
    }

    /** glass: clear cards that let the wallpaper, moving or still, show through. */
    void picture(Bitmap bitmap, int kind, boolean glass) {
        banner = kind != ICON || glass; // On glass the name shows only when chosen, as with banners.
        picture.setImageBitmap(bitmap);
        picture.setScaleType(kind == BANNER ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        if (kind == LOGO) picture.setPadding(dp(10), dp(8), dp(10), dp(8));
        if (kind == ICON && glass) picture.setLayoutParams(at(GLASS_ICON, GLASS_ICON, (CARD_W - GLASS_ICON) / 2, (CARD_H - GLASS_ICON) / 2));
        else if (kind == ICON) {
            picture.setLayoutParams(at(ICON_SIZE, ICON_SIZE, (CARD_W - ICON_SIZE) / 2, 7));
            name.setLayoutParams(at(CARD_W, 22, 0, 8 + ICON_SIZE)); name.setTextSize(14); name.setMaxLines(1);
        }
        if (glass) card.setBackground(glassCard());
        else if (kind == ICON) {
            GradientDrawable shade = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors(bitmap));
            shade.setCornerRadius(dp(ROUND)); card.setBackground(shade);
        }
        update();
    }

    /** Faint frost with a brighter top, like the dock it sits in. */
    private GradientDrawable glassCard() {
        int[] shade = Glass.look.equals("black") ? new int[]{0xff181818, 0xff0e0e0e} : new int[]{0x38ffffff, 0x14ffffff};
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, shade);
        g.setCornerRadius(dp(ROUND));
        return g;
    }

    /** A card in the icon's own main colour, dark enough for its white name. */
    private static int[] colors(Bitmap icon) {
        Bitmap tiny = Bitmap.createScaledBitmap(icon, 12, 12, true);
        float[] hsv = new float[3];
        float x = 0, y = 0, strength = 0, count = 0;
        for (int i = 0; i < 144; i++) {
            int pixel = tiny.getPixel(i % 12, i / 12);
            if (Color.alpha(pixel) < 128) continue;
            Color.colorToHSV(pixel, hsv);
            float weight = hsv[1] * hsv[2];
            x += Math.cos(Math.toRadians(hsv[0])) * weight; y += Math.sin(Math.toRadians(hsv[0])) * weight;
            strength += weight; count++;
        }
        if (tiny != icon) tiny.recycle();
        float hue = (float) (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
        float color = count == 0 ? 0 : Math.min(.72f, strength / count * 1.6f);
        return new int[]{Color.HSVToColor(new float[]{hue, color, .46f}), Color.HSVToColor(new float[]{hue, color, .24f})};
    }

    void moving(boolean value) { moving = value; update(); }

    private void update() {
        boolean lit = hasFocus() || moving;
        GradientDrawable line = Panel.box(getContext(), 0, ROUND);
        line.setStroke(dp(lit ? 3 : 1), lit ? Color.WHITE : 0x33ffffff); ring.setBackground(line);
        name.setVisibility(banner ? INVISIBLE : VISIBLE);
        caption.setVisibility(!dock && banner && lit ? VISIBLE : INVISIBLE);
        float scale = moving ? 1.18f : lit ? 1.1f : 1f;
        card.setElevation(lit ? dp(14) : 0); ring.setTranslationZ(lit ? dp(15) : 1);
        animate().cancel();
        if (ValueAnimator.areAnimatorsEnabled()) animate().scaleX(scale).scaleY(scale).setDuration(140).start();
        else { setScaleX(scale); setScaleY(scale); }
        setTranslationZ(lit ? 1 : 0);
    }
}
