package ru.winlaunch.browser;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Press B to open the in-game browser (a page rendered by the phone's WebView, see WinBrowserNative). */
public class WinBrowser implements ClientModInitializer {
    private static KeyMapping openKey;

    @Override
    public void onInitializeClient() {
        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winbrowser.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("winbrowser", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(Minecraft mc) {
        while (openKey.consumeClick()) {
            if (mc.screen == null && mc.player != null) mc.setScreen(new BrowserScreen());
        }
    }
}
