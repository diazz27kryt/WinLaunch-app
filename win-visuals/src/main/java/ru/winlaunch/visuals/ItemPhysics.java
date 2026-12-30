package ru.winlaunch.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.phys.AABB;

/** Dropped items lie on the ground, and tumble only while they fly. Drawing only. */
public final class ItemPhysics {
    private ItemPhysics() {}

    /** Added to the item's render state by a mixin. */
    public interface State {
        boolean winvisuals$grounded();

        void winvisuals$grounded(boolean value);
    }

    private static long drawn;

    public static long drawn() {
        return drawn;
    }

    public static boolean active() {
        VisualsConfig cfg = VisualsConfig.get();
        return cfg.enabled && cfg.itemPhysics;
    }

    public static void place(PoseStack pose, ItemEntityRenderState state) {
        drawn++;
        AABB box = state.item.getModelBoundingBox();
        // A random but steady heading, so a pile does not look stamped.
        float yaw = state.bobOffset;
        // Flat sprites are thin; block models are not and keep standing on their base.
        boolean sprite = box.getZsize() <= 0.1;
        if (!((State) state).winvisuals$grounded()) {
            pose.translate(0f, 0.2f, 0f);
            pose.mulPose(Axis.YP.rotation(yaw));
            pose.mulPose(Axis.XP.rotation(state.ageInTicks * 0.35f));
        } else if (sprite) {
            // Lifted a little more than the half thickness: the copies of a stack spread downwards too.
            pose.translate(0f, (float) box.maxZ + 0.03f, 0f);
            pose.mulPose(Axis.YP.rotation(yaw));
            pose.mulPose(Axis.XP.rotationDegrees(90f));
        } else {
            pose.translate(0f, -(float) box.minY + 0.002f, 0f);
            pose.mulPose(Axis.YP.rotation(yaw));
        }
    }
}
