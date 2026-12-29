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
    private static final int TARGET_TICKS = 100;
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
            targetUntil = now + 60;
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

    /** Small card with name and health bar, placed next to the crosshair. */
    public static void renderHud(GuiGraphics gui, Minecraft mc, VisualsConfig cfg) {
        LivingEntity e = visibleTarget(mc);
        if (e == null || !cfg.targetHud || mc.level == null) return;

        float max = Math.max(1f, e.getMaxHealth());
        float hp = Math.max(0f, e.getHealth());
        shownHealth = shownHealth < 0f ? hp : shownHealth + (hp - shownHealth) * 0.15f;
        float ratio = Math.max(0f, Math.min(1f, shownHealth / max));

        int w = 150;
        int h = 30;
        int x = gui.guiWidth() / 2 + 24;
        int y = gui.guiHeight() / 2 + 24;
        int accent = 0xFF000000 | Palette.rgb(mc.level.getGameTime(), 0f);
        // The bar is white like in the reference and only turns warm when the target is nearly dead.
        int bar = ratio > 0.3f ? 0xFFFFFFFF : 0xFFFF7A6B;

        String name = e.getName().getString();
        if (mc.font.width(name) > 70) {
            name = mc.font.plainSubstrByWidth(name, 66) + "..";
        }
        String hpText = String.format("%.1f", hp);

        Huds.begin(gui, "target", x, y, w, h);
        // dark capsule with rounded corners
        gui.fill(x + 2, y, x + w - 2, y + h, Huds.fade(0xC20B0D14));
        gui.fill(x + 1, y + 1, x + w - 1, y + h - 1, Huds.fade(0xC20B0D14));
        gui.fill(x, y + 2, x + w, y + h - 2, Huds.fade(0xC20B0D14));
        // face: the real skin of a player, a coloured tile with the first letter for everything else
        int fx = x + 5, fy = y + 5, fs = 20;
        if (e instanceof net.minecraft.client.player.AbstractClientPlayer ap) {
            net.minecraft.client.gui.components.PlayerFaceRenderer.draw(gui, ap.getSkin(), fx, fy, fs);
        } else {
            gui.fill(fx, fy, fx + fs, fy + fs, Huds.fade((accent & 0xFFFFFF) | 0x66000000));
            String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
            gui.drawString(mc.font, letter, fx + (fs - mc.font.width(letter)) / 2, fy + 6, Huds.fade(0xFFFFFFFF), false);
        }
        gui.drawString(mc.font, name, x + 30, y + 6, Huds.fade(0xFFE8ECF6), false);
        gui.drawString(mc.font, hpText, x + w - 8 - mc.font.width(hpText), y + 6, Huds.fade(0xFFE8ECF6), false);
        int bx0 = x + 30, bx1 = x + w - 8, by = y + 19;
        gui.fill(bx0, by, bx1, by + 3, Huds.fade(0x40FFFFFF));
        gui.fill(bx0, by, bx0 + Math.max(1, (int) ((bx1 - bx0) * ratio)), by + 3, Huds.fade(bar));
        Huds.end(gui);
    }
}
