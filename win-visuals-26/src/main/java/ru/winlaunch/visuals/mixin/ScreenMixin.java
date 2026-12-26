package ru.winlaunch.visuals.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.TitleWallpaper;

/** The wallpaper replaces the vanilla panorama behind the menus that are open without a world. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
    private void winvisuals$wallpaper(GuiGraphicsExtractor graphics, float partial, CallbackInfo ci) {
        if (!TitleWallpaper.active()) return;
        Screen self = (Screen) (Object) this;
        TitleWallpaper.drawBackground(graphics, self.width, self.height, self instanceof TitleScreen);
        ci.cancel();
    }
}
