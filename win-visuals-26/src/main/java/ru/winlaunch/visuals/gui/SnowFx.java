package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import ru.winlaunch.visuals.VisualsConfig;

/**
 * Falling snow drawn over the menu. All flakes live in fixed arrays that are allocated once, a flake that leaves
 * the bottom of the screen is reused at the top, and nothing is allocated while drawing. The number of flakes is
 * capped by {@link XmasSettings#SNOW_MAX}. It only draws (it never takes mouse input), and it stops when the menu closes.
 */
public final class SnowFx {
    private SnowFx() {}

    private static final int MAX = XmasSettings.SNOW_MAX;

    // one slot per flake; z is the depth (0 far .. 1 near), the others follow from it
    private static final float[] x = new float[MAX], y = new float[MAX], z = new float[MAX];
    private static final float[] phase = new float[MAX], freq = new float[MAX], fall = new float[MAX], tilt = new float[MAX];

    private static int live;
    private static long lastNanos;
    private static float clock;
    private static float burst;
    private static int rng = 0x2F6E2B1;
    private static int lastW, lastH;

    private static float rnd() {
        int r = rng;
        r ^= r << 13;
        r ^= r >>> 17;
        r ^= r << 5;
        rng = r;
        return (r >>> 8) / (float) (1 << 24);
    }

    private static void spawn(int i, int w, int h, boolean anywhere) {
        z[i] = rnd();
        // far flakes are more common than near ones
        z[i] = z[i] * z[i] * 0.6f + z[i] * 0.4f;
        x[i] = rnd() * (w + 40) - 20;
        y[i] = anywhere ? rnd() * h : -4 - rnd() * 30;
        phase[i] = rnd() * 6.2832f;
        freq[i] = 0.5f + rnd() * 1.1f;
        fall[i] = 0.75f + rnd() * 0.5f;
        tilt[i] = (rnd() - 0.5f) * 2f;
    }

    /** How many flakes are alive (for tests). */
    public static int liveCount() {
        return live;
    }

    public static int capacity() {
        return MAX;
    }

    /** A short faster, windier snowfall (the number of flakes does not change), used when the menu opens. */
    public static void burst() {
        burst = 1f;
    }

    /** Stops the effect: the next frame starts from a clean state, nothing is drawn or updated meanwhile. */
    public static void release() {
        live = 0;
        lastNanos = 0;
        burst = 0f;
    }

    /** Draws and advances the snow. Call at the end of the frame of a menu screen, in screen coordinates. */
    public static void render(GuiGraphicsExtractor g, int w, int h, float vis) {
        XmasSettings s = XmasSettings.get();
        if (!s.snowOn || w <= 0 || h <= 0 || vis <= 0.01f) {
            lastNanos = 0;
            return;
        }
        long n = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.05f, (n - lastNanos) / 1e9f);
        lastNanos = n;
        clock += dt;
        burst = Math.max(0f, burst - dt * 0.6f);

        int want = Math.min(MAX, Math.max(0, s.snowCount));
        if (live > want) live = want;
        boolean resized = w != lastW || h != lastH;
        lastW = w;
        lastH = h;
        // new flakes appear spread over the screen (not all at the top), so adding some looks natural
        while (live < want) {
            spawn(live, w, h, true);
            live++;
        }

        float speed = s.snowSpeed * (1f + burst * 0.8f);
        float inten = s.snowIntensity * (1f + burst * 0.6f);
        // a slow wind that changes direction
        float wind = ((float) Math.sin(clock * 0.31f) * 12f + (float) Math.sin(clock * 0.97f) * 4f) * inten;
        int base = VisualsConfig.argb(s.snowColor, 0xFFFFFFFF);
        int baseRgb = base & 0xFFFFFF;
        float baseA = (base >>> 24) / 255f;
        boolean glow = s.snowGlow;
        int glowBudget = 90;

        for (int i = 0; i < live; i++) {
            float zi = z[i];
            float vy = (20f + 46f * zi) * fall[i] * speed;
            y[i] += vy * dt;
            x[i] += (wind * (0.4f + zi)) * dt;
            if (y[i] > h + 6) {
                spawn(i, w, h, false);
            } else if (x[i] > w + 24) {
                x[i] -= w + 48;
            } else if (x[i] < -24) {
                x[i] += w + 48;
            }
            float amp = (5f + 11f * zi) * inten;
            float sx = x[i] + (float) Math.sin(clock * freq[i] + phase[i]) * amp;
            float size = (1f + 2.6f * zi) * s.snowSize;
            // flakes fade in at the top and out at the very bottom
            float edge = Math.min(1f, Math.min((y[i] + 4f) / 24f, (h + 6f - y[i]) / 18f));
            float al = (0.25f + 0.75f * zi) * s.snowAlpha * baseA * vis * Math.max(0f, edge);
            if (al < 0.02f) continue;
            int col = ((int) (Math.min(1f, al) * 255f) << 24) | baseRgb;
            int ix = Math.round(sx), iy = Math.round(y[i]);
            if (size < 2.4f) {
                int sz = size < 1.5f ? 1 : 2;
                g.fill(ix, iy, ix + sz, iy + sz, col);
            } else if (size < 3.8f) {
                // small round flake
                int r = Math.round(size * 0.5f);
                g.fill(ix - r, iy - r + 1, ix + r + 1, iy + r, col);
                g.fill(ix - r + 1, iy - r, ix + r, iy + r + 1, col);
            } else {
                // a crystal: a cross with diagonal tips
                int r = Math.round(size * 0.9f);
                int arm = (col & 0xFFFFFF) | (((int) (Math.min(1f, al) * 235f)) << 24);
                g.fill(ix - r, iy, ix + r + 1, iy + 1, arm);
                g.fill(ix, iy - r, ix + 1, iy + r + 1, arm);
                int d = Math.max(1, r * 2 / 3);
                for (int k = 1; k <= d; k++) {
                    g.fill(ix - k, iy - k, ix - k + 1, iy - k + 1, arm);
                    g.fill(ix + k, iy - k, ix + k + 1, iy - k + 1, arm);
                    g.fill(ix - k, iy + k, ix - k + 1, iy + k + 1, arm);
                    g.fill(ix + k, iy + k, ix + k + 1, iy + k + 1, arm);
                }
                g.fill(ix, iy, ix + 1, iy + 1, (col & 0xFFFFFF) | 0xFF000000);
            }
            if (glow && zi > 0.45f && glowBudget > 0) {
                glowBudget--;
                int gr = Math.round(size * 2.6f);
                int ga = (int) (Math.min(1f, al) * 70f);
                Ui.glow(g, ix - gr, iy - gr, gr * 2, gr * 2, (ga << 24) | baseRgb);
            }
        }
        if (resized) lastNanos = n;
    }
}
