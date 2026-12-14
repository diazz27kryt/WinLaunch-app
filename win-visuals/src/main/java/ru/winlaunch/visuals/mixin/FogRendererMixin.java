package ru.winlaunch.visuals.mixin;

import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.winlaunch.visuals.VisualsConfig;

import java.nio.ByteBuffer;

/**
 * The player's own fog: the colour and the distance where the world fades out completely. Only the plain
 * air fog is replaced, and only when it would let the player see further, so water, lava, snow and the
 * darkness and blindness effects keep their own fog.
 */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Shadow
    protected abstract void updateBuffer(ByteBuffer buffer, int offset, Vector4f color, float envStart, float envEnd,
                                         float renderStart, float renderEnd, float skyEnd, float cloudEnd);

    @Redirect(method = "setupFog", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
    private void winvisuals$fogBuffer(FogRenderer self, ByteBuffer buffer, int offset, Vector4f color, float envStart,
                                      float envEnd, float renderStart, float renderEnd, float skyEnd, float cloudEnd) {
        VisualsConfig cfg = VisualsConfig.get();
        float end = cfg.fogDistance;
        if (cfg.enabled && cfg.fog && end < envEnd && end < renderEnd) {
            float start = end * 0.2f;
            Vector4f own = ownColor(cfg);
            this.updateBuffer(buffer, offset, own, Math.min(envStart, start), end, Math.min(renderStart, start), end,
                Math.min(skyEnd, end * 1.5f), Math.min(cloudEnd, end * 1.5f));
            return;
        }
        this.updateBuffer(buffer, offset, color, envStart, envEnd, renderStart, renderEnd, skyEnd, cloudEnd);
    }

    /** The colour the sky is cleared to, so the far edge of the fog matches the background. */
    @Inject(method = "setupFog", at = @At("RETURN"), cancellable = true)
    private void winvisuals$fogColor(CallbackInfoReturnable<Vector4f> cir) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.fog) return;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        // only in open air: leave water, lava and snow to the game
        if (mc.gameRenderer == null || mc.gameRenderer.getMainCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) return;
        if (cfg.fogDistance >= mc.options.getEffectiveRenderDistance() * 16f) return;
        cir.setReturnValue(ownColor(cfg));
    }

    private static Vector4f ownColor(VisualsConfig cfg) {
        int rgb = Integer.parseInt(cfg.fogColor.replace("#", ""), 16);
        return new Vector4f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, 1f);
    }
}
