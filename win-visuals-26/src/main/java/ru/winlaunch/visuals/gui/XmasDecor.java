package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small Christmas decorations of the menu: snowflakes by the headings, icicles, a garland. Only drawn with a theme on. */
final class XmasDecor {
    private XmasDecor() {}

    /** A small six-armed snowflake of the given radius (1..6 px), twinkling with the phase. */
    static void flake(GuiGraphicsExtractor g, int cx, int cy, int r, int color, float twinkle) {
        int al = color >>> 24;
        int c = ((int) (al * Math.max(0f, Math.min(1f, twinkle))) << 24) | (color & 0xFFFFFF);
        if ((c >>> 24) < 6) return;
        g.fill(cx - r, cy, cx + r + 1, cy + 1, c);
        g.fill(cx, cy - r, cx + 1, cy + r + 1, c);
        int d = Math.max(1, r * 2 / 3);
        for (int k = 1; k <= d; k++) {
            g.fill(cx - k, cy - k, cx - k + 1, cy - k + 1, c);
            g.fill(cx + k, cy - k, cx + k + 1, cy - k + 1, c);
            g.fill(cx - k, cy + k, cx - k + 1, cy + k + 1, c);
            g.fill(cx + k, cy + k, cx + k + 1, cy + k + 1, c);
        }
    }

    /** A flake that sits by a heading: slow twinkle, different phase for each place. */
    static void headingFlake(Kit k, GuiGraphicsExtractor g, int cx, int cy, int r, float vis, int seed) {
        float tw = 0.55f + 0.45f * (float) Math.sin(k.now / 1000f * (1.1f + k.xmas.twinkle() * 0.6f) + seed * 1.7f);
        flake(g, cx, cy, r, Kit.a(k.xmas.snow(), vis * 0.9f), tw);
    }

    /** Icicles hanging from the top edge of a panel between x and x + w. */
    static void icicles(Kit k, GuiGraphicsExtractor g, int x, int y, int w, float vis, float grow) {
        int col = Kit.a(k.xmas.border(), vis * 0.85f);
        int hi = Kit.a(0xFFFFFFFF, vis * 0.8f);
        int step = 14;
        for (int i = 0, px = x + 10; px < x + w - 10; i++, px += step) {
            // the length of each icicle is fixed by its index (a deterministic mix of three sizes)
            int len = Math.max(1, Math.round((3 + ((i * 7 + 3) % 5) + (i % 3 == 0 ? 2 : 0)) * grow));
            int half = 2 + (i % 2);
            for (int d = 0; d < len; d++) {
                int hw = Math.max(0, half - d * half / Math.max(1, len - 1));
                g.fill(px - hw, y + d, px + hw + 1, y + d + 1, d < 2 ? hi : col);
            }
        }
        g.fill(x + 8, y - 1, x + w - 8, y, Kit.a(0xFFFFFFFF, vis * 0.45f));
    }

    /** A string of coloured lights along the top of the sidebar; the bulbs twinkle one after another. */
    static void garland(Kit k, GuiGraphicsExtractor g, int x, int y, int w, float vis) {
        int[] bulbs = k.xmas.bulbs();
        int n = Math.max(3, w / 13);
        float t = k.now / 1000f * k.xmas.twinkle();
        int prevX = x, prevY = y;
        g.fill(x, y, x + w, y + 1, Kit.a(0xFF2B2B33, vis * 0.9f));
        for (int i = 0; i < n; i++) {
            int bx = x + 6 + i * (w - 12) / Math.max(1, n - 1);
            int by = y + 1 + (int) Math.round(2.2 * Math.sin(Math.PI * (i % 2 == 0 ? 0.25 : 0.75)));
            int col = bulbs[i % bulbs.length];
            float lit = 0.45f + 0.55f * (float) Math.max(0.0, Math.sin(t * 2.2f - i * 0.9f));
            g.fill(bx, y + 1, bx + 1, by + 1, Kit.a(0xFF2B2B33, vis));
            g.fill(bx - 1, by + 1, bx + 2, by + 4, Kit.a(col, vis * lit));
            g.fill(bx, by + 4, bx + 1, by + 5, Kit.a(col, vis * lit));
            if (k.glowOn && lit > 0.7f) Ui.glow(g, bx - 6, by - 3, 13, 13, Kit.a(col, vis * 0.28f * lit));
        }
    }

    /** A frost line under a heading. */
    static void frostLine(Kit k, GuiGraphicsExtractor g, int x, int y, int w, float vis) {
        g.fill(x, y, x + w, y + 1, Kit.a(k.xmas.border(), vis * 0.35f));
        g.fill(x, y, x + Math.min(w, 22), y + 1, Kit.a(0xFFFFFFFF, vis * 0.7f));
    }
}
