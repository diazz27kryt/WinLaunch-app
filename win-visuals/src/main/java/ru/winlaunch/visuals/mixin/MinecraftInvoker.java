package ru.winlaunch.visuals.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftInvoker {
    /** The same call the attack button makes. */
    @Invoker("startAttack")
    boolean winvisuals$startAttack();
}
