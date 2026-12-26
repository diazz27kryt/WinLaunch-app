package ru.winlaunch.visuals.mixin;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.KillEffects;
import ru.winlaunch.visuals.TargetEsp;

/** Adds the Target ESP lines at the moment the level renderer gathers its per-frame 3D lines. */
@Mixin(DebugRenderer.class)
public abstract class DebugRendererMixin {
    @Inject(method = "emitGizmos", at = @At("TAIL"))
    private void winvisuals$targetEsp(Frustum frustum, double camX, double camY, double camZ, float partialTick,
                                      CallbackInfo ci) {
        TargetEsp.render(partialTick);
        KillEffects.render(partialTick);
        ru.winlaunch.visuals.LandingDecals.render(partialTick);
        ru.winlaunch.visuals.RibbonTrails.render(partialTick);
        ru.winlaunch.visuals.WorldExtras.render();
        ru.winlaunch.visuals.Waypoints.renderWorld(partialTick);
        ru.winlaunch.visuals.FriendHud.renderWorld(partialTick);
    }
}
