package ru.winlaunch.autotool;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

final class SettingsScreen extends Screen {
    private final Screen parent;
    private final Config cfg;
    private int row;

    SettingsScreen(Screen parent, Config cfg) {
        super(Component.literal("Win AutoTool"));
        this.parent = parent;
        this.cfg = cfg;
    }

    @Override
    protected void init() {
        row = 0;
        add(() -> tr("enabled") + ": " + onOff(cfg.enabled), () -> cfg.enabled = !cfg.enabled);
        add(() -> tr("restore") + ": " + onOff(cfg.restoreSlot), () -> cfg.restoreSlot = !cfg.restoreSlot);
        add(() -> tr("switch_delay") + ": " + cfg.switchDelay, () -> cfg.switchDelay = (cfg.switchDelay + 1) % 11);
        add(() -> tr("restore_delay") + ": " + cfg.restoreDelay, () -> cfg.restoreDelay = (cfg.restoreDelay + 2) % 22);
        add(() -> tr("durability") + ": " + cfg.minDurability, () -> cfg.minDurability = (cfg.minDurability + 5) % 55);
        add(() -> tr("priority") + ": " + tr("priority." + cfg.priority.name().toLowerCase(java.util.Locale.ROOT)),
            () -> cfg.priority = Config.Priority.values()[(cfg.priority.ordinal() + 1) % Config.Priority.values().length]);
        add(() -> tr("done"), this::onClose);
    }

    private void add(Supplier<String> label, Runnable action) {
        int y = 30 + row++ * 22;
        addRenderableWidget(Button.builder(Component.literal(label.get()), b -> {
            action.run();
            b.setMessage(Component.literal(label.get()));
        }).bounds(width / 2 - 110, y, 220, 20).build());
    }

    private static String tr(String key) {
        return Component.translatable("winautotool." + key).getString();
    }

    private static String onOff(boolean value) {
        return tr(value ? "on" : "off");
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        cfg.save();
        minecraft.setScreen(parent);
    }
}
