package ru.winlaunch.visuals.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.TitleWallpaper;

/** The wallpaper carries its own logo, so the vanilla one is skipped on the title screen. */
@Mixin(LogoRenderer.class)
public abstract class LogoRendererMixin {
    @Inject(method = "renderLogo(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IFI)V", at = @At("HEAD"), cancellable = true)
    private void winvisuals$logo(GuiGraphicsExtractor graphics, int width, float alpha, int y, CallbackInfo ci) {
        if (TitleWallpaper.inTitle()) ci.cancel();
    }
}
