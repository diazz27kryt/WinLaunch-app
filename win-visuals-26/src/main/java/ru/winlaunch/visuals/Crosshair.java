package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A configurable crosshair drawn in place of the vanilla one. It never moves or aims anything. */
public final class Crosshair {
    private Crosshair() {}

    private static long drawn = 0;

    public static long drawn() {
        return drawn;
    }

    /** Returns true when the vanilla crosshair must be hidden because this one was drawn. */
    public static boolean render(GuiGraphicsExtractor g) {
        VisualsConfig cfg = VisualsConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!cfg.enabled || !cfg.crosshair || mc.player == null || mc.player.isSpectator()
            || !mc.options.getCameraType().isFirstPerson()) {
            return false;
        }
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        long time = mc.level == null ? 0L : mc.level.getGameTime();
        int color = 0xFF000000 | Palette.pick(cfg.crosshairColorSource, cfg.crosshairColor, 0xFFFFFF, time, 0f);
        draw(g, cfg, cx, cy, color);
        // Keep the vanilla attack cooldown information as a small bar.
        float charge = mc.player.getAttackStrengthScale(0f);
        if (charge < 1f) {
            int y = cy + cfg.crosshairSize + cfg.crosshairGap + 4;
            g.fill(cx - 7, y, cx + 7, y + 2, 0x60000000);
            g.fill(cx - 7, y, cx - 7 + (int) (14 * charge), y + 2, color);
        }
        drawn++;
        return true;
    }

    private static void draw(GuiGraphicsExtractor g, VisualsConfig cfg, int cx, int cy, int color) {
        int len = cfg.crosshairSize, gap = cfg.crosshairGap, t = cfg.crosshairThickness;
        int h = t / 2;
        switch (cfg.crosshairStyle) {
            case CROSS, T_SHAPE -> {
                g.fill(cx - gap - len, cy - h, cx - gap, cy - h + t, color);
                g.fill(cx + gap + 1, cy - h, cx + gap + 1 + len, cy - h + t, color);
                g.fill(cx - h, cy + gap + 1, cx - h + t, cy + gap + 1 + len, color);
                if (cfg.crosshairStyle == VisualsConfig.CrosshairStyle.CROSS) {
                    g.fill(cx - h, cy - gap - len, cx - h + t, cy - gap, color);
                }
            }
            case DOT -> g.fill(cx - t, cy - t, cx + t, cy + t, color);
            case CIRCLE, SQUARE -> {
                int r = len + gap;
                if (cfg.crosshairStyle == VisualsConfig.CrosshairStyle.SQUARE) {
                    g.fill(cx - r, cy - r, cx + r + 1, cy - r + t, color);
                    g.fill(cx - r, cy + r + 1 - t, cx + r + 1, cy + r + 1, color);
                    g.fill(cx - r, cy - r + t, cx - r + t, cy + r + 1 - t, color);
                    g.fill(cx + r + 1 - t, cy - r + t, cx + r + 1, cy + r + 1 - t, color);
                } else {
                    for (int i = 0; i < 48; i++) {
                        double a = Math.PI * 2 * i / 48;
                        int x = cx + (int) Math.round(Math.cos(a) * r), y = cy + (int) Math.round(Math.sin(a) * r);
                        g.fill(x - h, y - h, x - h + t, y - h + t, color);
                    }
                }
                g.fill(cx, cy, cx + 1, cy + 1, color);
            }
        }
    }
}
