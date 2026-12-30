package ru.winlaunch.visuals.mixin;

import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import ru.winlaunch.visuals.ItemPhysics;

/** Remembers whether the drawn item is resting on the ground. */
@Mixin(ItemEntityRenderState.class)
public class ItemFlatState implements ItemPhysics.State {
    @Unique
    private boolean winvisuals$grounded;

    @Override
    public boolean winvisuals$grounded() {
        return winvisuals$grounded;
    }

    @Override
    public void winvisuals$grounded(boolean value) {
        winvisuals$grounded = value;
    }
}
