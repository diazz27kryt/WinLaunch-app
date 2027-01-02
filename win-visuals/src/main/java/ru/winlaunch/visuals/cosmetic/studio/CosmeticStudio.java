package ru.winlaunch.visuals.cosmetic.studio;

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
import ru.winlaunch.visuals.gui.CosmeticStudioScreen;

/** Entry point of Cosmetic Studio: its key, its button in the pause menu and the autosave. */
public final class CosmeticStudio implements ClientModInitializer {
    /** The render state drawn in the studio preview while "flying" is shown there; the world never sees it. */
    public static Object flyingPreview;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("winvisuals", "studio"));
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.cosmetic_studio", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                if (client.screen == null && client.player != null) client.setScreen(new CosmeticStudioScreen(null));
            }
            StudioConfig.tick();
        });
        // Touch screens have no keyboard: the pause menu gets a button.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
                Screens.getButtons(screen).add(Button.builder(Component.literal("Косметика"),
                    b -> client.setScreen(new CosmeticStudioScreen(screen))).bounds(6, 54, 90, 20).build());
            }
        });
    }
}
