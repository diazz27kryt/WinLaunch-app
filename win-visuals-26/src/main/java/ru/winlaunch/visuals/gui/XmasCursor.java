package ru.winlaunch.visuals.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import ru.winlaunch.visuals.VisualsConfig;

/**
 * The Christmas cursor drawn inside the menu. It is drawn at the exact position of the mouse every frame (no
 * smoothing of the position), never takes input, and only hides the pointer of the game window while a menu with
 * it is open: the pointer of the system or of Android outside the game is not touched.
 */
public final class XmasCursor {
    private XmasCursor() {}

    // ---- the arrow, one row per line: {start, length} of the filled run (12 x 19 cells)
    private static final String[] ARROW = {
        "X...........",
        "XX..........",
        "XXX.........",
        "XXXX........",
        "XXXXX.......",
        "XXXXXX......",
        "XXXXXXX.....",
        "XXXXXXXX....",
        "XXXXXXXXX...",
        "XXXXXXXXXX..",
        "XXXXXXXXXXX.",
        "XXXXXXXXXXXX",
        "XXXXXXX.....",
        "XXX.XXXX....",
        "XX..XXXX....",
        "X....XXXX...",
        ".....XXXX...",
        "......XXXX..",
        "......XXXX.."
    };
    private static final int AH = ARROW.length;
    private static final int[] RUN_X = new int[AH], RUN_W = new int[AH];

    static {
        for (int r = 0; r < AH; r++) {
            String s = ARROW[r];
            int a = s.indexOf('X');
            // a row is one filled run from its first to its last cell (the gap in the tail rows is drawn as two runs)
            RUN_X[r] = a;
            RUN_W[r] = s.lastIndexOf('X') - a + 1;
        }
    }

    // ---- trail particles: a fixed pool, reused
    private static final int P = 40;
    private static final float[] px = new float[P], py = new float[P], pvx = new float[P], pvy = new float[P];
    private static final float[] life = new float[P], maxLife = new float[P], psize = new float[P];
    private static final int[] pcol = new int[P];
    private static int pnext;
    private static int rng = 0x51ED27;

    private static double lastX = Double.NaN, lastY = Double.NaN;
    private static long lastNanos;
    private static float spawnDebt;
    private static boolean hidden;

    private static float rnd() {
        int r = rng;
        r ^= r << 13;
        r ^= r >>> 17;
        r ^= r << 5;
        rng = r;
        return (r >>> 8) / (float) (1 << 24);
    }

    // ---------------------------------------------------------------- native pointer

    private static void setNativeHidden(boolean hide) {
        if (hide == hidden) return;
        try {
            long win = Minecraft.getInstance().getWindow().handle();
            org.lwjgl.glfw.GLFW.glfwSetInputMode(win, org.lwjgl.glfw.GLFW.GLFW_CURSOR,
                hide ? org.lwjgl.glfw.GLFW.GLFW_CURSOR_HIDDEN : org.lwjgl.glfw.GLFW.GLFW_CURSOR_NORMAL);
            hidden = hide;
        } catch (Throwable ignored) {
            // a window that cannot hide its pointer simply shows both: the menu stays usable
            hidden = hide;
        }
    }

    /** Brings the ordinary pointer back and stops the particles; call when the menu closes. */
    public static void release() {
        if (hidden) setNativeHidden(false);
        for (int i = 0; i < P; i++) life[i] = 0f;
        lastX = lastY = Double.NaN;
        lastNanos = 0;
    }

    public static boolean pointerHidden() {
        return hidden;
    }

    /** The exact pointer position in gui coordinates (sub-pixel), falling back to the integer position. */
    private static double guiX(int fallback) {
        Minecraft mc = Minecraft.getInstance();
        int sw = mc.getWindow().getScreenWidth();
        return sw > 0 ? mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / sw : fallback;
    }

    private static double guiY(int fallback) {
        Minecraft mc = Minecraft.getInstance();
        int sh = mc.getWindow().getScreenHeight();
        return sh > 0 ? mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / sh : fallback;
    }

    // ---------------------------------------------------------------- colours of a style

    private record Look(int lite, int dark, int edge, int glow, int spark) {}

    private static Look look(XmasSettings s) {
        XmasThemes.Pal pal = XmasThemes.active();
        int custom = s.cursorColorOn ? VisualsConfig.argb(s.cursorColor, 0xFFFFFFFF) : 0;
        Look l = switch (s.cursor) {
            case FROST -> new Look(0xFFEAFBFF, 0xFF4FB6F0, 0xFF0B3556, 0xFF6FD8FF, 0xFFBFF0FF);
            case CHRISTMAS -> new Look(0xFFFF5A5A, 0xFFC4151F, 0xFF0F5A2C, 0xFFFF4B4B, 0xFFFFFFFF);
            case GOLDEN -> new Look(0xFFFFEB9A, 0xFFE0A21C, 0xFF5E3F05, 0xFFFFC247, 0xFFFFF4C4);
            default -> new Look(0xFFFFFFFF, 0xFFBFE6FF, 0xFF2A5E8A, 0xFF9FD8FF, 0xFFFFFFFF);
        };
        if (custom != 0) {
            l = new Look(UiColors.mix(custom, 0xFFFFFFFF, 0.55f), custom, UiColors.mix(custom, 0xFF000000, 0.65f), custom,
                UiColors.mix(custom, 0xFFFFFFFF, 0.7f));
        } else if (pal != null && s.cursor == XmasSettings.Cursor.SNOWFLAKE) {
            l = new Look(0xFFFFFFFF, pal.snow(), pal.border(), pal.glow(), pal.snow());
        }
        return l;
    }

    // ---------------------------------------------------------------- drawing

    /** Draws the cursor and its particles; mouseX/mouseY are the integer position the screen got. */
    public static void render(GuiGraphics g, int mouseX, int mouseY, float vis) {
        XmasSettings s = XmasSettings.get();
        if (s.cursor == XmasSettings.Cursor.OFF) {
            if (hidden) setNativeHidden(false);
            lastNanos = 0;
            return;
        }
        setNativeHidden(true);
        long n = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.05f, (n - lastNanos) / 1e9f);
        lastNanos = n;
        double mx = guiX(mouseX), my = guiY(mouseY);
        Look look = look(s);
        boolean pressed = Minecraft.getInstance().mouseHandler.isLeftPressed();
        float sz = s.cursorSize * (pressed ? 0.86f : 1f);
        float t = (n / 1_000_000L % 100000L) / 1000f;

        // particles of the movement
        if (s.cursorTrail) {
            if (!Double.isNaN(lastX)) {
                double dx = mx - lastX, dy = my - lastY;
                double dist = Math.sqrt(dx * dx + dy * dy);
                spawnDebt += (float) dist * 0.55f;
                while (spawnDebt >= 1f) {
                    spawnDebt -= 1f;
                    int i = pnext;
                    pnext = (pnext + 1) % P;
                    float f = rnd();
                    px[i] = (float) (mx - dx * f) + (rnd() - 0.5f) * 4f * sz;
                    py[i] = (float) (my - dy * f) + (rnd() - 0.5f) * 4f * sz;
                    pvx[i] = (rnd() - 0.5f) * 14f;
                    pvy[i] = 6f + rnd() * 16f;
                    maxLife[i] = life[i] = 0.45f + rnd() * 0.5f;
                    psize[i] = 1f + rnd() * 1.6f * sz;
                    pcol[i] = rnd() < 0.5f ? look.spark() : look.lite();
                }
            }
        } else {
            spawnDebt = 0f;
        }
        lastX = mx;
        lastY = my;
        for (int i = 0; i < P; i++) {
            if (life[i] <= 0f) continue;
            life[i] -= dt;
            if (life[i] <= 0f) continue;
            px[i] += pvx[i] * dt;
            py[i] += pvy[i] * dt;
            float k = life[i] / maxLife[i];
            int a = (int) (k * 215f * vis);
            int c = (a << 24) | (pcol[i] & 0xFFFFFF);
            int ix = Math.round(px[i]), iy = Math.round(py[i]);
            int q = Math.max(1, Math.round(psize[i] * (0.4f + 0.6f * k)));
            g.fill(ix, iy, ix + q, iy + q, c);
            if (q >= 2 && (pcol[i] & 0xFF) > 0xC0 && k > 0.4f) {
                g.fill(ix - 1, iy, ix + q + 1, iy + 1, (a / 2 << 24) | (pcol[i] & 0xFFFFFF));
                g.fill(ix, iy - 1, ix + 1, iy + q + 1, (a / 2 << 24) | (pcol[i] & 0xFFFFFF));
            }
        }

        float cx = (float) mx, cy = (float) my;
        if (s.cursorGlow) {
            float pulse = 0.85f + 0.15f * (float) Math.sin(t * 3.2f);
            int gr = Math.round(15 * sz * pulse);
            int gcx = Math.round(cx) + (s.cursor == XmasSettings.Cursor.SNOWFLAKE ? 0 : Math.round(4 * sz));
            int gcy = Math.round(cy) + (s.cursor == XmasSettings.Cursor.SNOWFLAKE ? 0 : Math.round(6 * sz));
            Ui.glow(g, gcx - gr, gcy - gr, gr * 2, gr * 2, Kit.a(look.glow(), 0.42f * vis));
        }
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        if (s.cursor == XmasSettings.Cursor.SNOWFLAKE) {
            g.pose().scale(sz, sz);
            g.pose().rotate(t * 0.55f);
            snowflake(g, look, vis);
        } else {
            g.pose().scale(sz * 0.85f, sz * 0.85f);
            arrow(g, s.cursor, look, vis, t);
        }
        g.pose().popMatrix();
    }

    private static void snowflake(GuiGraphics g, Look l, float vis) {
        int hi = Kit.a(l.lite(), vis), body = Kit.a(l.dark(), vis), edge = Kit.a(l.edge(), vis * 0.7f);
        for (int k = 0; k < 6; k++) {
            g.pose().pushMatrix();
            g.pose().rotate(k * 1.0471976f);
            g.fill(-1, -1, 10, 2, edge);
            g.fill(0, 0, 9, 1, hi);
            // two little branches on each arm
            for (int b = 0; b < 2; b++) {
                int bx = 4 + b * 2;
                g.pose().pushMatrix();
                g.pose().translate(bx, 0);
                g.pose().rotate(0.785f);
                g.fill(0, -1, 4 - b, 0, body);
                g.pose().rotate(-1.57f);
                g.fill(0, 0, 4 - b, 1, body);
                g.pose().popMatrix();
            }
            g.fill(9, -1, 11, 2, hi);
            g.pose().popMatrix();
        }
        g.fill(-2, -2, 3, 3, edge);
        g.fill(-1, -1, 2, 2, hi);
    }

    private static void arrow(GuiGraphics g, XmasSettings.Cursor style, Look l, float vis, float t) {
        int edge = Kit.a(l.edge(), vis);
        for (int r = 0; r < AH; r++) {
            g.fill(RUN_X[r] - 1, r - 1, RUN_X[r] + RUN_W[r] + 1, r + 2, edge);
        }
        for (int r = 0; r < AH; r++) {
            String row = ARROW[r];
            int c;
            float k = r / (float) (AH - 1);
            if (style == XmasSettings.Cursor.CHRISTMAS) {
                // candy stripes
                c = ((r / 3) & 1) == 0 ? l.lite() : l.dark();
                c = Kit.a(((r / 3) & 1) == 0 ? 0xFFFFFFFF : l.dark(), vis);
            } else {
                c = Kit.a(UiColors.mix(l.lite(), l.dark(), k), vis);
            }
            // the filled cells of the row, as runs (the tail rows have a gap)
            int i = 0;
            while (i < row.length()) {
                if (row.charAt(i) != 'X') {
                    i++;
                    continue;
                }
                int j = i;
                while (j < row.length() && row.charAt(j) == 'X') j++;
                g.fill(i, r, j, r + 1, c);
                i = j;
            }
        }
        // a lighter left edge: a facet of ice / a shine of metal
        if (style != XmasSettings.Cursor.CHRISTMAS) {
            for (int r = 1; r < 12; r++) g.fill(1, r, 2, r + 1, Kit.a(0xFFFFFFFF, vis * 0.55f));
        }
        switch (style) {
            case FROST -> {
                float tw = 0.5f + 0.5f * (float) Math.sin(t * 4f);
                diamond(g, 13, 4, 2, Kit.a(l.spark(), vis * (0.5f + 0.5f * tw)));
                diamond(g, 4, 18, 2, Kit.a(l.spark(), vis * (1f - 0.5f * tw)));
                diamond(g, 14, 13, 1, Kit.a(l.spark(), vis * 0.7f));
            }
            case CHRISTMAS -> {
                // a pompom at the tail and a leaf: a tiny Santa hat on the pointer
                disc(g, 9, 19, 3, Kit.a(0xFFFFFFFF, vis));
                disc(g, 9, 19, 2, Kit.a(0xFFEFF6FF, vis));
                g.fill(11, 6, 15, 8, Kit.a(0xFF2FBF5B, vis));
                g.fill(12, 5, 16, 6, Kit.a(0xFF1E8F42, vis));
            }
            case GOLDEN -> {
                float p = 0.6f + 0.4f * (float) Math.sin(t * 5f);
                star(g, 14, 4, 4, Kit.a(l.spark(), vis * p));
                star(g, 14, 4, 2, Kit.a(0xFFFFFFFF, vis * p));
            }
            default -> { }
        }
    }

    private static void diamond(GuiGraphics g, int cx, int cy, int r, int c) {
        if ((c >>> 24) < 4) return;
        for (int d = -r; d <= r; d++) {
            int w = r - Math.abs(d);
            g.fill(cx - w, cy + d, cx + w + 1, cy + d + 1, c);
        }
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int c) {
        for (int d = -r; d <= r; d++) {
            int w = (int) Math.round(Math.sqrt(r * r - d * d));
            g.fill(cx - w, cy + d, cx + w + 1, cy + d + 1, c);
        }
    }

    /** A four-pointed star. */
    private static void star(GuiGraphics g, int cx, int cy, int r, int c) {
        if ((c >>> 24) < 4) return;
        g.fill(cx - r, cy, cx + r + 1, cy + 1, c);
        g.fill(cx, cy - r, cx + 1, cy + r + 1, c);
        int d = Math.max(1, r / 2);
        g.fill(cx - d, cy - d, cx + d + 1, cy + d + 1, c);
    }
}
