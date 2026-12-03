package ru.winlaunch.visuals.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.FreeLook;

/** Freelook: mouse movement turns the camera instead of the local player. */
@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void winvisuals$freeLook(double yRot, double xRot, CallbackInfo ci) {
        if (FreeLook.active() && (Object) this instanceof LocalPlayer) {
            FreeLook.turn(yRot, xRot);
            ci.cancel();
        }
    }
}
