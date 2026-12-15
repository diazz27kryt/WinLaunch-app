package ru.winlaunch.visuals;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import ru.winlaunch.visuals.mixin.MinecraftInvoker;

/**
 * Experimental, off by default. One press of the key is one action: take the spear (from the hotbar or the inventory),
 * attack once with it and put everything back. It does not aim, does not repeat while the key is held and never
 * fires on its own. Some servers forbid input macros, so it is the player's call to turn it on.
 */
public final class SpearSwap {
    private SpearSwap() {}

    private static KeyMapping key;
    private static int cooldown;
    private static final int COOLDOWN_TICKS = 10;

    public static void init(KeyMapping spearKey) {
        key = spearKey;
        ClientTickEvents.START_CLIENT_TICK.register(SpearSwap::tick);
    }

    private static void tick(Minecraft mc) {
        if (cooldown > 0) cooldown--;
        if (key == null) return;
        VisualsConfig cfg = VisualsConfig.get();
        boolean pressed = false;
        while (key.consumeClick()) pressed = true; // a held key counts once
        if (!pressed || !cfg.enabled || !cfg.spearSwap || cooldown > 0) return;
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null || mc.screen != null) return;
        if (player.isSpectator()) return;

        int sel = player.getInventory().getSelectedSlot();
        int hot = -1, inv = -1;
        for (int i = 0; i < 9 && hot < 0; i++) if (isSpear(player.getInventory().getItem(i))) hot = i;
        if (hot < 0) for (int i = 9; i < 36 && inv < 0; i++) if (isSpear(player.getInventory().getItem(i))) inv = i;
        if (hot < 0 && inv < 0) {
            player.displayClientMessage(Component.translatable("winvisuals.spearswap.none"), true);
            cooldown = COOLDOWN_TICKS;
            return;
        }
        if (hot >= 0) {
            if (hot != sel) player.getInventory().setSelectedSlot(hot);
            ((MinecraftInvoker) mc).winvisuals$startAttack();
            if (hot != sel) player.getInventory().setSelectedSlot(sel);
        } else {
            int id = player.inventoryMenu.containerId;
            mc.gameMode.handleInventoryMouseClick(id, inv, sel, ClickType.SWAP, player);
            ((MinecraftInvoker) mc).winvisuals$startAttack();
            mc.gameMode.handleInventoryMouseClick(id, inv, sel, ClickType.SWAP, player);
        }
        cooldown = COOLDOWN_TICKS;
    }

    private static boolean isSpear(ItemStack stack) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_spear");
    }
}
