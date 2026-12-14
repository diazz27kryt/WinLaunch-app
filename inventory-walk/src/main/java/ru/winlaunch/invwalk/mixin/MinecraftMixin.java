package ru.winlaunch.invwalk.mixin;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.winlaunch.invwalk.InvWalk;

/**
 * Opening a screen releases every key. When a container screen opens from the game, the movement keys that
 * were held are pressed again, so the player keeps walking (also with a touch stick that cannot be used in menus).
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Unique
    private boolean[] invwalk$held;

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void invwalk$remember(Screen next, CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        invwalk$held = null;
        if (mc.screen == null && mc.player != null && next instanceof AbstractContainerScreen<?>) {
            KeyMapping[] keys = InvWalk.keys(mc);
            invwalk$held = new boolean[keys.length];
            for (int i = 0; i < keys.length; i++) invwalk$held[i] = keys[i].isDown();
        }
    }

    @Inject(method = "setScreen", at = @At("RETURN"))
    private void invwalk$restore(Screen next, CallbackInfo ci) {
        if (invwalk$held == null) return;
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.screen instanceof AbstractContainerScreen<?>) {
            KeyMapping[] keys = InvWalk.keys(mc);
            for (int i = 0; i < keys.length; i++) if (invwalk$held[i]) keys[i].setDown(true);
        }
        invwalk$held = null;
    }
}
