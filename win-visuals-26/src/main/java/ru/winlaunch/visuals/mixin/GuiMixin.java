package ru.winlaunch.visuals.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.Crosshair;
import ru.winlaunch.visuals.VisualsConfig;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void winvisuals$colorGrade(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || mc.player == null || mc.gui.screen() != null) return;

        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        if (cfg.colorTemperature == VisualsConfig.ColorTemperature.WARM) {
            graphics.fill(0, 0, width, height, 0x10FF9A48);
        } else if (cfg.colorTemperature == VisualsConfig.ColorTemperature.COOL) {
            graphics.fill(0, 0, width, height, 0x100C78F2);
        }

        // Cheap translucent tint: no framebuffer, shader program, or extra render pass.
        float desaturation = 1f - cfg.colorSaturation;
        if (desaturation > 0.001f) {
            int alpha = Math.min(36, Math.round(desaturation * 72f));
            graphics.fill(0, 0, width, height, (alpha << 24) | 0x00808080);
        }
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void winvisuals$crosshair(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (Crosshair.render(graphics)) ci.cancel();
    }
}
