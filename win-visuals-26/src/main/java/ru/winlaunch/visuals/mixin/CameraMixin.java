package ru.winlaunch.visuals.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ru.winlaunch.visuals.FreeLook;

/** Freelook: the camera uses its own angles instead of the player's. */
@Mixin(Camera.class)
public class CameraMixin {
    @ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float winvisuals$yaw(float yRot) {
        return FreeLook.active() ? FreeLook.yaw() : yRot;
    }

    @ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float winvisuals$pitch(float xRot) {
        return FreeLook.active() ? FreeLook.pitch() : xRot;
    }
}
