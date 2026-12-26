package ru.winlaunch.visuals.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Smooth glass shapes and Inter text for the HUD, the same look as the menu (no pixel steps). */
public final class HudKit {
    private HudKit() {}

    private static final Style INTER = Style.EMPTY.withFont(
        new FontDescription.Resource(Identifier.fromNamespaceAndPath("winvisuals", "inter")));
    /** The atlas is drawn at twice the size, so every scale is halved. */
    private static final float FS = 0.5f;

    private static Component inter(String s) {
        return Component.literal(s).setStyle(INTER);
    }

    public static int textWidth(String s, float sc) {
        return (int) Math.ceil(Minecraft.getInstance().font.width(inter(s)) * sc * FS);
    }

    public static void text(GuiGraphicsExtractor g, String s, int x, int y, int color, float sc) {
        if (s == null || s.isEmpty() || (color >>> 24) < 6) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(sc * FS, sc * FS);
        g.drawString(Minecraft.getInstance().font, inter(s), 0, 0, color, false);
        g.pose().popMatrix();
    }

    /** Text height of one line at the given scale, used to centre it. */
    public static int textY(int boxH, float sc) {
        return Math.round((boxH - 8 * sc) / 2f);
    }

    public static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        Ui.panel(g, Ui.FILL, x, y, w, h, r, color);
    }

    public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        Ui.panel(g, Ui.STROKE, x, y, w, h, r, color);
    }

    public static void glow(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        Ui.glow(g, x, y, w, h, color);
    }

    /** Dark frosted pill: soft shadow, body, a lighter sheen on the top half and a thin light edge. */
    public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int r = h / 2;
        glow(g, x - 6, y - 4, w + 12, h + 10, 0x30000000);
        fill(g, x, y, w, h, r, 0xD40B0D14);
        fill(g, x + 1, y + 1, w - 2, h / 2, r - 1, 0x0FFFFFFF);
        outline(g, x, y, w, h, r, 0x40FFFFFF);
    }

    public static void dot(GuiGraphicsExtractor g, int cx, int cy, int color) {
        fill(g, cx - 1, cy - 1, 2, 2, 1, color);
    }

    public static void image(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int texW, int texH, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, w, h, texW, texH, texW, texH, color);
    }
}
