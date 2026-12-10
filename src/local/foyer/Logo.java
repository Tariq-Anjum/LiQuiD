package local.foyer;

import java.util.Arrays;

/**
 * Turns an app's banner into a see-through logo for glass tiles, for apps no icon pack covers: the plain background
 * around the logo is taken out, and dark grey lettering turns white so it stays readable on glass.
 * Pure Java, so it can be tested. Returns null when the banner has no plain background, so the app's icon is used.
 */
final class Logo {
    static final class Cut {
        final int[] pixels;
        final int left, top, width, height, stride;
        Cut(int[] pixels, int stride, int left, int top, int width, int height) {
            this.pixels = pixels; this.stride = stride; this.left = left; this.top = top; this.width = width; this.height = height;
        }
    }
    private Logo() { }

    static Cut cut(int[] in, int w, int h) {
        if (w < 16 || h < 16 || in.length != w * h) return null;
        int edges = 2 * (w + h);
        int[] r = new int[edges], g = new int[edges], b = new int[edges];
        int n = 0, seeThrough = 0;
        for (int x = 0; x < w; x++) for (int y : new int[]{0, h - 1}) { int p = in[y * w + x]; r[n] = p >> 16 & 255; g[n] = p >> 8 & 255; b[n++] = p & 255; }
        for (int y = 0; y < h; y++) for (int x : new int[]{0, w - 1}) { int p = in[y * w + x]; r[n] = p >> 16 & 255; g[n] = p >> 8 & 255; b[n++] = p & 255; }
        for (int p : in) if ((p >>> 24) < 250) seeThrough++;
        int mr = median(r), mg = median(g), mb = median(b);
        int near = 0;
        float[] edgeLight = new float[edges];
        for (int i = 0; i < edges; i++) {
            if (distance(r[i], g[i], b[i], mr, mg, mb) < 28) near++;
            edgeLight[i] = light(r[i], g[i], b[i]);
        }
        Arrays.sort(edgeLight);
        float darkEdge = edgeLight[edges * 9 / 10];
        int mode = seeThrough > in.length / 20 ? 0 : near > edges * 3 / 4 ? 1 : darkEdge < 80 ? 2 : -1;
        if (mode < 0) return null;
        int[] out = new int[in.length];
        int solid = 0, whitened = 0, left = w, top = h, right = -1, bottom = -1;
        for (int i = 0; i < in.length; i++) {
            int p = in[i], pr = p >> 16 & 255, pg = p >> 8 & 255, pb = p & 255;
            float alpha = mode == 0 ? (p >>> 24) / 255f
                    : mode == 1 ? clamp((distance(pr, pg, pb, mr, mg, mb) - 20) / 45f)
                    : clamp((light(pr, pg, pb) - darkEdge - 25) / 60f);
            if (alpha > .5f) solid++;
            int spread = Math.max(pr, Math.max(pg, pb)) - Math.min(pr, Math.min(pg, pb));
            if (alpha > 0 && light(pr, pg, pb) < 70 && spread < 45) { pr = 255; pg = 255; pb = 255; if (alpha > .5f) whitened++; }
            out[i] = Math.round(alpha * 255) << 24 | pr << 16 | pg << 8 | pb;
            if (alpha > .3f) {
                int x = i % w, y = i / w;
                left = Math.min(left, x); right = Math.max(right, x); top = Math.min(top, y); bottom = Math.max(bottom, y);
            }
        }
        // Nothing left, no real background found, or a dark shaded area that would turn into a white block.
        if (right < 0 || solid > in.length * 45 / 100 || whitened > in.length * 15 / 100) return null;
        return new Cut(out, w, left, top, right - left + 1, bottom - top + 1);
    }

    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private static float light(int r, int g, int b) { return r * .2126f + g * .7152f + b * .0722f; }
    private static float distance(int r, int g, int b, int r2, int g2, int b2) {
        int dr = r - r2, dg = g - g2, db = b - b2;
        return (float) Math.sqrt(dr * dr + dg * dg + db * db);
    }
    private static int median(int[] values) { int[] copy = values.clone(); Arrays.sort(copy); return copy[copy.length / 2]; }
}
