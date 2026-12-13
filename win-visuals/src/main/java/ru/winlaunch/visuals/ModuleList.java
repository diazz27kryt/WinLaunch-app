package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** The modules that exist in the mod, used by the on-screen list and by the toggle notifications. */
public final class ModuleList {
    private ModuleList() {}

    /** A switchable module: the key of its name in the menu and how to read its state. */
    public record Entry(String key, Predicate<VisualsConfig> on) {}

    public static final List<Entry> ENTRIES = List.of(
        new Entry("hits", c -> c.hitEffects),
        new Entry("killeffect", c -> c.killEffects),
        new Entry("trails", c -> c.trails),
        new Entry("targetesp", c -> c.targetEsp),
        new Entry("totem", c -> c.totemEffects),
        new Entry("nametags", c -> c.nametagHealth),
        new Entry("motionblur", c -> c.motionBlur),
        new Entry("crosshair", c -> c.crosshair),
        new Entry("nightvision", c -> c.nightVision),
        new Entry("freelook", c -> c.freeLook),
        new Entry("wpshow", c -> c.waypoints),
        new Entry("armorhud", c -> c.armorHud),
        new Entry("potionhud", c -> c.potionHud),
        new Entry("keystrokes", c -> c.keystrokes),
        new Entry("combathud", c -> c.combatHud),
        new Entry("itemhud", c -> c.itemHud),
        new Entry("damageind", c -> c.damageIndicator),
        new Entry("halo", c -> c.cosmeticHalo),
        new Entry("hat", c -> c.cosmeticHat),
        new Entry("wings", c -> c.cosmeticWings),
        new Entry("cape", c -> c.cosmeticCape),
        new Entry("mask", c -> c.cosmeticMask),
        new Entry("aura", c -> c.cosmeticAura),
        new Entry("glow", c -> c.cosmeticGlow)
    );

    public static String name(Entry e) {
        return I18n.get("winvisuals.gui.opt." + e.key());
    }

    /** Right-aligned list of the modules that are on right now. */
    public static void render(GuiGraphics g, Minecraft mc, VisualsConfig cfg) {
        List<String> names = new ArrayList<>();
        for (Entry e : ENTRIES) if (e.on().test(cfg)) names.add(name(e));
        if (names.isEmpty()) return;
        names.sort((a, b) -> mc.font.width(b) - mc.font.width(a));
        int w = 0;
        for (String n : names) w = Math.max(w, mc.font.width(n));
        w += 12;
        int rowH = 11;
        int x = g.guiWidth() - w - 4;
        int y = 6;
        int accent = 0xFF000000 | Palette.rgb(mc.level == null ? 0L : mc.level.getGameTime(), 0f);
        Huds.begin(g, "modules", x, y, w, names.size() * rowH);
        for (String n : names) {
            int tw = mc.font.width(n) + 10;
            int rx = g.guiWidth() - 4 - tw;
            g.fill(rx, y, rx + tw, y + rowH, Huds.fade(0xB20B0E18));
            g.fill(rx + tw - 2, y, rx + tw, y + rowH, Huds.fade(accent));
            g.drawString(mc.font, n, rx + 4, y + 2, Huds.fade(0xFFE8ECF6), false);
            y += rowH;
        }
        Huds.end(g);
    }
}
