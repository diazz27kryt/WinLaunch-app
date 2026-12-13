package ru.winlaunch.visuals.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.MotionBlur;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.winlaunch.visuals.VisualsConfig;

/** Screen stretch: the world is projected for a narrower aspect ratio and fills the whole screen. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Shadow @Final private CrossFrameResourcePool resourcePool;

    /** Motion blur: one post-effect pass over the finished world, before the HUD is drawn. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
    private void winvisuals$motionBlur(CallbackInfo ci) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.motionBlur) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Identifier id = MotionBlur.choose(mc, cfg);
        if (id == null) return;
        PostChain chain = mc.getShaderManager().getPostChain(id, LevelTargetBundle.MAIN_TARGETS);
        if (chain != null) {
            chain.process(mc.getMainRenderTarget(), this.resourcePool);
            MotionBlur.countApplied();
        }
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
