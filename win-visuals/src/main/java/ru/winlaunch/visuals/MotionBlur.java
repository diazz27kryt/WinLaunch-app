package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;

/**
 * Motion blur while the camera turns fast. The blur is a post-effect pass over the finished world
 * picture; its length is picked from a few prepared strengths by how fast the camera turns.
 */
public final class MotionBlur {
    /** Camera turn per frame (degrees) at which each of the four strengths starts. */
    private static final float[] STEPS = {1.2f, 3.5f, 8f, 15f};

    private static float lastYaw, lastPitch, yawSpeed, pitchSpeed;
    private static boolean primed;
    private static long applied = 0;
    /** Test hook: when non-null, this chain name is used instead of the measured one. */
    public static String forced = null;

    private MotionBlur() {}

    /** Times the blur pass ran since start (used by the game test). */
    public static long applied() {
        return applied;
    }

    public static void countApplied() {
        applied++;
    }

    /** Call once per frame. Returns the post-effect id to run, or null for no blur this frame. */
    public static Identifier choose(Minecraft mc, VisualsConfig cfg) {
        LocalPlayer p = mc.player;
        if (p == null) {
            primed = false;
            return null;
        }
        float yaw = p.getYRot(), pitch = p.getXRot();
        if (!primed) {
            lastYaw = yaw;
            lastPitch = pitch;
            primed = true;
        }
        float dy = Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - lastYaw));
        float dp = Math.abs(pitch - lastPitch);
        lastYaw = yaw;
        lastPitch = pitch;
        // Smooth, so a single jerky frame does not flash the blur.
        yawSpeed = yawSpeed * 0.55f + dy * 0.45f;
        pitchSpeed = pitchSpeed * 0.55f + dp * 0.45f;
        if (forced != null) return Identifier.fromNamespaceAndPath("winvisuals", forced);
        boolean horizontal = yawSpeed >= pitchSpeed * 0.8f;
        float speed = (horizontal ? yawSpeed : pitchSpeed) * cfg.motionBlurStrength;
        int level = 0;
        for (int i = 0; i < STEPS.length; i++) if (speed >= STEPS[i]) level = i + 1;
        if (level == 0) return null;
        return Identifier.fromNamespaceAndPath("winvisuals", "blur_" + (horizontal ? "h" : "v") + level);
    }
}
