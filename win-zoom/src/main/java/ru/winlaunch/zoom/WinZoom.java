package ru.winlaunch.zoom;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Win Zoom controls:
 * - Hold Z: 2x
 * - While holding Z, press hotbar 1-9: 3x, 5x, then 6x through 12x.
 *
 * Hotbar key clicks are consumed while zooming, so the selected item slot
 * does not change. If multiple slot keys are pressed during one tick, the
 * highest numbered slot wins.
 */
public final class WinZoom implements ClientModInitializer {
    private static final double[] SLOT_ZOOM_LEVELS = {
        3.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0
    };

    // Applied once per client tick, not once per FOV/render call.
    private static final double SMOOTHING = 0.45;
    private static final double SNAP_EPSILON = 0.001;

    private static KeyMapping zoomKey;
    private static double target = 1.0;
    private static double previous = 1.0;
    private static double current = 1.0;
    private static double selectedLevel = 2.0;

    @Override
    public void onInitializeClient() {
        zoomKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winzoom.zoom",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Z,
            KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("winzoom", "main")
            )
        ));

        ClientTickEvents.START_CLIENT_TICK.register(WinZoom::handleInput);
        ClientTickEvents.END_CLIENT_TICK.register(client -> updateZoom());
    }

    private static void handleInput(Minecraft client) {
        boolean zooming = client.screen == null
            && client.player != null
            && zoomKey.isDown();

        if (!zooming) {
            target = 1.0;
            selectedLevel = 2.0;
            return;
        }

        KeyMapping[] hotbar = client.options.keyHotbarSlots;
        int availableSlots = Math.min(hotbar.length, SLOT_ZOOM_LEVELS.length);

        for (int slot = 0; slot < availableSlots; slot++) {
            while (hotbar[slot].consumeClick()) {
                selectedLevel = SLOT_ZOOM_LEVELS[slot];
            }
        }

        target = selectedLevel;
    }

    private static void updateZoom() {
        previous = current;
        current += (target - current) * SMOOTHING;

        if (Math.abs(target - current) < SNAP_EPSILON) {
            current = target;
        }
    }

    /**
     * Interpolated zoom factor for the current rendered frame.
     * 1.0 means no zoom. This method is read-only and safe to call more than
     * once during a frame.
     */
    public static double factor(float partialTick) {
        float progress = Float.isFinite(partialTick)
            ? Math.max(0.0F, Math.min(1.0F, partialTick))
            : 1.0F;

        return previous + (current - previous) * progress;
    }
}
