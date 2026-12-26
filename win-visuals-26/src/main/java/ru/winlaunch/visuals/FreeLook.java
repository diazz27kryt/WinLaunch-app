package ru.winlaunch.visuals;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Freelook. While it is on, the mouse (or the touch look control) turns only the camera; the player keeps
 * the direction it had and keeps walking straight. It changes the view only: nothing is sent to the server
 * and the player's own aim is not touched.
 */
public final class FreeLook {
    private FreeLook() {}

    /** Pretends the key is held (used by the in-CI game test, which cannot press keys). */
    public static boolean testHold;
    private static boolean active;
    private static boolean toggled;
    private static float yaw;
    private static float pitch;
    /** The camera the player had before freelook switched to the third-person view; null when it was not changed. */
    private static CameraType restore;

    public static boolean active() {
        return active;
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    /** Called every client tick. */
    public static void tick(Minecraft mc, VisualsConfig cfg, KeyMapping key) {
        boolean want = false;
        if (cfg.enabled && cfg.freeLook && mc.player != null && mc.gui.screen() == null) {
            if (cfg.freeLookMode == VisualsConfig.FreeLookMode.TOGGLE) {
                while (key.consumeClick()) toggled = !toggled;
                want = toggled;
            } else {
                while (key.consumeClick()) { }
                toggled = false;
                want = key.isDown();
            }
        } else {
            while (key.consumeClick()) { }
            toggled = false;
        }
        want |= testHold && mc.player != null && mc.gui.screen() == null;
        if (want && !active) begin(mc, cfg);
        else if (!want && active) end(mc);
    }

    /** Starts freelook with the camera where the player is looking. */
    public static void begin(Minecraft mc, VisualsConfig cfg) {
        LocalPlayer player = mc.player;
        if (player == null) return;
        yaw = player.getYRot();
        pitch = player.getXRot();
        active = true;
        restore = null;
        if (cfg.freeLookThird && mc.options.getCameraType().isFirstPerson()) {
            restore = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    public static void end(Minecraft mc) {
        active = false;
        if (restore != null) {
            mc.options.setCameraType(restore);
            restore = null;
        }
    }

    /** Mouse movement while freelook is on: the same scaling the game uses for the player. */
    public static void turn(double yRot, double xRot) {
        yaw += (float) yRot * 0.15f;
        pitch = Math.max(-90f, Math.min(90f, pitch + (float) xRot * 0.15f));
    }

    /** Leaving the world: forget everything. */
    public static void reset() {
        active = false;
        toggled = false;
        restore = null;
    }
}
