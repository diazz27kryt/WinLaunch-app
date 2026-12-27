package ru.winlaunch.visuals.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import ru.winlaunch.visuals.Huds;
import ru.winlaunch.visuals.VisualsConfig;

/** Drag HUD panels with a finger; change the size and opacity of the selected one. */
public class HudEditorScreen extends Screen {
    private static final String[] BUTTONS = {"size-", "size+", "alpha-", "alpha+", "reset", "resetall", "done"};
    private static final int BW = 44;

    private final Screen parent;
    private final VisualsConfig cfg = VisualsConfig.get();
    private String selected = Huds.IDS[0];
    private boolean dragging;
    private double grabX, grabY;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(); int mouseY = g.mouseY(); float partialTick = g.partialTicks();
        g.fill(0, 0, width, height, 0x60000000);
    }

    private int buttonX(int i) {
        return width / 2 - 2 * (BW + 2) + (i % 4) * (BW + 2) + (i / 4) * (BW + 2) / 2;
    }

    private int buttonY(int i) {
        return barY() + (i / 4) * 20;
    }

    private int barY() {
        return height / 2 - 50;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(); int mouseY = g.mouseY(); float partialTick = g.partialTicks();
        extractBackground(g);
        for (String id : Huds.IDS) {
            int[] r = Huds.rect(id, width, height);
            VisualsConfig.HudLayout h = cfg.hud(id);
            boolean sel = id.equals(selected);
            g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], ((int) (190 * h.alpha) << 24) | 0x0B0E18);
            g.outline(r[0], r[1], r[2], r[3], sel ? 0xFFFFD54A : 0x99FFFFFF);
            String name = I18n.get("winvisuals.gui.hudname." + id);
            g.text(font, font.plainSubstrByWidth(name, Math.max(10, r[2] - 4)), r[0] + 3, r[1] + 3, 0xFFF5F5F7, false);
        }
        VisualsConfig.HudLayout h = cfg.hud(selected);
        String info = I18n.get("winvisuals.gui.hudname." + selected) + "  " + Math.round(h.scale * 100) + "% / "
            + Math.round(h.alpha * 100) + "%";
        g.text(font, I18n.get("winvisuals.gui.hudedit.hint"),
            (width - font.width(I18n.get("winvisuals.gui.hudedit.hint"))) / 2, barY() - 24, 0xFFB4B8C6, true);
        g.text(font, info, (width - font.width(info)) / 2, barY() - 12, 0xFFFFD54A, true);
        for (int i = 0; i < BUTTONS.length; i++) {
            int x = buttonX(i), y = buttonY(i);
            g.fill(x, y, x + BW, y + 18, 0xE01B1B20);
            g.outline(x, y, BW, 18, 0x88FFFFFF);
            String label = I18n.get("winvisuals.gui.hudedit." + BUTTONS[i]);
            g.text(font, label, x + (BW - font.width(label)) / 2, y + 5, 0xFFF5F5F7, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        for (int i = 0; i < BUTTONS.length; i++) {
            int x = buttonX(i), y = buttonY(i);
            if (mx >= x && mx < x + BW && my >= y && my < y + 18) {
                press(BUTTONS[i]);
                return true;
            }
        }
        for (String id : Huds.IDS) {
            int[] r = Huds.rect(id, width, height);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                selected = id;
                dragging = true;
                grabX = mx - r[0];
                grabY = my - r[1];
                return true;
            }
        }
        return true;
    }

    private void press(String button) {
        VisualsConfig.HudLayout h = cfg.hud(selected);
        switch (button) {
            case "size-" -> h.scale = Math.max(0.5f, h.scale - 0.1f);
            case "size+" -> h.scale = Math.min(2f, h.scale + 0.1f);
            case "alpha-" -> h.alpha = Math.max(0.2f, h.alpha - 0.1f);
            case "alpha+" -> h.alpha = Math.min(1f, h.alpha + 0.1f);
            case "reset" -> cfg.hudLayout.remove(selected);
            case "resetall" -> cfg.hudLayout.clear();
            default -> onClose();
        }
        cfg.save();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging) {
            int[] r = Huds.rect(selected, width, height);
            int[] base = Huds.base(selected, width, height);
            double nx = Math.max(0, Math.min(width - r[2], event.x() - grabX));
            double ny = Math.max(0, Math.min(height - r[3], event.y() - grabY));
            VisualsConfig.HudLayout h = cfg.hud(selected);
            h.x = (float) (nx - base[0]);
            h.y = (float) (ny - base[1]);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging) cfg.save();
        dragging = false;
        return true;
    }

    @Override
    public void onClose() {
        cfg.save();
        minecraft.setScreenAndShow(parent);
    }
}
