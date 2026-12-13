package ru.winlaunch.visuals.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.winlaunch.visuals.Nametags;

/** Hides the vanilla name tag of players while the health plates are on. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "shouldShowName", at = @At("HEAD"), cancellable = true)
    private void winvisuals$hideName(Entity entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
        if (Nametags.replaces(entity)) cir.setReturnValue(false);
    }
}
