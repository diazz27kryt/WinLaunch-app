package ru.winlaunch.autotool;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Picks the best hotbar tool while the player holds the attack key on a block. It only changes the
 * selected hotbar slot: it never mines, aims or touches entities. A manual slot change always wins.
 */
final class ToolSwitcher {
    private int previous = -1;
    /** Slot we switched to, or -1. Any other selected slot means the player chose it. */
    private int chosen = -1;
    private int lastSeen = -1;
    private int miningTicks;
    private int idleTicks;
    /** Set by a manual choice; lasts until the attack key is released. */
    private boolean manual;

    void reset() {
        previous = chosen = lastSeen = -1;
        miningTicks = idleTicks = 0;
        manual = false;
    }

    void tick(Minecraft mc, Config cfg) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) {
            reset();
            return;
        }
        Inventory inv = mc.player.getInventory();
        int selected = inv.getSelectedSlot();
        boolean holding = mc.screen == null && mc.options.keyAttack.isDown();

        // The slot changed and we did not do it: forget the restore and stay out of the way.
        if (lastSeen != -1 && selected != lastSeen) {
            previous = chosen = -1;
            manual = holding;
        }
        lastSeen = selected;
        if (!holding) manual = false;

        BlockState state = null;
        if (cfg.enabled && holding && !mc.player.isCreative() && !mc.player.isSpectator()
            && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            state = mc.level.getBlockState(hit.getBlockPos());
        }

        if (state == null) {
            miningTicks = 0;
            if (chosen != -1 && ++idleTicks > cfg.restoreDelay) {
                if (cfg.restoreSlot && previous != -1) select(inv, previous);
                previous = chosen = -1;
            }
            return;
        }
        idleTicks = 0;
        if (manual || miningTicks++ < cfg.switchDelay) return;

        int best = bestSlot(inv, state, cfg);
        if (best == -1 || best == inv.getSelectedSlot()) return;
        if (previous == -1) previous = inv.getSelectedSlot();
        chosen = best;
        select(inv, best);
    }

    private void select(Inventory inv, int slot) {
        inv.setSelectedSlot(slot);
        lastSeen = slot;
    }

    private static TagKey<Item> toolFor(BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return ItemTags.PICKAXES;
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) return ItemTags.AXES;
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return ItemTags.SHOVELS;
        if (state.is(BlockTags.MINEABLE_WITH_HOE) || state.is(BlockTags.CROPS)) return ItemTags.HOES;
        return null;
    }

    /** Best matching hotbar slot, or -1 to keep the current item. */
    private static int bestSlot(Inventory inv, BlockState state, Config cfg) {
        TagKey<Item> wanted = toolFor(state);
        if (wanted == null) return -1;
        int best = -1;
        double bestScore = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (!stack.is(wanted)) continue;
            int left = stack.getMaxDamage() - stack.getDamageValue();
            if (stack.isDamageableItem() && cfg.minDurability > 0 && left <= cfg.minDurability) continue;

            double score = 1;
            // A tool that gets the drop beats any faster one that does not.
            if (!state.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(state)) score += 100000;
            double speed = stack.getDestroySpeed(state);
            int efficiency = level(stack, Enchantments.EFFICIENCY);
            if (speed > 1 && efficiency > 0) speed += efficiency * efficiency + 1;
            score += speed * 10;
            if (cfg.priority == Config.Priority.FORTUNE) score += level(stack, Enchantments.FORTUNE) * 10000;
            if (cfg.priority == Config.Priority.SILK_TOUCH) score += level(stack, Enchantments.SILK_TOUCH) * 10000;
            // Tie break: keep the current slot, then prefer more durability.
            if (slot == inv.getSelectedSlot()) score += 0.5;
            score += stack.isDamageableItem() ? 0.4 * left / stack.getMaxDamage() : 0.4;

            if (score > bestScore) {
                bestScore = score;
                best = slot;
            }
        }
        return best;
    }

    private static int level(ItemStack stack, net.minecraft.resources.ResourceKey<Enchantment> key) {
        for (var entry : stack.getEnchantments().entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            if (holder.is(key)) return entry.getIntValue();
        }
        return 0;
    }
}
