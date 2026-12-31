package ru.winlaunch.visuals.mixin;

import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The start-up screen uses a black background, like the "Monochrome Logo" option. */
@Mixin(Options.class)
public class OptionsMixin {
    @Inject(method = "load", at = @At("RETURN"))
    private void winvisuals$blackStartup(CallbackInfo ci) {
        ((Options) (Object) this).darkMojangStudiosBackground().set(true);
    }
}
