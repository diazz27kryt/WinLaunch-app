package ru.winlaunch.visuals.mixin;

import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.winlaunch.visuals.VisualsConfig;

/** Screen stretch: the world is projected for a narrower aspect ratio and fills the whole screen. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Shadow
    @org.spongepowered.asm.mixin.Final
    private CrossFrameResourcePool resourcePool;

    /** Motion blur runs right after the world is drawn, before the interface, so it never blurs menus or the HUD. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
    private void winvisuals$motionBlur(net.minecraft.client.DeltaTracker delta, boolean tick, CallbackInfo ci) {
        ru.winlaunch.visuals.MotionBlur.apply(this.resourcePool);
    }

    @Inject(method = "getProjectionMatrix", at = @At("RETURN"))
    private void winvisuals$stretch(float fov, CallbackInfoReturnable<Matrix4f> cir) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || cfg.stretch == VisualsConfig.Stretch.OFF) return;
        var window = Minecraft.getInstance().getWindow();
        float real = (float) window.getWidth() / Math.max(1, window.getHeight());
        // Never below 1: the option can only narrow the view, not show more than the normal game does.
        float factor = Math.max(1f, real / cfg.stretch.ratio);
        Matrix4f m = cir.getReturnValue();
        m.m00(m.m00() * factor);
    }
}
