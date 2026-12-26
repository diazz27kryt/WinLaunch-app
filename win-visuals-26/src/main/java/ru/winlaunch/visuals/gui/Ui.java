package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Small drawing helpers shared by the waypoint screens (rounded glass panels and icons). */
final class Ui {
    private Ui() {}

    static final Identifier FILL = tex("round_fill");
    static final Identifier STROKE = tex("round_stroke");
    static final Identifier GLOW = tex("glow");

    static final int TEXT = 0xFFF5F5F7;
    static final int TEXT_DIM = 0xFF9A9AA6;
    static final int ACCENT = 0xFF9B6BFF;

    static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath("winvisuals", "textures/gui/" + name + ".png");
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static int a(int argb, float alpha) {
        int na = Math.max(0, Math.min(255, (int) ((argb >>> 24) * alpha)));
        return (na << 24) | (argb & 0xFFFFFF);
    }

    static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int color) {
        if ((color >>> 24) < 4) return;
        g.blit(RenderPipelines.GUI_TEXTURED, tex("icon_" + name), x, y, 0f, 0f, size, size, 64, 64, 64, 64, color);
    }

    static void glow(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if ((color >>> 24) < 3) return;
        g.blit(RenderPipelines.GUI_TEXTURED, GLOW, x, y, 0f, 0f, w, h, 64, 64, 64, 64, color);
    }

    /** Nine-slice draw of a rounded-rect texture (24 px corners in a 64 px texture), tinted by colour. */
    static void panel(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int r, int color) {
        if ((color >>> 24) < 3 || w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        final int c = 24, t = 64, m = t - 2 * c;
        var p = RenderPipelines.GUI_TEXTURED;
        g.blit(p, tex, x, y, 0f, 0f, r, r, c, c, t, t, color);
        g.blit(p, tex, x + w - r, y, (float) (t - c), 0f, r, r, c, c, t, t, color);
        g.blit(p, tex, x, y + h - r, 0f, (float) (t - c), r, r, c, c, t, t, color);
        g.blit(p, tex, x + w - r, y + h - r, (float) (t - c), (float) (t - c), r, r, c, c, t, t, color);
        if (w > 2 * r) {
            g.blit(p, tex, x + r, y, (float) c, 0f, w - 2 * r, r, m, c, t, t, color);
            g.blit(p, tex, x + r, y + h - r, (float) c, (float) (t - c), w - 2 * r, r, m, c, t, t, color);
        }
        if (h > 2 * r) {
            g.blit(p, tex, x, y + r, 0f, (float) c, r, h - 2 * r, c, m, t, t, color);
            g.blit(p, tex, x + w - r, y + r, (float) (t - c), (float) c, r, h - 2 * r, c, m, t, t, color);
        }
        if (w > 2 * r && h > 2 * r) {
            g.blit(p, tex, x + r, y + r, (float) c, (float) c, w - 2 * r, h - 2 * r, m, m, t, t, color);
        }
    }

    /** A glass button: dark fill, light outline, brighter when hovered. */
    static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hot, int accent) {
        panel(g, FILL, x, y, w, h, 8, hot ? 0xCC2A2A36 : 0xAA14141C);
        panel(g, STROKE, x, y, w, h, 8, accent != 0 ? accent : (hot ? 0xAAFFFFFF : 0x55FFFFFF));
    }
}
