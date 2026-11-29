package ru.winlaunch.autotool;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AutoToolMod implements ClientModInitializer {
    static final Logger LOGGER = LoggerFactory.getLogger("winautotool");

    @Override
    public void onInitializeClient() {
        Config cfg = Config.load();
        ToolSwitcher switcher = new ToolSwitcher();
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("winautotool", "main"));
        // Unbound by default; assign it in the vanilla controls screen.
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winautotool.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (toggle.consumeClick()) {
                cfg.enabled = !cfg.enabled;
                cfg.save();
                if (mc.player != null) {
                    mc.player.displayClientMessage(Component.translatable(
                        cfg.enabled ? "winautotool.msg.on" : "winautotool.msg.off"), true);
                }
            }
            switcher.tick(mc, cfg);
        });

        // Settings are opened from the pause menu, which also works on touch screens.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
                Screens.getButtons(screen).add(Button.builder(Component.literal("AutoTool"),
                    b -> client.setScreen(new SettingsScreen(screen, cfg))).bounds(width - 96, 6, 90, 20).build());
            }
        });
    }
}
