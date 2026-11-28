package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Small optional HUD panels. They only show what the client already knows about the local player
 * (own equipment, effects, keys, hits and damage). Nothing is automated.
 */
public final class Huds {
    private Huds() {}

    private static final int BACK = 0xB20B0E18;
    private static final int TEXT = 0xFFE8ECF6;
    private static final int DIM = 0xFFB4B8C6;
    private static final int DAMAGE_TICKS = 30;

    private static int hits, kills, taken;
    private static int lastHurtTime;
    private static long damageAt = -1000;
    /** World position the last damage came from, or null when it has none (fall, hunger, ...). */
    private static Vec3 damageFrom;
    private static long panels = 0;

    public static void reset() {
        hits = 0;
        kills = 0;
        taken = 0;
        lastHurtTime = 0;
        damageAt = -1000;
        damageFrom = null;
    }

    public static void countHit() {
        hits++;
    }

    public static void countKill() {
        kills++;
    }

    public static int hits() {
        return hits;
    }

    public static int damageTaken() {
        return taken;
    }

    /** Panels drawn since start (used by the game test). */
    public static long panels() {
        return panels;
    }

    public static void tick(LocalPlayer p, long gameTime) {
        if (p.hurtTime > lastHurtTime) {
            taken++;
            damageAt = gameTime;
            DamageSource source = p.getLastDamageSource();
            damageFrom = source == null ? null : source.getSourcePosition();
        }
        lastHurtTime = p.hurtTime;
    }

    public static void render(GuiGraphics g, Minecraft mc, VisualsConfig cfg) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || p.isSpectator()) return;
        int accent = 0xFF000000 | Palette.rgb(mc.level.getGameTime(), 0f);
        if (cfg.armorHud) armor(g, mc, p, accent);
        if (cfg.potionHud) potions(g, mc, p, accent);
        if (cfg.keystrokes) keys(g, mc, accent);
        if (cfg.combatHud) combat(g, mc, cfg, accent);
        if (cfg.itemHud) item(g, mc, p, accent);
        if (cfg.damageIndicator) damage(g, mc, p);
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h, int accent) {
        g.fill(x, y, x + w, y + h, BACK);
        g.fill(x, y, x + 2, y + h, accent);
        panels++;
    }

    private static int durabilityColor(float left) {
        return left > 0.5f ? 0xFF55E08A : left > 0.2f ? 0xFFF2C94C : 0xFFEB5757;
    }

    private static void armor(GuiGraphics g, Minecraft mc, LocalPlayer p, int accent) {
        List<ItemStack> worn = new ArrayList<>();
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = p.getItemBySlot(slot);
            if (!stack.isEmpty()) worn.add(stack);
        }
        if (worn.isEmpty()) return;
        int w = 52;
        int x = g.guiWidth() - w - 4;
        int y = g.guiHeight() / 2 - worn.size() * 9;
        panel(g, x, y, w, worn.size() * 18 + 2, accent);
        for (ItemStack stack : worn) {
            g.renderItem(stack, x + 4, y + 2);
            if (stack.isDamageableItem()) {
                float left = 1f - (float) stack.getDamageValue() / Math.max(1, stack.getMaxDamage());
                g.drawString(mc.font, Math.round(left * 100f) + "%", x + 23, y + 6, durabilityColor(left), false);
            }
            y += 18;
        }
    }

    private static void potions(GuiGraphics g, Minecraft mc, LocalPlayer p, int accent) {
        // Below the vanilla effect icons in the top right corner.
        int y = 56;
        int shown = 0;
        for (MobEffectInstance effect : p.getActiveEffects()) {
            // The mod's own client-side Night Vision is not a real potion.
            if (!effect.isVisible() && !effect.showIcon()) continue;
            String name = effect.getEffect().value().getDisplayName().getString();
            if (effect.getAmplifier() > 0) name += " " + (effect.getAmplifier() + 1);
            int seconds = effect.getDuration() / 20;
            String time = effect.isInfiniteDuration() ? "--:--" : String.format("%d:%02d", seconds / 60, seconds % 60);
            int w = mc.font.width(name) + mc.font.width(time) + 22;
            int x = g.guiWidth() - w - 4;
            panel(g, x, y, w, 14, accent);
            g.drawString(mc.font, name, x + 7, y + 3, TEXT, false);
            g.drawString(mc.font, time, x + w - 6 - mc.font.width(time), y + 3, DIM, false);
            y += 16;
            if (++shown >= 6) break;
        }
    }

    private static void keys(GuiGraphics g, Minecraft mc, int accent) {
        int x = 6;
        // High enough to stay clear of the chat lines in the lower left corner.
        int y = Math.max(48, g.guiHeight() / 2 - 48);
        key(g, mc, x + 19, y, 17, "W", mc.options.keyUp.isDown(), accent);
        key(g, mc, x, y + 19, 17, "A", mc.options.keyLeft.isDown(), accent);
        key(g, mc, x + 19, y + 19, 17, "S", mc.options.keyDown.isDown(), accent);
        key(g, mc, x + 38, y + 19, 17, "D", mc.options.keyRight.isDown(), accent);
        key(g, mc, x, y + 38, 27, "LMB", mc.options.keyAttack.isDown(), accent);
        key(g, mc, x + 28, y + 38, 27, "RMB", mc.options.keyUse.isDown(), accent);
        key(g, mc, x, y + 57, 55, "SPACE", mc.options.keyJump.isDown(), accent);
        panels++;
    }

    private static void key(GuiGraphics g, Minecraft mc, int x, int y, int w, String label, boolean down, int accent) {
        g.fill(x, y, x + w, y + 17, down ? (accent & 0x00FFFFFF) | 0xD0000000 : BACK);
        g.drawString(mc.font, label, x + (w - mc.font.width(label)) / 2 + 1, y + 5, down ? 0xFF101014 : TEXT, false);
    }

    private static void combat(GuiGraphics g, Minecraft mc, VisualsConfig cfg, int accent) {
        String line = "Удары " + hits + "  Победы " + kills + "  Урон по мне " + taken;
        if (!mc.getLanguageManager().getSelected().startsWith("ru")) {
            line = "Hits " + hits + "  Kills " + kills + "  Hurt " + taken;
        }
        int y = cfg.showFps ? 42 : 30;
        panel(g, 8, y, mc.font.width(line) + 14, 15, accent);
        g.drawString(mc.font, line, 16, y + 4, TEXT, false);
    }

    private static void item(GuiGraphics g, Minecraft mc, LocalPlayer p, int accent) {
        ItemStack stack = p.getMainHandItem();
        if (stack.isEmpty()) return;
        String name = stack.getHoverName().getString();
        if (mc.font.width(name) > 80) name = mc.font.plainSubstrByWidth(name, 76) + "..";
        String detail;
        int color = DIM;
        if (stack.isDamageableItem()) {
            int left = stack.getMaxDamage() - stack.getDamageValue();
            detail = left + " / " + stack.getMaxDamage();
            color = durabilityColor((float) left / Math.max(1, stack.getMaxDamage()));
        } else {
            detail = "x" + p.getInventory().countItem(stack.getItem());
        }
        int w = 30 + Math.max(mc.font.width(name), mc.font.width(detail));
        // Left of the hotbar; on narrow screens it moves above the hearts instead of covering the hotbar.
        int x = g.guiWidth() / 2 - 96 - w;
        int y = g.guiHeight() - 24;
        if (x < 4) {
            x = 4;
            y = g.guiHeight() - 74;
        }
        panel(g, x, y, w, 22, accent);
        g.renderItem(stack, x + 5, y + 3);
        g.drawString(mc.font, name, x + 25, y + 3, TEXT, false);
        g.drawString(mc.font, detail, x + 25, y + 13, color, false);
    }

    /** A fading red arc on the side the damage came from; without a known side, red screen edges. */
    private static void damage(GuiGraphics g, Minecraft mc, LocalPlayer p) {
        long age = mc.level.getGameTime() - damageAt;
        if (age < 0 || age >= DAMAGE_TICKS) return;
        int alpha = (int) (220 * (1f - (float) age / DAMAGE_TICKS));
        int color = (alpha << 24) | 0xFF3B3B;
        int w = g.guiWidth(), h = g.guiHeight();
        panels++;
        if (damageFrom == null) {
            int soft = ((alpha / 2) << 24) | 0xFF3B3B;
            g.fill(0, 0, w, 3, soft);
            g.fill(0, h - 3, w, h, soft);
            g.fill(0, 3, 3, h - 3, soft);
            g.fill(w - 3, 3, w, h - 3, soft);
            return;
        }
        // Minecraft yaw 0 looks along +Z and grows clockwise; 0 here means straight ahead (top of the screen).
        double source = Math.toDegrees(Math.atan2(-(damageFrom.x - p.getX()), damageFrom.z - p.getZ()));
        double relative = Math.toRadians(source - p.getYRot());
        for (int i = -14; i <= 14; i++) {
            double a = relative + i * 0.032;
            int thick = Math.max(1, 4 - Math.abs(i) / 4);
            for (int k = 0; k < thick; k++) {
                int x = w / 2 + (int) Math.round(Math.sin(a) * (34 + k));
                int y = h / 2 - (int) Math.round(Math.cos(a) * (34 + k));
                g.fill(x - 1, y - 1, x + 1, y + 1, color);
            }
        }
    }
}
