package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The layer drawn over a menu screen: the falling snow and the Christmas cursor. */
final class XmasFx {
    private XmasFx() {}

    /** Draw last in a frame, in screen coordinates (outside any scaling of the menu). */
    static void overlay(GuiGraphicsExtractor g, int w, int h, int mouseX, int mouseY, float vis) {
        SnowFx.render(g, w, h, vis);
        XmasCursor.render(g, mouseX, mouseY, vis);
    }

    /** The menu closed: stop drawing, give the pointer back, forget the theme preview. */
    static void close() {
        SnowFx.release();
        XmasCursor.release();
        XmasThemes.clearPreview();
    }
}
