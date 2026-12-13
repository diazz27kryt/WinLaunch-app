package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Dark "pill" name plates with face, name and health over other players. They only show what the
 * client already knows (name and the synchronised health), like the vanilla name tag does.
 */
public final class Nametags {
    private static final double RANGE = 48.0;
    private static final int MAX = 24;
    private static long drawn = 0;

    private Nametags() {}

    /** Plates drawn since start (used by the game test). */
    public static long drawn() {
        return drawn;
    }

    /** True when the vanilla name tag of this entity is replaced by the plate. */
    public static boolean replaces(Entity entity) {
        VisualsConfig cfg = VisualsConfig.get();
        Minecraft mc = Minecraft.getInstance();
        return cfg.enabled && cfg.nametagHealth && entity instanceof AbstractClientPlayer && entity != mc.player;
    }

    private static int hpColor(float fraction) {
        return fraction > 0.6f ? 0xFF7CF29A : fraction > 0.3f ? 0xFFF2C94C : 0xFFFF6B6B;
    }

    public static void render(GuiGraphics g, Minecraft mc, VisualsConfig cfg, float partial) {
        LocalPlayer me = mc.player;
        if (!cfg.nametagHealth || me == null || mc.level == null || mc.options.hideGui) return;
        List<AbstractClientPlayer> near = new ArrayList<>();
        for (AbstractClientPlayer other : mc.level.players()) {
            if (other == me || other.isInvisible() || other.isSpectator() || other.isRemoved()) continue;
            if (other.distanceToSqr(me) > RANGE * RANGE) continue;
            near.add(other);
        }
        if (near.isEmpty()) return;
        near.sort(Comparator.comparingDouble((AbstractClientPlayer o) -> -o.distanceToSqr(me)));
        int sw = g.guiWidth(), sh = g.guiHeight();
        int shown = 0;
        for (AbstractClientPlayer other : near) {
            if (shown >= MAX) break;
            double x = other.xo + (other.getX() - other.xo) * partial;
            double y = other.yo + (other.getY() - other.yo) * partial;
            double z = other.zo + (other.getZ() - other.zo) * partial;
            double[] s = Waypoints.project(mc, me, partial, x, y + other.getBbHeight() + 0.45, z, sw, sh);
            if (s == null || Double.isNaN(s[0]) || s[0] < -40 || s[0] > sw + 40 || s[1] < -20 || s[1] > sh + 20) continue;
            draw(g, mc, other, (float) s[0], (float) s[1], (float) Math.sqrt(other.distanceToSqr(me)));
            shown++;
            drawn++;
        }
    }

    private static void draw(GuiGraphics g, Minecraft mc, AbstractClientPlayer p, float cx, float cy, float dist) {
        String name = p.getName().getString();
        float max = Math.max(1f, p.getMaxHealth());
        float hp = Math.max(0f, p.getHealth() + p.getAbsorptionAmount());
        float fraction = Math.min(1f, p.getHealth() / max);
        String hpText = String.valueOf(Math.round(hp));
        int color = hpColor(fraction);
        int face = 10, pad = 4, gap = 4;
        int heartW = mc.font.width("♥ ") + mc.font.width(hpText);
        int w = pad + face + gap + mc.font.width(name) + gap + heartW + pad;
        int h = 16;
        float scale = Math.max(0.55f, Math.min(1f, 1.15f - dist / 70f));

        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        int x = -w / 2, y = -h;
        Island.pill(g, x - 1, y - 1, w + 2, h + 2, 0x44FFFFFF);
        Island.pill(g, x, y, w, h, 0xE60A0C12);
        PlayerFaceRenderer.draw(g, p.getSkin(), x + pad, y + 3, face);
        int tx = x + pad + face + gap;
        g.drawString(mc.font, name, tx, y + 4, 0xFFE8ECF6, false);
        tx += mc.font.width(name) + gap;
        g.drawString(mc.font, "♥ ", tx, y + 4, color, false);
        g.drawString(mc.font, hpText, tx + mc.font.width("♥ "), y + 4, 0xFFE8ECF6, false);
        // Thin health line along the bottom edge.
        int barW = w - 12;
        g.fill(x + 6, y + h - 3, x + 6 + barW, y + h - 2, 0x40FFFFFF);
        g.fill(x + 6, y + h - 3, x + 6 + Math.max(1, Math.round(barW * fraction)), y + h - 2, color);
        g.pose().popMatrix();
    }
}
