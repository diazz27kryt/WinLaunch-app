package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import ru.winlaunch.visuals.VisualsConfig;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Liquid-glass look of the menu: bright specular rims, colour dispersion on the edges, a light that follows the
 * cursor and a slow sheen, plus the parallax background and the touch ripples. Everything is drawn with the same
 * rounded-rectangle textures as the rest of the menu, so it costs a handful of blits per panel.
 */
final class GlassFx {
    private GlassFx() {}

    // ---------------------------------------------------------------- colour helpers

    /** HSV to opaque ARGB without java.awt (it is missing on Android). */
    static int hsv(float h, float s, float v) {
        h = (h - (float) Math.floor(h)) * 6f;
        int i = (int) h;
        float f = h - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float r, g, b;
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return 0xFF000000 | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    // ---------------------------------------------------------------- glass panel

    /** A liquid-glass panel (LIQUID and PRISM styles). */
    static void panel(Kit k, GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float lift, float alpha, boolean outer) {
        boolean prism = k.style == VisualsConfig.UiStyle.PRISM;
        boolean big = w >= 200 && h >= 150;
        float ph = k.now / 1000f;

        if (outer) k.ro(g, x - 2, y - 2, w + 4, h + 4, r + 2, Kit.a(0x22FFFFFF, alpha));

        // body: lighter and more see-through than the classic glass
        int base = Kit.mix(k.main, 0xFFFFFFFF, 0.07f + lift);
        k.rr(g, x, y, w, h, r, Kit.a(base, k.panelAlpha * alpha * 0.8f * (k.main >>> 24) / 255f));
        k.rr(g, x + 1, y + 1, w - 2, h - 2, Math.max(1, r - 1), Kit.a(0x0AFFFFFF, alpha));

        // backlight that drifts inside big panels (the liquid part)
        if (big && k.animate) {
            int rr = Math.max(4, r);
            k.scissor(g, x + rr / 2, y + rr / 2, w - rr, h - rr);
            float ax = (float) Math.sin(ph * 0.35f) * w * 0.28f - k.parX * 14f;
            float ay = (float) Math.cos(ph * 0.27f) * h * 0.22f - k.parY * 10f;
            int bw = (int) (w * 0.75f), bh = (int) (h * 0.85f);
            Ui.glow(g, (int) (x + w * 0.5f + ax - bw / 2f), (int) (y + h * 0.45f + ay - bh / 2f), bw, bh,
                Kit.a(k.accent, alpha * 0.13f));
            float bx = (float) Math.cos(ph * 0.22f + 2f) * w * 0.3f - k.parX * 22f;
            float by = (float) Math.sin(ph * 0.31f + 1f) * h * 0.25f - k.parY * 16f;
            Ui.glow(g, (int) (x + w * 0.5f + bx - bw / 3f), (int) (y + h * 0.55f + by - bh / 3f), bw * 2 / 3, bh * 2 / 3,
                Kit.a(k.glow, alpha * 0.10f));
            k.unscissor(g);
        }

        // top sheen and a soft tint on the lower edge (light passing through thick glass)
        if (h > 20) {
            k.rr(g, x + 1, y + 1, w - 2, Math.min(h - 2, Math.max(r * 2, h / 4)), Math.max(1, r - 1), Kit.a(0x14FFFFFF, alpha));
            k.scissor(g, x, y + h * 7 / 10, w, h - h * 7 / 10);
            k.rr(g, x + 1, y + 1, w - 2, h - 2, Math.max(1, r - 1), Kit.a(k.accent, alpha * 0.07f));
            k.unscissor(g);
        }

        // slow sheen that sweeps across big panels
        if (big && k.animate) {
            float t = (ph * 0.09f) % 2.2f - 0.6f;
            int bx = x + (int) (t * w);
            int rr = Math.max(4, r);
            k.scissor(g, x + rr / 2, y + rr / 2, w - rr, h - rr);
            k.rr(g, bx, y, 26, h, 13, Kit.a(0x0DFFFFFF, alpha));
            k.rr(g, bx + 8, y, 7, h, 3, Kit.a(0x10FFFFFF, alpha));
            k.unscissor(g);
        }

        // the light under the cursor
        if (big) {
            double dx = k.lx - (x + w / 2.0), dy = k.ly - (y + h / 2.0);
            if (Math.abs(dx) < w / 2.0 + 30 && Math.abs(dy) < h / 2.0 + 30) {
                int rr = Math.max(4, r);
                k.scissor(g, x + rr / 2, y + rr / 2, w - rr, h - rr);
                Ui.glow(g, (int) k.lx - 46, (int) k.ly - 46, 92, 92, Kit.a(0xFFFFFFFF, alpha * 0.11f));
                k.unscissor(g);
            }
        }

        rim(k, g, x, y, w, h, r, alpha, prism, ph);
    }

    /** Outline with colour dispersion and specular highlights on two opposite corners. */
    private static void rim(Kit k, GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float alpha, boolean prism, float ph) {
        int cyan = prism ? Kit.a(hsv(ph * 0.08f, 0.7f, 1f), alpha * 0.5f) : Kit.a(0x4400E5FF, alpha);
        int pink = prism ? Kit.a(hsv(ph * 0.08f + 0.5f, 0.7f, 1f), alpha * 0.5f) : Kit.a(0x44FF4FD8, alpha);
        // dispersion: two tinted copies of the outline slightly off to opposite sides
        if (w > 12 && h > 12) {
            k.ro(g, x - 1, y - 1, w, h, r, cyan);
            k.ro(g, x + 1, y + 1, w, h, r, pink);
        }
        k.ro(g, x, y, w, h, r, Kit.a(Kit.mix(0x4DFFFFFF, k.accent, 0.12f), alpha));
        // specular highlights: bright top-left, softer bottom-right
        int hi = prism ? Kit.a(hsv(ph * 0.08f + 0.1f, 0.25f, 1f), alpha * 0.95f) : Kit.a(0xFFFFFFFF, alpha * 0.85f);
        k.scissor(g, x, y, Math.max(4, w * 6 / 10), Math.max(4, h * 4 / 10));
        k.ro(g, x, y, w, h, r, hi);
        k.unscissor(g);
        k.scissor(g, x + w * 4 / 10, y + h * 6 / 10, w - w * 4 / 10, h - h * 6 / 10);
        k.ro(g, x, y, w, h, r, Kit.a(0xFFFFFFFF, alpha * 0.5f));
        k.unscissor(g);
        // inner glow just inside the edge
        if (w > 10 && h > 10) k.ro(g, x + 1, y + 1, w - 2, h - 2, Math.max(1, r - 1), Kit.a(0x14FFFFFF, alpha));
    }

    /** A small glass card with the same rim; {@code on} and {@code hot} are animated 0..1 values. */
    static void card(Kit k, GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float hot, float on, float sel, float alpha) {
        boolean prism = k.style == VisualsConfig.UiStyle.PRISM;
        float ph = k.now / 1000f;
        int base = Kit.mix(k.main, 0xFFFFFFFF, 0.08f + 0.06f * hot + 0.03f * on);
        k.rr(g, x, y, w, h, r, Kit.a(base, k.panelAlpha * alpha * (0.62f + 0.22f * hot) * (k.main >>> 24) / 255f));
        k.rr(g, x + 1, y + 1, w - 2, Math.min(h - 2, Math.max(r * 2, h / 2)), Math.max(1, r - 1), Kit.a(0x12FFFFFF, alpha));
        if (on > 0.02f) k.rr(g, x + 1, y + h / 2, w - 2, h - h / 2 - 1, Math.max(1, r - 1), Kit.a(k.toggle, alpha * 0.16f * on));
        // the light of the cursor on a hovered card
        if (hot > 0.05f) {
            k.scissor(g, x + 2, y + 2, w - 4, h - 4);
            Ui.glow(g, (int) k.lx - 30, (int) k.ly - 30, 60, 60, Kit.a(0xFFFFFFFF, alpha * 0.16f * hot));
            k.unscissor(g);
        }
        int edge = Kit.mix(0x40FFFFFF, k.accent, Math.max(on * 0.4f, sel));
        k.ro(g, x, y, w, h, r, Kit.a(edge, alpha * (0.6f + 0.3f * hot)));
        if (prism && (hot > 0.05f || on > 0.05f)) {
            k.ro(g, x - 1, y - 1, w, h, r, Kit.a(hsv(ph * 0.1f, 0.7f, 1f), alpha * 0.35f * Math.max(hot, on)));
            k.ro(g, x + 1, y + 1, w, h, r, Kit.a(hsv(ph * 0.1f + 0.5f, 0.7f, 1f), alpha * 0.35f * Math.max(hot, on)));
        }
        // specular edge along the top-left (no clipping, so a whole grid of cards stays cheap)
        k.rr(g, x + r, y, Math.max(2, w * 4 / 10), 1, 0, Kit.a(0xFFFFFFFF, alpha * (0.4f + 0.4f * hot)));
        k.rr(g, x, y + r, 1, Math.max(2, h * 3 / 10), 0, Kit.a(0xFFFFFFFF, alpha * (0.3f + 0.3f * hot)));
    }

    // ---------------------------------------------------------------- parallax background

    /** Floating glow orbs and dust on several depth layers; they shift against the cursor. */
    static void backdrop(Kit k, GuiGraphicsExtractor g, int w, int h, float vis) {
        float ph = k.now / 1000f;
        float str = k.parallax ? k.parStr : 0f;
        // soft vignette for depth
        g.fillGradient(0, 0, w, h / 3, Kit.a(0xFF000000, vis * 0.35f), 0);
        g.fillGradient(0, h * 2 / 3, w, h, 0, Kit.a(0xFF000000, vis * 0.4f));
        // orbs: three depths, the far ones move less
        for (int i = 0; i < 15; i++) {
            float depth = 0.25f + 0.375f * (i % 3);
            float sx = hash(i * 3 + 1), sy = hash(i * 3 + 2), sz = hash(i * 3 + 3);
            float drift = 0.05f + 0.07f * hash(i + 90);
            float fx = (sx + (float) Math.sin(ph * drift + i) * 0.06f) * w - k.parX * str * 46f * depth;
            float fy = (sy + (float) Math.cos(ph * drift * 0.8f + i * 2f) * 0.07f) * h - k.parY * str * 34f * depth;
            int size = (int) ((22 + sz * 46) * (0.7f + depth * 0.7f));
            int col = Kit.mix(k.accent, k.glow, hash(i + 40));
            Ui.glow(g, (int) fx - size, (int) fy - size, size * 2, size * 2, Kit.a(col, vis * (0.05f + 0.06f * depth)));
        }
        // dust: tiny dots rising on three layers
        for (int i = 0; i < 36; i++) {
            float depth = 0.3f + 0.35f * (i % 3);
            float sx = hash(i * 5 + 7), sy = hash(i * 5 + 8);
            float speed = 0.004f + 0.012f * depth;
            float yy = ((sy - ph * speed) % 1f + 1f) % 1f;
            int px = (int) (sx * w - k.parX * str * 60f * depth);
            int py = (int) (yy * h - k.parY * str * 44f * depth);
            float tw = 0.4f + 0.6f * (float) Math.abs(Math.sin(ph * (0.7f + hash(i + 200) * 1.6f) + i));
            int sz = depth > 0.9f ? 2 : 1;
            g.fill(px, py, px + sz, py + sz, Kit.a(0xFFE6EEFF, vis * tw * (0.25f + 0.4f * depth)));
        }
    }

    private static float hash(int n) {
        int v = n * 374761393 + 668265263;
        v = (v ^ (v >>> 13)) * 1274126177;
        v ^= v >>> 16;
        return (v & 0xFFFFFF) / (float) 0x1000000;
    }

    // ---------------------------------------------------------------- touch ripples

    private static final class Ripple {
        final double x, y;
        final long t0;
        final int color;

        Ripple(double x, double y, long t0, int color) {
            this.x = x;
            this.y = y;
            this.t0 = t0;
            this.color = color;
        }
    }

    private static final List<Ripple> RIPPLES = new ArrayList<>();

    static void ripple(double x, double y, int color) {
        if (RIPPLES.size() > 12) RIPPLES.remove(0);
        RIPPLES.add(new Ripple(x, y, System.currentTimeMillis(), color));
    }

    /** Expanding rings where the menu was tapped, clipped to the given area. */
    static void ripples(Kit k, GuiGraphicsExtractor g, int cx, int cy, int cw, int ch, float vis) {
        if (RIPPLES.isEmpty()) return;
        long now = System.currentTimeMillis();
        k.scissor(g, cx, cy, cw, ch);
        Iterator<Ripple> it = RIPPLES.iterator();
        while (it.hasNext()) {
            Ripple r = it.next();
            float t = (now - r.t0) / 520f;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            float e = 1f - (1f - t) * (1f - t);
            int rad = 3 + Math.round(e * 30f);
            float a = (1f - t) * (1f - t);
            k.ring(g, (int) r.x, (int) r.y, rad, Kit.a(r.color, vis * a * 0.8f));
            k.ring(g, (int) r.x, (int) r.y, Math.max(2, rad - 4), Kit.a(0xFFFFFFFF, vis * a * 0.3f));
            Ui.glow(g, (int) r.x - rad, (int) r.y - rad, rad * 2, rad * 2, Kit.a(r.color, vis * a * 0.25f));
        }
        k.unscissor(g);
    }
}
