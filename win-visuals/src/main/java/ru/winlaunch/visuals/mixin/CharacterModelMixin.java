package ru.winlaunch.visuals.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.model.CharacterModel;

/** Draws the chosen character model in place of the player's own body. */
@Mixin(LivingEntityRenderer.class)
public class CharacterModelMixin {
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true)
    private void winvisuals$character(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state,
                                      @Local(argsOnly = true) PoseStack pose,
                                      @Local(argsOnly = true) SubmitNodeCollector collector) {
        if (CharacterModel.render(state, pose, collector)) ci.cancel();
    }
}
