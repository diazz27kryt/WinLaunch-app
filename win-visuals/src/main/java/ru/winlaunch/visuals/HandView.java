package ru.winlaunch.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.world.InteractionHand;

/**
 * Module "hands" (off by default): where the held item sits on the screen and how its swing looks. Purely a change of
 * the first person picture; attack timing, reach and what is sent to the server stay as they are.
 */
public final class HandView {
    private HandView() {}

    private static int applied;

    /** How many times the change was applied (used by the game test). */
    public static int applied() {
        return applied;
    }

    /**
     * Transforms the pose before the game draws one arm. {@code side} is 1 for the arm on the right of the screen
     * and -1 for the left one.
     */
    public static void apply(PoseStack pose, InteractionHand hand, float side, float swing) {
        VisualsConfig c = VisualsConfig.get();
        if (!c.enabled) return;
        if (c.miniItems) {
            // Smaller item and arm, around the place where the item is held.
            float qx = side * 0.56f, qy = -0.52f, qz = -0.72f;
            pose.translate(qx, qy, qz);
            pose.scale(c.miniSize, c.miniSize, c.miniSize);
            pose.translate(-qx, -qy, -qz);
        }
        if (!c.handView) return;
        applied++;
        pose.translate(side * c.handX * 0.04f, c.handY * 0.04f, c.handZ * 0.05f);
        // Turn and scale around the place where the item is held, not around the eye.
        float px = side * 0.56f, py = -0.52f, pz = -0.72f;
        pose.translate(px, py, pz);
        pose.mulPose(Axis.ZP.rotationDegrees(side * c.handTilt));
        pose.scale(c.handSize, c.handSize, c.handSize);
        if (hand == InteractionHand.MAIN_HAND && swing > 0f) swing(pose, c, side, swing);
        pose.translate(-px, -py, -pz);
    }

    /** The extra movement of a swing; it starts and ends at rest. */
    private static void swing(PoseStack pose, VisualsConfig c, float side, float swing) {
        float k = c.swingPower;
        float wave = (float) Math.sin(Math.sqrt(swing) * Math.PI);
        switch (c.swingStyle) {
            case SPIN -> pose.mulPose(Axis.XP.rotationDegrees(-360f * swing * swing * (3f - 2f * swing)));
            case CHOP -> {
                pose.translate(0f, 0.22f * wave * k, 0f);
                pose.mulPose(Axis.XP.rotationDegrees(-25f * wave * k));
            }
            case STAB -> {
                pose.translate(-side * 0.04f * wave * k, 0.14f * wave * k, -0.3f * wave * k);
                pose.mulPose(Axis.XP.rotationDegrees(-12f * wave * k));
            }
            case SWEEP -> {
                pose.translate(side * 0.08f * wave * k, 0.2f * wave * k, -0.08f * wave * k);
                pose.mulPose(Axis.ZP.rotationDegrees(side * 30f * wave * k));
            }
            default -> { }
        }
    }
}
