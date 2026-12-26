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

    /** Panels that can be moved in the HUD editor. */
    public static final String[] IDS = {"armor", "potions", "keys", "combat", "item", "target", "friendmap"};
    private static float alpha = 1f;

    /** Usual place and size {x, y, w, h} of a panel, used by the editor. */
    public static int[] base(String id, int w, int h) {
        return switch (id) {
            case "armor" -> new int[] {w - 56, h / 2 - 36, 52, 74};
            case "potions" -> new int[] {w - 104, 56, 100, 46};
            case "keys" -> new int[] {6, Math.max(48, h / 2 - 48), 55, 74};
            case "combat" -> new int[] {8, VisualsConfig.get().showFps ? 42 : 30, 150, 15};
            case "item" -> new int[] {Math.max(4, w / 2 - 186), h - (w / 2 - 186 < 4 ? 74 : 24), 90, 22};
            case "friendmap" -> new int[] {w - FriendHud.MAP - 10, 10, FriendHud.MAP, FriendHud.MAP};
            default -> new int[] {w / 2 + 24, h / 2 + 24, 130, 34};
        };
    }

    /** Where the editor shows a panel after the player's changes. */
    public static int[] rect(String id, int w, int h) {
        int[] b = base(id, w, h);
        VisualsConfig.HudLayout l = VisualsConfig.get().hud(id);
        int pw = Math.round(b[2] * l.scale), ph = Math.round(b[3] * l.scale);
        return new int[] {clamp(b[0] + l.x, w - pw), clamp(b[1] + l.y, h - ph), pw, ph};
    }

    private static int clamp(float v, int max) {
        return Math.max(0, Math.min(Math.round(v), Math.max(0, max)));
    }

    /** Moves and scales everything drawn until {@link #end}; the rectangle is the panel's usual one. */
    static void begin(GuiGraphics g, String id, int x, int y, int w, int h) {
        VisualsConfig.HudLayout l = VisualsConfig.get().hud(id);
        alpha = l.alpha;
        g.pose().pushMatrix();
        if (l.x != 0f || l.y != 0f || l.scale != 1f) {
            g.pose().translate(clamp(x + l.x, g.guiWidth() - Math.round(w * l.scale)),
                clamp(y + l.y, g.guiHeight() - Math.round(h * l.scale)));
            g.pose().scale(l.scale, l.scale);
            g.pose().translate(-x, -y);
        }
    }

    static void end(GuiGraphics g) {
        g.pose().popMatrix();
        alpha = 1f;
    }

    /** Applies the panel's opacity to a colour. */
    static int fade(int argb) {
        return (Math.max(5, (int) ((argb >>> 24) * alpha)) << 24) | (argb & 0xFFFFFF);
    }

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
        g.fill(x, y, x + w, y + h, fade(BACK));
        g.fill(x, y, x + 2, y + h, fade(accent));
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
        begin(g, "armor", x, y, w, worn.size() * 18 + 2);
        panel(g, x, y, w, worn.size() * 18 + 2, accent);
        for (ItemStack stack : worn) {
            g.renderItem(stack, x + 4, y + 2);
            if (stack.isDamageableItem()) {
                float left = 1f - (float) stack.getDamageValue() / Math.max(1, stack.getMaxDamage());
                g.drawString(mc.font, Math.round(left * 100f) + "%", x + 23, y + 6, fade(durabilityColor(left)), false);
            }
            y += 18;
        }
        end(g);
    }

    private static void potions(GuiGraphics g, Minecraft mc, LocalPlayer p, int accent) {
        // Below the vanilla effect icons in the top right corner.
        int y = 56;
        int shown = 0;
        if (p.getActiveEffects().isEmpty()) return;
        begin(g, "potions", g.guiWidth() - 104, 56, 100, 46);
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
            g.drawString(mc.font, name, x + 7, y + 3, fade(TEXT), false);
            g.drawString(mc.font, time, x + w - 6 - mc.font.width(time), y + 3, fade(DIM), false);
            y += 16;
            if (++shown >= 6) break;
        }
        end(g);
    }

    private static void keys(GuiGraphics g, Minecraft mc, int accent) {
        int x = 6;
        // High enough to stay clear of the chat lines in the lower left corner.
        int y = Math.max(48, g.guiHeight() / 2 - 48);
        begin(g, "keys", x, y, 55, 74);
        key(g, mc, x + 19, y, 17, "W", mc.options.keyUp.isDown(), accent);
        key(g, mc, x, y + 19, 17, "A", mc.options.keyLeft.isDown(), accent);
        key(g, mc, x + 19, y + 19, 17, "S", mc.options.keyDown.isDown(), accent);
        key(g, mc, x + 38, y + 19, 17, "D", mc.options.keyRight.isDown(), accent);
        key(g, mc, x, y + 38, 27, "LMB", mc.options.keyAttack.isDown(), accent);
        key(g, mc, x + 28, y + 38, 27, "RMB", mc.options.keyUse.isDown(), accent);
        key(g, mc, x, y + 57, 55, "SPACE", mc.options.keyJump.isDown(), accent);
        end(g);
        panels++;
    }

    private static void key(GuiGraphics g, Minecraft mc, int x, int y, int w, String label, boolean down, int accent) {
        g.fill(x, y, x + w, y + 17, fade(down ? (accent & 0x00FFFFFF) | 0xD0000000 : BACK));
        g.drawString(mc.font, label, x + (w - mc.font.width(label)) / 2 + 1, y + 5, fade(down ? 0xFF101014 : TEXT), false);
    }

    private static void combat(GuiGraphics g, Minecraft mc, VisualsConfig cfg, int accent) {
        String line = "Удары " + hits + "  Победы " + kills + "  Урон по мне " + taken;
        if (!mc.getLanguageManager().getSelected().startsWith("ru")) {
            line = "Hits " + hits + "  Kills " + kills + "  Hurt " + taken;
        }
        int y = cfg.showFps ? 42 : 30;
        begin(g, "combat", 8, y, mc.font.width(line) + 14, 15);
        panel(g, 8, y, mc.font.width(line) + 14, 15, accent);
        g.drawString(mc.font, line, 16, y + 4, fade(TEXT), false);
        end(g);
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
        begin(g, "item", x, y, w, 22);
        panel(g, x, y, w, 22, accent);
        g.renderItem(stack, x + 5, y + 3);
        g.drawString(mc.font, name, x + 25, y + 3, fade(TEXT), false);
        g.drawString(mc.font, detail, x + 25, y + 13, fade(color), false);
        end(g);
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
