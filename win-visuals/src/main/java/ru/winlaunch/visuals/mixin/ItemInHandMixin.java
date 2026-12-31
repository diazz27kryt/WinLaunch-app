package ru.winlaunch.visuals.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.HandView;

/** Lets the "hands" module move the first person arm; the pose is restored on every way out. */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void winvisuals$before(CallbackInfo ci, @Local(argsOnly = true) AbstractClientPlayer player,
                                   @Local(argsOnly = true) InteractionHand hand,
                                   @Local(argsOnly = true, ordinal = 2) float swing,
                                   @Local(argsOnly = true) PoseStack pose) {
        pose.pushPose();
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        HandView.apply(pose, hand, arm == HumanoidArm.RIGHT ? 1f : -1f, swing);
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void winvisuals$after(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.popPose();
    }
}
