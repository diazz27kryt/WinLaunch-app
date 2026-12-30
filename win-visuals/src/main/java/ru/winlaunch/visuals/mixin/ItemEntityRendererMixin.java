package ru.winlaunch.visuals.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.ItemPhysics;

@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {
    private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;"
        + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
        + "Lnet/minecraft/client/renderer/state/CameraRenderState;)V";

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
        at = @At("TAIL"))
    private void winvisuals$ground(ItemEntity entity, ItemEntityRenderState state, float partialTick, CallbackInfo ci) {
        ((ItemPhysics.State) state).winvisuals$grounded(entity.onGround() || entity.isInWater());
    }

    // Vanilla lifts the item and bobs it up and down.
    @Redirect(method = SUBMIT, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
    private void winvisuals$rest(PoseStack pose, float x, float y, float z,
                                 ItemEntityRenderState state, PoseStack stack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (ItemPhysics.active()) ItemPhysics.place(pose, state);
        else pose.translate(x, y, z);
    }

    // Vanilla spins it; the flat pose is already set above.
    @Redirect(method = SUBMIT, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V"))
    private void winvisuals$noSpin(PoseStack pose, Quaternionfc spin) {
        if (!ItemPhysics.active()) pose.mulPose(spin);
    }
}
