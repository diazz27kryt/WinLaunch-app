package ru.winlaunch.visuals.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.visuals.VisualsConfig;

/**
 * Health nametags: the vanilla name plate (a dark rounded-looking box behind the text) gets a new text with a head
 * mark, the nick and a heart with the health. It only restyles the plate of players that already show a name.
 */
@Mixin(EntityRenderer.class)
public abstract class NametagMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void winvisuals$nametag(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || state.nameTag == null || !(entity instanceof Player player)) return;
        if (!cfg.nametags) {
            if (ru.winlaunch.visuals.Friends.is(player)) {
                state.nameTag = Component.literal("\u2605 ").withColor(ru.winlaunch.visuals.Friends.COLOR).append(state.nameTag);
            }
            return;
        }
        MutableComponent out = Component.empty();
        if (ru.winlaunch.visuals.Friends.is(player)) out.append(Component.literal("\u2605 ").withColor(ru.winlaunch.visuals.Friends.COLOR));
        if (cfg.nametagHead) out.append(Component.literal("☻ ").withColor(0xB48CFF));
        out.append(Component.literal(player.getGameProfile().name()).withColor(0xF5F5F7));
        if (cfg.nametagHealth) {
            float hp = ((LivingEntity) player).getHealth() + player.getAbsorptionAmount();
            out.append(Component.literal("  ❤ ").withColor(0xFF5C8A));
            out.append(Component.literal(String.valueOf(Math.round(hp * 10f) / 10f).replace(".0", "")).withColor(0xFFFFFF));
        }
        state.nameTag = out;
    }
}
