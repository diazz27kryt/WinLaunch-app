package ru.winlaunch.autosave;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * AutoSave: a singleplayer safety net. While you fall, it picks a fall-breaking item from the hotbar
 * (water or powder snow bucket, slime block, cobweb, twisting vines, sweet berries, hay bale, honey block,
 * and a ladder or vine when there is a wall next to you) and uses it for you. It then gives the slot and the
 * camera back, and picks a bucket up again. It is off in multiplayer, and every use is shown on screen.
 */
public final class AutoSave implements ClientModInitializer {
    /** Fall damage (in half hearts) from which the mod acts. */
    private static final int MIN_DAMAGE = 2;

    private static final Item[] GROUND_ITEMS = {
        Items.WATER_BUCKET, Items.POWDER_SNOW_BUCKET, Items.SLIME_BLOCK, Items.COBWEB, Items.TWISTING_VINES,
        Items.SWEET_BERRIES, Items.HAY_BLOCK, Items.HONEY_BLOCK
    };
    private static final Item[] WALL_ITEMS = {Items.LADDER, Items.VINE};

    private static KeyMapping toggleKey;
    private static boolean enabled = true;
    private static boolean warnedMultiplayer;
    private static int saves;

    private static int cooldown;
    // what to give back after an action
    private static boolean restorePending;
    private static int restoreSlot;
    private static float restoreX, restoreY;
    // a bucket that should be picked up again
    private static BlockPos recoverPos;
    private static int recoverAge;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.autosave.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("autosave", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(AutoSave::tick);
    }

    /** How many times the mod has used an item (read by the game test). */
    public static int saves() {
        return saves;
    }

    public static boolean enabled() {
        return enabled;
    }

    public static void setEnabled(boolean on) {
        enabled = on;
    }

    private static boolean singleplayer(Minecraft mc) {
        return mc.hasSingleplayerServer() && !mc.getSingleplayerServer().isPublished();
    }

    private static void say(Minecraft mc, Component text) {
        mc.gui.setOverlayMessage(text, false);
    }

    private static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null) return;
        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            say(mc, Component.translatable(enabled ? "autosave.on" : "autosave.off"));
        }
        if (restorePending) restore(p);
        if (cooldown > 0) cooldown--;
        if (!enabled || mc.screen != null) return;
        if (!singleplayer(mc)) {
            if (!warnedMultiplayer && mc.getCurrentServer() != null) {
                warnedMultiplayer = true;
                say(mc, Component.translatable("autosave.multiplayer"));
            }
            return;
        }
        if (p.isCreative() || p.isSpectator() || p.getAbilities().flying || p.isFallFlying() || p.isPassenger()) return;

        boolean safeSpot = p.onGround() || p.isInWater() || p.isInLava() || p.onClimbable();
        if (safeSpot) {
            recover(mc, p);
            return;
        }
        if (cooldown > 0 || restorePending) return;
        if (p.hasEffect(MobEffects.SLOW_FALLING) || p.hasEffect(MobEffects.LEVITATION)) return;
        if (p.getDeltaMovement().y > -0.25) return;

        double fall = p.fallDistance;
        BlockHitResult ground = mc.level.clip(new ClipContext(p.position(), p.position().add(0, -80, 0),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        if (ground.getType() == HitResult.Type.MISS) return;   // the void: nothing to land on
        if (!mc.level.getFluidState(ground.getBlockPos()).isEmpty()) return;   // water softens it, lava is not a fall
        double height = p.getY() - ground.getLocation().y;
        double safe = p.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
        double mult = p.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER);
        int damage = (int) Math.ceil((fall + height - safe) * mult);
        if (damage < MIN_DAMAGE) return;

        double eyeDist = height + p.getEyeHeight();
        boolean inReach = eyeDist <= p.blockInteractionRange() - 0.05 && ground.getDirection() == Direction.UP;
        if (inReach && useGroundItem(mc, p, ground)) return;
        if (fall >= 2.0) useWallItem(mc, p);
    }

    // ---------------------------------------------------------------- actions

    private static int slotOf(LocalPlayer p, Item item) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty() && s.is(item)) return i;
        }
        return -1;
    }

    private static void begin(LocalPlayer p, int slot) {
        if (!restorePending) {
            restorePending = true;
            restoreSlot = p.getInventory().getSelectedSlot();
            restoreX = p.getXRot();
            restoreY = p.getYRot();
        }
        p.getInventory().setSelectedSlot(slot);
    }

    private static void restore(LocalPlayer p) {
        p.getInventory().setSelectedSlot(restoreSlot);
        p.setXRot(restoreX);
        p.setYRot(restoreY);
        restorePending = false;
    }

    /** Sends the exact position first, so the server judges reach from where the player really is now. */
    private static void sync(LocalPlayer p) {
        p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
            p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround(), p.horizontalCollision));
    }

    private static boolean useGroundItem(Minecraft mc, LocalPlayer p, BlockHitResult ground) {
        BlockPos below = ground.getBlockPos();
        for (Item item : GROUND_ITEMS) {
            int slot = slotOf(p, item);
            if (slot < 0) continue;
            if (item == Items.WATER_BUCKET && mc.level.dimension() == net.minecraft.world.level.Level.NETHER) continue;   // it would evaporate
            if (item == Items.SWEET_BERRIES && !mc.level.getBlockState(below).is(BlockTags.DIRT)
                && !mc.level.getBlockState(below).is(Blocks.FARMLAND)) continue;
            begin(p, slot);
            InteractionResult r;
            if (item == Items.WATER_BUCKET || item == Items.POWDER_SNOW_BUCKET) {
                p.setXRot(90f);   // a bucket is used where you look: straight down
                sync(p);
                r = mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
            } else {
                sync(p);
                r = mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, ground);
            }
            if (r.consumesAction()) {
                p.swing(InteractionHand.MAIN_HAND);
                done(mc, p, item);
                if (item == Items.WATER_BUCKET || item == Items.POWDER_SNOW_BUCKET) {
                    recoverPos = below.above();
                    recoverAge = 0;
                }
                return true;
            }
        }
        return false;
    }

    private static void useWallItem(Minecraft mc, LocalPlayer p) {
        BlockPos cell = p.blockPosition();
        if (!mc.level.getBlockState(cell).canBeReplaced()) return;
        for (Item item : WALL_ITEMS) {
            int slot = slotOf(p, item);
            if (slot < 0) continue;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos wall = cell.relative(dir);
                BlockState ws = mc.level.getBlockState(wall);
                Direction face = dir.getOpposite();
                if (!ws.isFaceSturdy(mc.level, wall, face)) continue;
                Vec3 at = Vec3.atCenterOf(wall).add(face.getStepX() * 0.5, 0, face.getStepZ() * 0.5);
                begin(p, slot);
                sync(p);
                InteractionResult r = mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(at, face, wall, false));
                if (r.consumesAction()) {
                    p.swing(InteractionHand.MAIN_HAND);
                    done(mc, p, item);
                    return;
                }
            }
        }
    }

    private static void done(Minecraft mc, LocalPlayer p, Item item) {
        saves++;
        cooldown = 3;
        say(mc, Component.translatable("autosave.used", item.getDefaultInstance().getHoverName()));
    }

    /** After landing, an empty bucket picks the water or powder snow it just placed up again. */
    private static void recover(Minecraft mc, LocalPlayer p) {
        if (recoverPos == null) return;
        if (++recoverAge > 80) {
            recoverPos = null;
            return;
        }
        if (recoverAge < 3 || restorePending) return;
        BlockState state = mc.level.getBlockState(recoverPos);
        boolean water = mc.level.getFluidState(recoverPos).isSource() && state.is(Blocks.WATER);
        if (!water && !state.is(Blocks.POWDER_SNOW)) {
            recoverPos = null;
            return;
        }
        int slot = slotOf(p, Items.BUCKET);
        if (slot < 0) return;
        if (p.getEyePosition().distanceTo(Vec3.atCenterOf(recoverPos)) > p.blockInteractionRange() - 0.3) return;
        begin(p, slot);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(recoverPos));
        sync(p);
        InteractionResult r = mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        if (r.consumesAction()) {
            p.swing(InteractionHand.MAIN_HAND);
            recoverPos = null;
        }
    }
}
