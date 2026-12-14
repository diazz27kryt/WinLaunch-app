package ru.winlaunch.invwalk.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.winlaunch.invwalk.InvWalk;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    /** Movement keys pressed with the container open go to the game; the screen still handles the key as usual. */
    @Inject(method = "keyPressed", at = @At("HEAD"))
    private void invwalk$pass(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        InvWalk.press(Minecraft.getInstance(), (AbstractContainerScreen<?>) (Object) this, event);
    }
}
