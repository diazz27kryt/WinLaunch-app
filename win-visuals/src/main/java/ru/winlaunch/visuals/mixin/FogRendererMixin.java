package ru.winlaunch.visuals.mixin;

import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.winlaunch.visuals.FogFx;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Vector4f winvisuals$color(Vector4f orig) {
        return FogFx.color(orig);
    }

    @ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float winvisuals$envStart(float orig) {
        return FogFx.distance(orig, false);
    }

    @ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float winvisuals$envEnd(float orig) {
        return FogFx.distance(orig, true);
    }

    @ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private float winvisuals$rdStart(float orig) {
        return FogFx.limitStart(orig);
    }

    @ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float winvisuals$rdEnd(float orig) {
        return FogFx.limitEnd(orig, 1f);
    }

    @ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private float winvisuals$skyEnd(float orig) {
        return FogFx.limitEnd(orig, 1f);
    }

    @ModifyVariable(method = "updateBuffer", at = @At("HEAD"), argsOnly = true, ordinal = 5)
    private float winvisuals$cloudEnd(float orig) {
        return FogFx.limitEnd(orig, 2.5f);
    }

    /** The sky clear colour is the colour returned by setupFog. */
    @Inject(method = "setupFog", at = @At("RETURN"), cancellable = true)
    private void winvisuals$sky(CallbackInfoReturnable<Vector4f> cir) {
        cir.setReturnValue(FogFx.color(cir.getReturnValue()));
    }
}
