package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Client-side combat helpers: the selection of the current target (used by {@link TargetEsp} and the HUD card)
 * and the detection of kills that triggers {@link KillEffects}. Nothing here reads or sends anything to
 * the server, and nothing is drawn through walls.
 */
public final class CombatTracker {
    private CombatTracker() {}

    /** How long (ticks) an attacked entity is watched for its death. */
    private static final int WATCH_TICKS = 200;
    /** How long (ticks) the target stays selected after the last hit or after leaving the crosshair. */
    /** How long the target stays after the crosshair leaves it: one second, so it does not flicker in a fight. */
    private static final int TARGET_TICKS = 20;
    private static final double MAX_DIST_SQ = 32.0 * 32.0;

    private static final class Watched {
        final LivingEntity entity;
        final long until;

        Watched(LivingEntity entity, long until) {
            this.entity = entity;
            this.until = until;
        }
    }

    private static final List<Watched> WATCHED = new ArrayList<>();
    private static LivingEntity target;
    private static long targetUntil;
    private static float shownHealth = -1f;

    public static void clear() {
        WATCHED.clear();
        target = null;
        shownHealth = -1f;
    }

    /** Called when the local player attacks an entity. */
    public static void onAttack(ClientLevel level, Entity entity) {
        if (!(entity instanceof LivingEntity living)) return;
        long now = level.getGameTime();
        for (Watched w : WATCHED) {
            if (w.entity == living) {
                WATCHED.remove(w);
                break;
            }
        }
        WATCHED.add(new Watched(living, now + WATCH_TICKS));
        target = living;
        targetUntil = now + TARGET_TICKS;
    }

    public static void tick(Minecraft mc, ClientLevel level, VisualsConfig cfg) {
        long now = level.getGameTime();

        // The entity under the crosshair becomes the target as well.
        if (mc.crosshairPickEntity instanceof LivingEntity looked && looked != mc.player && !looked.isDeadOrDying()) {
            if (target != looked) shownHealth = -1f;
            target = looked;
            targetUntil = now + TARGET_TICKS;
        }

        // Kill detection: an entity that we hit and that is now dead or dying.
        Iterator<Watched> it = WATCHED.iterator();
        while (it.hasNext()) {
            Watched w = it.next();
            LivingEntity e = w.entity;
            if (e.isDeadOrDying()) {
                it.remove();
                Huds.countKill();
                ru.winlaunch.visuals.christmas.XmasFx.kill(level, e);
                if (cfg.killEffects && (!cfg.killOnlyPlayers || e instanceof Player)) {
                    KillEffects.start(level, e);
                }
            } else if (e.isRemoved() || now > w.until) {
                it.remove();
            }
        }

        if (target != null && (target.isRemoved() || target.isDeadOrDying() || now > targetUntil
            || mc.player == null || target.distanceToSqr(mc.player) > MAX_DIST_SQ)) {
            target = null;
            shownHealth = -1f;
        }
    }

    /** The selected target if the player can actually see it, otherwise null. Shared by the ESP and the card. */
    public static LivingEntity visibleTarget(Minecraft mc) {
        LivingEntity e = target;
        if (e == null || mc.player == null || e.isRemoved() || e.isDeadOrDying() || e.isInvisible()
            || e.isSpectator() || e.level() != mc.level || !mc.player.hasLineOfSight(e)) {
            return null;
        }
        return e;
    }

    private static final net.minecraft.resources.Identifier H_CONTAINER =
        net.minecraft.resources.Identifier.withDefaultNamespace("hud/heart/container");
    private static final net.minecraft.resources.Identifier H_FULL =
        net.minecraft.resources.Identifier.withDefaultNamespace("hud/heart/full");
    private static final net.minecraft.resources.Identifier H_HALF =
        net.minecraft.resources.Identifier.withDefaultNamespace("hud/heart/half");
    private static final net.minecraft.resources.Identifier H_GOLD_FULL =
        net.minecraft.resources.Identifier.withDefaultNamespace("hud/heart/absorbing_full");
    private static final net.minecraft.resources.Identifier H_GOLD_HALF =
        net.minecraft.resources.Identifier.withDefaultNamespace("hud/heart/absorbing_half");
    private static final net.minecraft.resources.Identifier[] EMPTY_ARMOR = {
        net.minecraft.resources.Identifier.withDefaultNamespace("container/slot/helmet"),
        net.minecraft.resources.Identifier.withDefaultNamespace("container/slot/chestplate"),
        net.minecraft.resources.Identifier.withDefaultNamespace("container/slot/leggings"),
        net.minecraft.resources.Identifier.withDefaultNamespace("container/slot/boots")};

    /**
     * Target window next to the crosshair: a 3D model of the target with its real skin and armour, the name, the health
     * (hearts, golden ones for absorption) and six slots: main hand, off hand, helmet, chestplate, leggings, boots.
     */
    public static void renderHud(GuiGraphics gui, Minecraft mc, VisualsConfig cfg) {
        LivingEntity e = visibleTarget(mc);
        // An open menu or inventory must not be covered by the window.
        if (e == null || !cfg.targetHud || mc.level == null || mc.screen != null) return;

        float max = Math.max(1f, e.getMaxHealth());
        float hp = Math.max(0f, e.getHealth());
        float gold = Math.max(0f, e.getAbsorptionAmount());
        shownHealth = shownHealth < 0f ? hp : shownHealth + (hp - shownHealth) * 0.15f;
        float ratio = Math.max(0f, Math.min(1f, shownHealth / max));

        int w = 200;
        int h = 66;
        // Beside the crosshair, but never past the edge of the screen.
        int x = Math.max(0, Math.min(gui.guiWidth() / 2 + 24, gui.guiWidth() - w - 4));
        int y = Math.max(0, Math.min(gui.guiHeight() / 2 + 24, gui.guiHeight() - h - 4));
        int low = ratio > 0.3f ? 0xFFFFFFFF : 0xFFFF7A6B;

        String name = e.getName().getString();
        if (mc.font.width(name) > 80) {
            name = mc.font.plainSubstrByWidth(name, 76) + "..";
        }
        String hpText = String.format(java.util.Locale.ROOT, "%.1f", hp);
        String goldText = gold > 0.05f ? String.format(java.util.Locale.ROOT, "+%.1f", gold) : null;

        Huds.begin(gui, "target", x, y, w, h);
        int bg = Huds.fade(0xCC0B0D14);
        gui.fill(x + 3, y, x + w - 3, y + h, bg);
        gui.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        gui.fill(x, y + 3, x + w, y + h - 3, bg);
        gui.fill(x + 3, y, x + w - 3, y + 1, Huds.fade(0x30FFFFFF));
        gui.fill(x + 3, y + h - 1, x + w - 3, y + h, Huds.fade(0x30FFFFFF));
        gui.fill(x, y + 3, x + 1, y + h - 3, Huds.fade(0x30FFFFFF));
        gui.fill(x + w - 1, y + 3, x + w, y + h - 3, Huds.fade(0x30FFFFFF));
        // divider between the model and the details
        gui.fill(x + 52, y + 8, x + 53, y + h - 8, Huds.fade(0x33FFFFFF));

        // the live model of the target: real skin and armour, turning slowly
        float swing = (float) Math.sin(mc.level.getGameTime() / 40.0) * 18f;
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(
            gui, x + 3, y + 4, x + 49, y + h - 4, 26, 0.0625f, x + 26 - 34 + swing, y + 20f, e);

        int tx = x + 60;
        gui.drawString(mc.font, name, tx, y + 7, Huds.fade(0xFFF2F4FA), false);
        int rx = x + w - 8;
        String heart = "\u2764";
        int heartW = mc.font.width(heart);
        gui.drawString(mc.font, heart, rx - heartW, y + 7, Huds.fade(0xFFFF4A5A), false);
        int numX = rx - heartW - 3 - mc.font.width(hpText);
        gui.drawString(mc.font, hpText, numX, y + 7, Huds.fade(low), false);
        if (goldText != null) {
            gui.drawString(mc.font, goldText, numX - 4 - mc.font.width(goldText), y + 7, Huds.fade(0xFFFFD34D), false);
        }

        // hearts: ten containers scaled to the target's maximum health, golden ones after them for absorption
        float unit = max / 10f;
        float hearts = ratio * 10f;
        int full = (int) hearts;
        boolean half = hearts - full >= 0.5f;
        int hy = y + 21;
        for (int i = 0; i < 10; i++) {
            int hx = tx + i * 8;
            gui.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, H_CONTAINER, hx, hy, 9, 9,
                Huds.fade(0xFFFFFFFF));
            if (i < full) {
                gui.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, H_FULL, hx, hy, 9, 9,
                    Huds.fade(0xFFFFFFFF));
            } else if (i == full && half) {
                gui.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, H_HALF, hx, hy, 9, 9,
                    Huds.fade(0xFFFFFFFF));
            }
        }
        float goldHearts = Math.min(6f, gold / unit);
        int goldFull = (int) goldHearts;
        boolean goldHalf = goldHearts - goldFull >= 0.5f;
        int goldCount = goldFull + (goldHalf ? 1 : 0);
        if (gold > 0.05f && goldCount == 0) goldCount = 1;
        for (int i = 0; i < goldCount; i++) {
            int hx = tx + (10 + i) * 8;
            boolean isHalf = i == goldFull && (goldHalf || goldFull == 0);
            gui.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, H_CONTAINER, hx, hy, 9, 9,
                Huds.fade(0xFFFFFFFF));
            gui.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                isHalf ? H_GOLD_HALF : H_GOLD_FULL, hx, hy, 9, 9, Huds.fade(0xFFFFFFFF));
        }

        // slots: main hand, off hand, helmet, chestplate, leggings, boots
        net.minecraft.world.item.ItemStack[] stacks = {
            e.getMainHandItem(), e.getOffhandItem(),
            e.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD),
            e.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST),
            e.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS),
            e.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET)};
        int sy = y + 38;
        for (int i = 0; i < 6; i++) {
            int px = tx + i * 22 + (i >= 2 ? 3 : 0) - 2;
            gui.fill(px, sy, px + 20, sy + 20, Huds.fade(0x40FFFFFF));
            gui.fill(px + 1, sy + 1, px + 19, sy + 19, Huds.fade(0xDD10131B));
            net.minecraft.world.item.ItemStack st = stacks[i];
            if (!st.isEmpty()) {
                gui.renderItem(st, px + 2, sy + 2);
                gui.renderItemDecorations(mc.font, st, px + 2, sy + 2);
            } else if (i >= 2) {
                gui.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, EMPTY_ARMOR[i - 2],
                    px + 2, sy + 2, 16, 16, Huds.fade(0x66FFFFFF));
            }
        }
        Huds.end(gui);
    }
}
