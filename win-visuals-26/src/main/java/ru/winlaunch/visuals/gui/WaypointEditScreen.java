package ru.winlaunch.visuals.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.Waypoints;
import ru.winlaunch.visuals.Waypoints.Waypoint;

import static ru.winlaunch.visuals.gui.Ui.*;

/** Edits one waypoint: name, coordinates, colour, visibility. */
public class WaypointEditScreen extends Screen {
    private final Screen parent;
    private final Waypoint wp;
    private EditBox nameBox, xBox, yBox, zBox;
    private Button visibleButton;

    public WaypointEditScreen(Screen parent, Waypoint wp) {
        super(Component.literal("Waypoint"));
        this.parent = parent;
        this.wp = wp;
    }

    private static String t(String key) {
        return I18n.get("winvisuals.gui.wp." + key);
    }

    private int pw() {
        return Math.min(width - 16, 280);
    }

    private int px() {
        return (width - pw()) / 2;
    }

    private int py() {
        return Math.max(4, (height - 182) / 2);
    }

    @Override
    protected void init() {
        int x = px() + 10, w = pw() - 20, y = py() + 34;
        nameBox = new EditBox(font, x, y, w, 18, Component.literal(t("name")));
        nameBox.setMaxLength(24);
        nameBox.setValue(wp.name);
        addRenderableWidget(nameBox);

        int cw = (w - 8) / 3;
        xBox = coord(x, y + 34, cw, wp.x);
        yBox = coord(x + cw + 4, y + 34, cw, wp.y);
        zBox = coord(x + 2 * (cw + 4), y + 34, cw, wp.z);

        int by = y + 60;
        int half = (w - 4) / 2;
        addRenderableWidget(Button.builder(Component.literal(t("here")), b -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                xBox.setValue(String.valueOf((int) Math.floor(mc.player.getX())));
                yBox.setValue(String.valueOf((int) Math.floor(mc.player.getY())));
                zBox.setValue(String.valueOf((int) Math.floor(mc.player.getZ())));
            }
        }).bounds(x, by, half, 18).build());
        addRenderableWidget(Button.builder(Component.literal(t("color")), b -> {
            apply();
            minecraft.setScreenAndShow(new ColorPickerScreen(this, () -> wp.color, v -> {
                wp.color = v;
                Waypoints.save();
            }));
        }).bounds(x + half + 4, by, half, 18).build());
        visibleButton = Button.builder(Component.literal(visibleLabel()), b -> {
            wp.visible = !wp.visible;
            b.setMessage(Component.literal(visibleLabel()));
        }).bounds(x, by + 22, w, 18).build();
        addRenderableWidget(visibleButton);
        int next = by + 44;
        if (VisualsConfig.get().wpScreenshot) {
            addRenderableWidget(Button.builder(Component.literal(t("retake")), b -> {
                apply();
                Minecraft mc = Minecraft.getInstance();
                mc.setScreenAndShow(null);
                Waypoints.requestShot(wp, () -> mc.setScreenAndShow(new WaypointEditScreen(parent, wp)));
            }).bounds(x, next, w, 18).build());
            next += 22;
        }
        addRenderableWidget(Button.builder(Component.literal(t("save")), b -> onClose())
            .bounds(x, next, w, 18).build());
        setInitialFocus(nameBox);
    }

    private EditBox coord(int x, int y, int w, int value) {
        EditBox box = new EditBox(font, x, y, w, 18, Component.literal(""));
        box.setMaxLength(9);
        box.setFilter(s -> s.matches("-?\\d*"));
        box.setValue(String.valueOf(value));
        addRenderableWidget(box);
        return box;
    }

    private String visibleLabel() {
        return t(wp.visible ? "visible" : "hidden");
    }

    private static int parse(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void apply() {
        String n = nameBox.getValue().trim();
        if (!n.isEmpty()) wp.name = n;
        wp.x = parse(xBox.getValue(), wp.x);
        wp.y = parse(yBox.getValue(), wp.y);
        wp.z = parse(zBox.getValue(), wp.z);
        Waypoints.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(); int mouseY = g.mouseY(); float partialTick = g.partialTicks();
        g.fill(0, 0, width, height, 0xA0000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = g.mouseX(); int my = g.mouseY(); float pt = g.partialTicks();
        extractBackground(g);
        int x = px(), y = py(), w = pw();
        int ph = VisualsConfig.get().wpScreenshot ? 182 : 160;
        panel(g, FILL, x, y, w, ph, 10, 0xE00B0C12);
        panel(g, STROKE, x, y, w, ph, 10, 0x55FFFFFF);
        int rgb = VisualsConfig.hex(wp.color, 0x9B6BFF);
        Waypoints.diamond(g, x + 18, y + 16, 7, 0xFF000000 | rgb);
        g.text(font, t("edit"), x + 32, y + 12, TEXT, true);
        g.text(font, t("name"), x + 10, y + 26, TEXT_DIM, false);
        g.text(font, "X", xBox.getX() + 2, xBox.getY() - 10, TEXT_DIM, false);
        g.text(font, "Y", yBox.getX() + 2, yBox.getY() - 10, TEXT_DIM, false);
        g.text(font, "Z", zBox.getX() + 2, zBox.getY() - 10, TEXT_DIM, false);
        super.extractRenderState(g);
    }

    @Override
    public void onClose() {
        apply();
        minecraft.setScreenAndShow(parent);
    }
}
