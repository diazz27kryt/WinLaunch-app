package ru.winlaunch.visuals.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.SplashRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.TitleWallpaper;

@Mixin(SplashRenderer.class)
public abstract class SplashRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void winvisuals$splash(GuiGraphicsExtractor graphics, int width, Font font, float alpha, CallbackInfo ci) {
        if (TitleWallpaper.inTitle()) ci.cancel();
    }
}
