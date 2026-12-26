package ru.winlaunch.visuals.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.winlaunch.visuals.TitleWallpaper;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void winvisuals$begin(GuiGraphicsExtractor graphics, int mx, int my, float partial, CallbackInfo ci) {
        TitleWallpaper.setInTitle(true);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void winvisuals$end(GuiGraphicsExtractor graphics, int mx, int my, float partial, CallbackInfo ci) {
        TitleWallpaper.setInTitle(false);
        if (TitleWallpaper.active()) TitleWallpaper.drawUi(graphics, (TitleScreen) (Object) this, mx, my);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void winvisuals$click(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (TitleWallpaper.active() && event.button() == 0
            && TitleWallpaper.click((TitleScreen) (Object) this, event.x(), event.y())) {
            cir.setReturnValue(true);
        }
    }
}
