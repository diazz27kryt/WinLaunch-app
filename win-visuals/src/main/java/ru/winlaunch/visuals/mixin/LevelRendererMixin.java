package ru.winlaunch.visuals.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.WorldExtras;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    /** The vanilla outline is replaced by the custom one when that option is on. */
    @Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void winvisuals$hideOutline(CallbackInfo ci) {
        if (WorldExtras.customOutline()) ci.cancel();
    }
}
