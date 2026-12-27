package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import ru.winlaunch.visuals.VisualsConfig;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Touch friendly colour picker: saturation/brightness square, hue strip, ready colours and recent ones. */
public class ColorPickerScreen extends Screen {
    private static final int W = 300, H = 190;
    private static final int SV_W = 130, SV_H = 100;
    private static final int CELL = 15;

    private final Screen parent;
    private final Consumer<String> set;
    private final VisualsConfig cfg = VisualsConfig.get();
    private final int[] grid = new int[48];
    private float hue, sat, val;
    private int dragging; // 0 nothing, 1 square, 2 hue strip

    public ColorPickerScreen(Screen parent, Supplier<String> get, Consumer<String> set) {
        super(Component.literal("Color"));
        this.parent = parent;
        this.set = set;
        fromRgb(VisualsConfig.hex(get.get(), 0xFFFFFF));
        // Five rows of hues at different strengths and one row from white to black.
        float[][] tones = {{0.30f, 1f}, {0.55f, 1f}, {0.85f, 1f}, {1f, 0.80f}, {1f, 0.55f}};
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 8; col++) {
                float h = new float[] {0f, 0.07f, 0.14f, 0.33f, 0.50f, 0.60f, 0.75f, 0.90f}[col];
                grid[row * 8 + col] = hsv(h, tones[row][0], tones[row][1]);
            }
        }
        for (int col = 0; col < 8; col++) grid[40 + col] = hsv(0f, 0f, 1f - col / 7f);
    }

    private static int hsv(float h, float s, float v) {
        return java.awt.Color.HSBtoRGB(h, s, v) & 0xFFFFFF;
    }

    private void fromRgb(int rgb) {
        float[] f = java.awt.Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
        hue = f[0];
        sat = f[1];
        val = f[2];
    }

    public int color() {
        return hsv(hue, sat, val);
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(); int mouseY = g.mouseY(); float partialTick = g.partialTicks();
        g.fill(0, 0, width, height, 0x90000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(); int mouseY = g.mouseY(); float partialTick = g.partialTicks();
        extractBackground(g);
        int x = left(), y = top();
        g.fill(x, y, x + W, y + H, 0xF20C0C0F);
        g.outline(x, y, W, H, 0x66FFFFFF);
        g.text(font, I18n.get("winvisuals.gui.picker.title"), x + 8, y + 7, 0xFFF5F5F7, true);

        int sx = x + 8, sy = y + 22;
        for (int i = 0; i < SV_W; i += 2) {
            g.fillGradient(sx + i, sy, sx + i + 2, sy + SV_H, 0xFF000000 | hsv(hue, (float) i / SV_W, 1f), 0xFF000000);
        }
        g.outline(sx + (int) (sat * (SV_W - 1)) - 3, sy + (int) ((1f - val) * (SV_H - 1)) - 3, 7, 7, 0xFFFFFFFF);

        int hy = sy + SV_H + 6;
        for (int i = 0; i < SV_W; i++) g.fill(sx + i, hy, sx + i + 1, hy + 14, 0xFF000000 | hsv((float) i / SV_W, 1f, 1f));
        g.outline(sx + (int) (hue * (SV_W - 1)) - 2, hy - 2, 5, 18, 0xFFFFFFFF);

        int py = hy + 20;
        g.fill(sx, py, sx + 40, py + 18, 0xFF000000 | color());
        g.text(font, String.format("#%06X", color()), sx + 48, py + 5, 0xFFF5F5F7, false);

        int gx = x + 150;
        for (int i = 0; i < grid.length; i++) {
            int cx = gx + (i % 8) * (CELL + 3), cy = sy + (i / 8) * (CELL + 2);
            g.fill(cx, cy, cx + CELL, cy + CELL, 0xFF000000 | grid[i]);
            if (grid[i] == color()) g.outline(cx - 1, cy - 1, CELL + 2, CELL + 2, 0xFFFFFFFF);
        }
        int ry = sy + 6 * (CELL + 2) + 4;
        g.text(font, I18n.get("winvisuals.gui.picker.recent"), gx, ry, 0xFF8E8E96, false);
        for (int i = 0; i < Math.min(8, cfg.recentColors.size()); i++) {
            int cx = gx + i * (CELL + 3);
            g.fill(cx, ry + 11, cx + CELL, ry + 11 + CELL, 0xFF000000 | VisualsConfig.hex(cfg.recentColors.get(i), 0));
        }

        button(g, x + W - 150, y + H - 24, 68, I18n.get("winvisuals.gui.picker.cancel"), mouseX, mouseY);
        button(g, x + W - 76, y + H - 24, 68, I18n.get("winvisuals.gui.picker.done"), mouseX, mouseY);
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + 18;
        g.fill(x, y, x + w, y + 18, hov ? 0xFF33333A : 0xFF1B1B20);
        g.outline(x, y, w, 18, 0x88FFFFFF);
        g.text(font, label, x + (w - font.width(label)) / 2, y + 5, 0xFFF5F5F7, false);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int x = left(), y = top(), sx = x + 8, sy = y + 22, hy = sy + SV_H + 6;
        if (in(mx, my, sx, sy, SV_W, SV_H)) dragging = 1;
        else if (in(mx, my, sx, hy - 3, SV_W, 20)) dragging = 2;
        if (dragging != 0) {
            pick(mx, my);
            return true;
        }
        int gx = x + 150;
        for (int i = 0; i < grid.length; i++) {
            if (in(mx, my, gx + (i % 8) * (CELL + 3) - 1, sy + (i / 8) * (CELL + 2) - 1, CELL + 3, CELL + 2)) {
                fromRgb(grid[i]);
                return true;
            }
        }
        int ry = sy + 6 * (CELL + 2) + 4;
        for (int i = 0; i < Math.min(8, cfg.recentColors.size()); i++) {
            if (in(mx, my, gx + i * (CELL + 3), ry + 11, CELL + 2, CELL)) {
                fromRgb(VisualsConfig.hex(cfg.recentColors.get(i), 0));
                return true;
            }
        }
        if (in(mx, my, x + W - 150, y + H - 24, 68, 18)) {
            onClose();
            return true;
        }
        if (in(mx, my, x + W - 76, y + H - 24, 68, 18)) {
            accept();
            return true;
        }
        return true;
    }

    /** Applies the picked colour and returns to the menu (also used by the game test). */
    public void accept() {
        String hex = String.format("%06X", color());
        cfg.recentColors.remove(hex);
        cfg.recentColors.add(0, hex);
        while (cfg.recentColors.size() > 8) cfg.recentColors.remove(cfg.recentColors.size() - 1);
        set.accept(hex);
        cfg.save();
        onClose();
    }

    private void pick(double mx, double my) {
        int sx = left() + 8, sy = top() + 22;
        float fx = (float) Math.max(0, Math.min(1, (mx - sx) / (SV_W - 1)));
        if (dragging == 1) {
            sat = fx;
            val = 1f - (float) Math.max(0, Math.min(1, (my - sy) / (SV_H - 1)));
        } else if (dragging == 2) {
            hue = Math.min(0.999f, fx);
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging != 0) pick(event.x(), event.y());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = 0;
        return true;
    }

    @Override
    public void onClose() {
        if (parent instanceof WinVisualsScreen menu) menu.refresh();
        minecraft.setScreenAndShow(parent);
    }
}
