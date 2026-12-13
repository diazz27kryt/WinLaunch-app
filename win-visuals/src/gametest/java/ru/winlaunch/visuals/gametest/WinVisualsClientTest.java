package ru.winlaunch.visuals.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.WinVisuals;
import ru.winlaunch.visuals.gui.WinVisualsScreen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Boots a real client, checks Right Shift opens the menu, and screenshots the sky and every tab. */
public class WinVisualsClientTest implements FabricClientGameTest {
    private static final Path SHOTS = Path.of(System.getProperty("java.io.tmpdir"), "wvshots");

    /** Writes the main framebuffer (world + GUI) to a PNG that CI prints afterwards. */
    private static void shot(ClientGameTestContext context, String name) {
        context.runOnClient(client -> Screenshot.takeScreenshot(client.getMainRenderTarget(), image -> {
            try (NativeImage img = image) {
                Files.createDirectories(SHOTS);
                img.writeToFile(SHOTS.resolve(name + ".png"));
                System.out.println("WVSHOT saved " + name);
            } catch (IOException e) {
                System.out.println("WVSHOT failed " + name + " " + e);
            }
        }));
        context.waitTicks(6);
    }

    private static void check(String name, boolean ok) {
        System.out.println("WVTEST " + name + "=" + ok);
        if (!ok) throw new AssertionError("Win Visuals check failed: " + name);
    }

    /** Five big categories; a real tap on a section header unfolds it. */
    private static void checkCategories(ClientGameTestContext context) {
        check("six-categories", WinVisualsScreen.categoryCount() == 6);
        context.runOnClient(client -> client.setScreen(new WinVisualsScreen()));
        context.waitTicks(10);
        shot(context, "wv_cat_folded");
        context.runOnClient(client -> ((WinVisualsScreen) client.screen).selectCategory(1));
        context.waitTicks(10);
        shot(context, "wv_cat_combat");
        double[] p = context.computeOnClient(client -> {
            double[] c = ((WinVisualsScreen) client.screen).tabCentre(2);
            double k = client.getWindow().getGuiScale();
            return new double[] {c[0] * k, c[1] * k};
        });
        context.getInput().setCursorPos(p[0], p[1]);
        context.waitTicks(2);
        context.getInput().holdMouse(0);
        context.waitTicks(2);
        context.getInput().releaseMouse(0);
        context.waitTicks(10);
        check("tap-unfolds-section", context.computeOnClient(client ->
            ((WinVisualsScreen) client.screen).openedSection().equals("totem")));
        shot(context, "wv_cat_totem");
    }

    /** A real press, move and release on the list must scroll it and must not switch anything. */
    private static void checkTouchScroll(ClientGameTestContext context, VisualsConfig cfg) {
        context.runOnClient(client -> ((WinVisualsScreen) client.screen).selectTab(2));
        context.waitTicks(5);
        boolean before = cfg.hitEffects;
        double[] p = context.computeOnClient(client -> {
            double[] c = ((WinVisualsScreen) client.screen).listCentre();
            double k = client.getWindow().getGuiScale();
            return new double[] {c[0] * k, c[1] * k, k};
        });
        context.getInput().setCursorPos(p[0], p[1]);
        context.waitTicks(2);
        context.getInput().holdMouse(0);
        context.waitTicks(2);
        for (int i = 1; i <= 6; i++) {
            context.getInput().setCursorPos(p[0], p[1] - i * 10 * p[2]);
            context.waitTicks(2);
        }
        context.getInput().releaseMouse(0);
        context.waitTicks(3);
        int scrolled = context.computeOnClient(client -> ((WinVisualsScreen) client.screen).scrollOffset());
        shot(context, "wv_gui_scrolled");
        check("drag-scrolls-list", scrolled > 0);
        check("drag-does-not-toggle", cfg.hitEffects == before);
    }

    /** Real attack key on a real mob: hit effects, every ESP style, no ESP through a wall, kill effect. */
    private static void checkCombat(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("gamemode creative @p");
        world.getServer().runCommand("tp @p ~ ~ ~ 0 28");
        context.waitTicks(10);
        world.getServer().runCommand("execute at @p run summon minecraft:cow ~ ~ ~2.2 {NoAI:1b,Silent:1b}");
        context.waitTicks(30);

        cfg.targetEsp = true;
        cfg.targetHud = true;
        for (VisualsConfig.EspStyle style : VisualsConfig.EspStyle.values()) {
            cfg.espStyle = style;
            long frames = ru.winlaunch.visuals.TargetEsp.frames();
            context.waitTicks(8);
            check("esp-" + style, ru.winlaunch.visuals.TargetEsp.frames() > frames);
            shot(context, "wv_esp_" + style.name().toLowerCase());
        }

        for (VisualsConfig.HitStyle style : VisualsConfig.HitStyle.values()) cfg.hitStyles.put(style.name(), true);
        cfg.hitEffects = true;
        long spawned = ru.winlaunch.visuals.PerfGovernor.spawnedTotal();
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(3);
        check("real-hit-spawns-particles", ru.winlaunch.visuals.PerfGovernor.spawnedTotal() > spawned);
        shot(context, "wv_hit");

        world.getServer().runCommand("execute at @p run fill ~-2 ~ ~1 ~2 ~3 ~1 minecraft:stone");
        context.waitTicks(15);
        long hidden = ru.winlaunch.visuals.TargetEsp.frames();
        context.waitTicks(10);
        check("esp-hidden-behind-wall", ru.winlaunch.visuals.TargetEsp.frames() == hidden);
        world.getServer().runCommand("execute at @p run fill ~-2 ~ ~1 ~2 ~3 ~1 minecraft:air");
        context.waitTicks(15);

        cfg.killEffects = true;
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(3);
        world.getServer().runCommand("kill @e[type=minecraft:cow]");
        context.waitTicks(5);
        check("real-kill-starts-effect", ru.winlaunch.visuals.KillEffects.active() > 0);
        shot(context, "wv_kill_real");
        cfg.targetEsp = false;
        cfg.targetHud = false;
        context.waitTicks(60);
    }

    /** All HUD panels with real armour, items and effects, then real damage from a known side. */
    private static void checkHuds(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        check("combat-hud-counted-real-hits", ru.winlaunch.visuals.Huds.hits() >= 2);
        world.getServer().runCommand("item replace entity @p armor.head with minecraft:diamond_helmet[damage=100]");
        world.getServer().runCommand("item replace entity @p armor.chest with minecraft:iron_chestplate[damage=200]");
        world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:diamond_sword[damage=40]");
        world.getServer().runCommand("effect give @p minecraft:speed 120 1");
        world.getServer().runCommand("gamemode survival @p");
        context.waitTicks(40);
        cfg.armorHud = true;
        cfg.potionHud = true;
        cfg.keystrokes = true;
        cfg.combatHud = true;
        cfg.itemHud = true;
        cfg.damageIndicator = true;
        long panels = ru.winlaunch.visuals.Huds.panels();
        context.waitTicks(10);
        check("hud-panels-drawn", ru.winlaunch.visuals.Huds.panels() > panels);
        int taken = ru.winlaunch.visuals.Huds.damageTaken();
        // Damage coming from the player's right side (yaw 0 looks along +Z, so right is -X).
        world.getServer().runCommand("execute at @p run damage @p 2 minecraft:mob_attack at ~-3 ~ ~");
        context.waitTicks(4);
        // Advancement pop-ups would cover the potion panel on the screenshot.
        context.runOnClient(client -> client.getToastManager().clear());
        context.waitTicks(1);
        shot(context, "wv_huds");
        check("damage-indicator-saw-damage", ru.winlaunch.visuals.Huds.damageTaken() > taken);
        world.getServer().runCommand("gamemode creative @p");
        cfg.armorHud = false;
        cfg.potionHud = false;
        cfg.keystrokes = false;
        cfg.combatHud = false;
        cfg.itemHud = false;
        cfg.damageIndicator = false;
    }

    private static void drag(ClientGameTestContext context, double fromX, double fromY, double toX, double toY) {
        double k = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
        context.getInput().setCursorPos(fromX * k, fromY * k);
        context.waitTicks(2);
        context.getInput().holdMouse(0);
        context.waitTicks(2);
        for (int i = 1; i <= 4; i++) {
            context.getInput().setCursorPos((fromX + (toX - fromX) * i / 4) * k, (fromY + (toY - fromY) * i / 4) * k);
            context.waitTicks(2);
        }
        context.getInput().releaseMouse(0);
        context.waitTicks(3);
    }

    /** Menu extras: themes, search, favourites, colour picker, HUD editor and profiles. */
    private static void checkMenuExtras(ClientGameTestContext context, VisualsConfig cfg) {
        context.runOnClient(client -> client.setScreen(new WinVisualsScreen()));
        context.waitTicks(5);
        cfg.theme = VisualsConfig.Theme.VIOLET;
        context.waitTicks(5);
        shot(context, "wv_theme");
        context.runOnClient(client -> ((WinVisualsScreen) client.screen).setQuery("totem"));
        context.waitTicks(5);
        check("search-finds-rows", context.computeOnClient(client -> ((WinVisualsScreen) client.screen).rowCount()) > 3);
        shot(context, "wv_search");
        context.runOnClient(client -> {
            cfg.favorites.clear();
            ((WinVisualsScreen) client.screen).toggleFavorite("hits:hits");
            ((WinVisualsScreen) client.screen).showFavorites();
        });
        context.waitTicks(5);
        check("favorites-list", context.computeOnClient(client -> ((WinVisualsScreen) client.screen).rowCount()) == 1);
        shot(context, "wv_favorites");

        String[] picked = {"3366FF"};
        context.runOnClient(client -> client.setScreen(new ru.winlaunch.visuals.gui.ColorPickerScreen(
            client.screen, () -> picked[0], v -> picked[0] = v)));
        context.waitTicks(5);
        shot(context, "wv_picker");
        context.runOnClient(client -> ((ru.winlaunch.visuals.gui.ColorPickerScreen) client.screen).accept());
        context.waitTicks(3);
        check("picker-keeps-color(" + picked[0] + ")", picked[0].equals("3366FF") && cfg.recentColors.contains("3366FF"));

        cfg.hudLayout.clear();
        context.runOnClient(client -> client.setScreen(new ru.winlaunch.visuals.gui.HudEditorScreen(client.screen)));
        context.waitTicks(5);
        int[] r = context.computeOnClient(client -> ru.winlaunch.visuals.Huds.rect("keys",
            client.screen.width, client.screen.height));
        drag(context, r[0] + 8, r[1] + 8, r[0] + 78, r[1] + 40);
        check("hud-editor-drag-moves-panel", cfg.hud("keys").x > 40 && cfg.hud("keys").y > 15);
        shot(context, "wv_hudedit");
        context.runOnClient(client -> client.setScreen(null));

        cfg.maxParticles = 333;
        check("profile-save", ru.winlaunch.visuals.Profiles.save(1));
        ru.winlaunch.visuals.Profiles.apply(ru.winlaunch.visuals.Profiles.Builtin.WEAK_PHONE);
        check("builtin-profile", cfg.maxParticles == 80);
        check("profile-load", ru.winlaunch.visuals.Profiles.load(1) && cfg.maxParticles == 333);
        cfg.theme = VisualsConfig.Theme.MONO;
        cfg.maxParticles = 300;
        cfg.favorites.clear();
        context.waitTicks(5);
    }

    /** Crosshair, block outline, totem effects (including a real totem pop), hit sounds and new cosmetics. */
    private static void checkNewVisuals(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("tp @p ~ ~ ~ 0 55");
        context.waitTicks(20);
        cfg.crosshair = true;
        cfg.crosshairStyle = VisualsConfig.CrosshairStyle.CIRCLE;
        cfg.crosshairColor = "5CF2C0";
        cfg.blockOutline = true;
        cfg.outlineStyle = VisualsConfig.OutlineStyle.FILLED;
        cfg.outlineWidth = 2f;
        long crosshairs = ru.winlaunch.visuals.Crosshair.drawn();
        long outlines = ru.winlaunch.visuals.WorldExtras.outlines();
        context.waitTicks(10);
        check("custom-crosshair-drawn", ru.winlaunch.visuals.Crosshair.drawn() > crosshairs);
        check("block-outline-drawn", ru.winlaunch.visuals.WorldExtras.outlines() > outlines);
        shot(context, "wv_crosshair_outline");
        cfg.outlineStyle = VisualsConfig.OutlineStyle.CORNERS;
        cfg.crosshairStyle = VisualsConfig.CrosshairStyle.CROSS;
        context.waitTicks(5);
        shot(context, "wv_crosshair_corners");
        cfg.crosshair = false;
        cfg.blockOutline = false;

        for (VisualsConfig.HitSound sound : VisualsConfig.HitSound.values()) {
            cfg.hitSound = sound;
            context.runOnClient(client -> ru.winlaunch.visuals.HitSounds.play(client.level, client.player));
        }
        cfg.hitSound = VisualsConfig.HitSound.OFF;

        world.getServer().runCommand("tp @p ~ ~ ~ 0 5");
        context.waitTicks(20);
        for (VisualsConfig.TotemStyle style : VisualsConfig.TotemStyle.values()) {
            long spawned = ru.winlaunch.visuals.PerfGovernor.spawnedTotal();
            context.runOnClient(client -> ru.winlaunch.visuals.TotemEffects.preview(client.level, client.player.getX(),
                client.player.getY(), client.player.getZ() + 4.0, 180f, style));
            context.waitTicks(8);
            shot(context, "wv_totem_" + style.name().toLowerCase());
            context.waitTicks(40);
            check("totem-" + style, ru.winlaunch.visuals.PerfGovernor.spawnedTotal() > spawned
                && ru.winlaunch.visuals.TotemEffects.active() == 0);
        }

        // A real totem pop: the server reports it and the network hook must start the effect.
        cfg.totemEffects = true;
        world.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:totem_of_undying");
        world.getServer().runCommand("gamemode survival @p");
        context.waitTicks(30);
        world.getServer().runCommand("damage @p 100 minecraft:magic");
        context.waitTicks(4);
        check("real-totem-pop-starts-effect", ru.winlaunch.visuals.TotemEffects.active() > 0);
        world.getServer().runCommand("gamemode creative @p");
        world.getServer().runCommand("effect clear @p");
        cfg.totemEffects = false;
        context.waitTicks(50);

        cfg.cosmeticCape = true;
        cfg.cosmeticMask = true;
        cfg.cosmeticAura = true;
        world.getServer().runCommand("tp @p ~ ~ ~ 20 12");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        context.waitTicks(15);
        shot(context, "wv_cos2_back");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(10);
        shot(context, "wv_cos2_front");
        // Without armour the cape and mask can be checked on the screenshot as well.
        for (String slot : new String[] {"armor.head", "armor.chest"}) {
            world.getServer().runCommand("item replace entity @p " + slot + " with minecraft:air");
        }
        context.runOnClient(client -> client.getToastManager().clear());
        context.waitTicks(10);
        shot(context, "wv_cos3_front");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        context.waitTicks(10);
        shot(context, "wv_cos3_back");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        cfg.cosmeticCape = false;
        cfg.cosmeticMask = false;
        cfg.cosmeticAura = false;
    }

    /** The cosmetic update: capes, hats, glasses, auras and the silhouette glow, from the front and from behind. */
    private static void checkCosmeticUpdate(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("gamemode creative @p");
        for (String slot : new String[] {"armor.head", "armor.chest", "armor.legs", "armor.feet"}) {
            world.getServer().runCommand("item replace entity @p " + slot + " with minecraft:air");
        }
        world.getServer().runCommand("tp @p ~ ~ ~ 20 12");
        context.runOnClient(client -> {
            client.getToastManager().clear();
            client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        });
        context.waitTicks(20);
        long before = ru.winlaunch.visuals.cosmetic.CosmeticsLayer.drawn();
        cfg.cosmeticCape = true;
        cfg.capeDesign = VisualsConfig.CapeDesign.WINVISUALS;
        context.waitTicks(10);
        check("cosmetic-layer-drawn", ru.winlaunch.visuals.cosmetic.CosmeticsLayer.drawn() > before);
        shot(context, "wv_cos4_cape_back");
        cfg.capeDesign = VisualsConfig.CapeDesign.COLOR;
        context.waitTicks(5);
        shot(context, "wv_cos4_cape_color");
        cfg.cosmeticCape = false;

        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(10);
        cfg.cosmeticHat = true;
        for (VisualsConfig.HatStyle style : VisualsConfig.HatStyle.values()) {
            cfg.hatStyle = style;
            context.waitTicks(8);
            shot(context, "wv_cos4_hat_" + style.name().toLowerCase());
        }
        cfg.cosmeticHat = false;
        for (VisualsConfig.GlassesStyle style : VisualsConfig.GlassesStyle.values()) {
            if (style == VisualsConfig.GlassesStyle.OFF) continue;
            cfg.glasses = style;
            context.waitTicks(8);
            shot(context, "wv_cos4_glasses_" + style.name().toLowerCase());
        }
        cfg.glasses = VisualsConfig.GlassesStyle.OFF;
        cfg.cosmeticAura = true;
        for (VisualsConfig.AuraStyle style : VisualsConfig.AuraStyle.values()) {
            cfg.auraStyle = style;
            context.waitTicks(8);
            shot(context, "wv_cos4_aura_" + style.name().toLowerCase());
        }
        cfg.cosmeticAura = false;
        cfg.cosmeticGlow = true;
        context.waitTicks(8);
        shot(context, "wv_cos4_glow");
        // Everything at once must still draw without errors.
        cfg.cosmeticHat = true;
        cfg.hatStyle = VisualsConfig.HatStyle.SANTA;
        cfg.glasses = VisualsConfig.GlassesStyle.PIXEL;
        cfg.cosmeticCape = true;
        cfg.cosmeticAura = true;
        cfg.auraStyle = VisualsConfig.AuraStyle.HELIX;
        context.waitTicks(8);
        shot(context, "wv_cos4_all_front");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        context.waitTicks(8);
        shot(context, "wv_cos4_all_back");
        cfg.cosmeticHat = false;
        cfg.glasses = VisualsConfig.GlassesStyle.OFF;
        cfg.cosmeticCape = false;
        cfg.cosmeticAura = false;
        cfg.cosmeticGlow = false;
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    /** A kill must play the effect picked in the menu, not another one. */
    private static void checkKillSelection(ClientGameTestContext context, VisualsConfig cfg) {
        cfg.killRandom = false;
        for (VisualsConfig.KillMode mode : VisualsConfig.KillMode.values()) {
            context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.clear());
            cfg.killEdit = mode;
            context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.start(client.level, client.player));
            check("kill-selected-" + mode, context.computeOnClient(client ->
                ru.winlaunch.visuals.KillEffects.lastMode() == mode));
        }
        context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.clear());
        cfg.killEdit = VisualsConfig.KillMode.EXPLOSION;
    }

    /** Every stretch ratio must scale the world projection horizontally and leave it alone vertically. */
    private static void checkStretch(ClientGameTestContext context, VisualsConfig cfg) {
        float[] normal = context.computeOnClient(client -> {
            var m = client.gameRenderer.getProjectionMatrix(70f);
            return new float[] {m.m00(), m.m11(), (float) client.getWindow().getWidth() / client.getWindow().getHeight()};
        });
        shot(context, "wv_stretch_off");
        for (VisualsConfig.Stretch s : VisualsConfig.Stretch.values()) {
            cfg.stretch = s;
            float[] now = context.computeOnClient(client -> {
                var m = client.gameRenderer.getProjectionMatrix(70f);
                return new float[] {m.m00(), m.m11()};
            });
            float expected = s == VisualsConfig.Stretch.OFF ? 1f : Math.max(1f, normal[2] / s.ratio);
            check("stretch-" + s, Math.abs(now[0] / normal[0] - expected) < 0.001f && now[1] == normal[1]);
        }
        cfg.stretch = VisualsConfig.Stretch.R4_3;
        context.waitTicks(5);
        shot(context, "wv_stretch_43");
        cfg.stretch = VisualsConfig.Stretch.OFF;
    }

    /** Each trail type alone must create particles. */
    private static void checkTrails(ClientGameTestContext context, VisualsConfig cfg) {
        cfg.trails = true;
        cfg.trailDensity = 6;
        for (VisualsConfig.TrailType type : VisualsConfig.TrailType.values()) {
            if (isRibbon(type)) continue;
            for (VisualsConfig.TrailType other : VisualsConfig.TrailType.values()) {
                cfg.trailTypes.put(other.name(), other == type);
            }
            long spawned = ru.winlaunch.visuals.PerfGovernor.spawnedTotal();
            // Some trails only emit on a random share of ticks.
            for (int i = 0; i < 20; i++) {
                context.runOnClient(client -> ru.winlaunch.visuals.TrailEffects.tick(client.level, client.player, 0.3, 0.0));
                context.waitTicks(1);
            }
            check("trail-" + type, ru.winlaunch.visuals.PerfGovernor.spawnedTotal() > spawned);
        }
    }

    private static boolean isRibbon(VisualsConfig.TrailType t) {
        return t == VisualsConfig.TrailType.RIBBON || t == VisualsConfig.TrailType.DOUBLE_SPIRAL
            || t == VisualsConfig.TrailType.TAIL || t == VisualsConfig.TrailType.DASH;
    }

    /** Ribbon trails: run the player along a curve, every ribbon type must be drawn and is photographed. */
    private static void checkRibbons(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        cfg.trails = true;
        cfg.trailSize = 1.3f;
        cfg.trailLength = 1.4f;
        world.getServer().runCommand("time set noon");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        for (VisualsConfig.TrailType type : VisualsConfig.TrailType.values()) {
            if (!isRibbon(type)) continue;
            for (VisualsConfig.TrailType other : VisualsConfig.TrailType.values()) {
                cfg.trailTypes.put(other.name(), other == type);
            }
            ru.winlaunch.visuals.RibbonTrails.clear();
            long before = ru.winlaunch.visuals.RibbonTrails.frames();
            for (int i = 0; i < 34; i++) {
                world.getServer().runCommand("execute as @p at @s run tp @s ^ ^ ^0.35 ~7 ~");
                context.runOnClient(client -> ru.winlaunch.visuals.TrailEffects.tick(client.level, client.player, 0.35, 0.0));
                context.waitTicks(1);
            }
            shot(context, "wv_ribbon_" + type.name().toLowerCase());
            check("ribbon-" + type, ru.winlaunch.visuals.RibbonTrails.frames() > before);
        }
        for (VisualsConfig.TrailType other : VisualsConfig.TrailType.values()) {
            cfg.trailTypes.put(other.name(), other == VisualsConfig.TrailType.PARTICLE);
        }
        cfg.trailSize = 1.0f;
        cfg.trailLength = 1.0f;
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    /** Every kill effect runs to its end in front of the player and creates particles. */
    private static void checkKillModes(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("effect clear @p");
        world.getServer().runCommand("tp @p ~ ~ ~ 0 0");
        context.waitTicks(60);
        for (VisualsConfig.KillMode mode : VisualsConfig.KillMode.values()) {
            long spawned = ru.winlaunch.visuals.PerfGovernor.spawnedTotal();
            context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.start(client.level,
                client.player.getX(), client.player.getY(), client.player.getZ() + 6.0, 1.8, mode));
            context.waitTicks(13);
            shot(context, "wv_killmode_" + mode.name().toLowerCase());
            if (mode == VisualsConfig.KillMode.PITBIKE) {
                // The shot itself takes 6 ticks, so this one shows the bike carrying the victim away.
                shot(context, "wv_pitbike_away");
                context.waitTicks(40);
                context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.start(client.level,
                    client.player.getX(), client.player.getY(), client.player.getZ() + 3.2, 1.8, mode));
                context.waitTicks(11);
                world.getServer().runCommand("tp @p ~ ~ ~ 18 12");
                shot(context, "wv_pitbike_close");
                world.getServer().runCommand("tp @p ~ ~ ~ 0 0");
            }
            if (mode == VisualsConfig.KillMode.UFO || mode == VisualsConfig.KillMode.DRAGON) {
                context.waitTicks(4);
                shot(context, "wv_killmode_" + mode.name().toLowerCase() + "_b");
            }
            context.waitTicks(50);
            check("kill-" + mode, ru.winlaunch.visuals.PerfGovernor.spawnedTotal() > spawned
                && ru.winlaunch.visuals.KillEffects.active() == 0);
        }
    }

    /** The particle limit of the menu is a hard cap. */
    private static void checkLimit(ClientGameTestContext context, VisualsConfig cfg) {
        context.waitTicks(60);
        cfg.maxParticles = 40;
        context.runOnClient(client -> {
            for (int i = 0; i < 20; i++) {
                ru.winlaunch.visuals.HitEffects.preview(client.level, client.player.getX(), client.player.getY(),
                    client.player.getZ() + 4.0);
            }
        });
        int alive = context.computeOnClient(client -> ru.winlaunch.visuals.PerfGovernor.particles());
        check("particle-limit(alive=" + alive + ")", alive <= 40);
        cfg.maxParticles = 300;
    }

    /** The main menu of the game: still wallpaper by default, a real tap on the switch cycles through all of them. */
    private static void checkTitle(ClientGameTestContext context) {
        context.waitTicks(60);
        check("title-screen-is-open", context.computeOnClient(client ->
            client.screen instanceof net.minecraft.client.gui.screens.TitleScreen));
        check("wallpaper-default-still", ru.winlaunch.visuals.TitleWallpaper.index() == 0);
        long drawn = ru.winlaunch.visuals.TitleWallpaper.drawn();
        context.waitTicks(10);
        check("wallpaper-drawn", ru.winlaunch.visuals.TitleWallpaper.drawn() > drawn);
        shot(context, "wv_title_0");
        tap(context, 5, -1);
        check("wallpaper-menu-opens", context.computeOnClient(client ->
            client.screen instanceof ru.winlaunch.visuals.WallpaperScreen));
        shot(context, "wv_wall_menu");
        for (int i = 1; i < ru.winlaunch.visuals.TitleWallpaper.COUNT; i++) {
            tap(context, -1, i);
            context.waitTicks(30);
            final int want = i;
            check("wallpaper-pick-" + i, ru.winlaunch.visuals.TitleWallpaper.index() == want);
            shot(context, "wv_title_" + i);
            context.waitTicks(20);
            shot(context, "wv_title_" + i + "b");
        }
        tap(context, -1, 0);
        check("wallpaper-back-to-default", ru.winlaunch.visuals.TitleWallpaper.index() == 0);
        context.runOnClient(client -> client.screen.onClose());
        context.waitTicks(10);
        check("back-returns-to-title", context.computeOnClient(client ->
            client.screen instanceof net.minecraft.client.gui.screens.TitleScreen));
    }

    /** A real tap on a title button (button >= 0) or on a preview of the wallpaper menu (preview >= 0). */
    private static void tap(ClientGameTestContext context, int button, int preview) {
        double[] p = context.computeOnClient(client -> {
            int[] a = button >= 0
                ? ru.winlaunch.visuals.TitleWallpaper.area(client.screen.width, client.screen.height, button)
                : ru.winlaunch.visuals.WallpaperScreen.thumb(client.screen.width, client.screen.height, preview);
            double k = client.getWindow().getGuiScale();
            return new double[] {(a[0] + a[2] / 2.0) * k, (a[1] + a[3] / 2.0) * k};
        });
        context.getInput().setCursorPos(p[0], p[1]);
        context.waitTicks(2);
        context.getInput().holdMouse(0);
        context.waitTicks(2);
        context.getInput().releaseMouse(0);
        context.waitTicks(10);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        // Software rendering on a CI runner is slow, so keep chunk generation and drawing minimal.
        context.runOnClient(client -> {
            client.options.menuBackgroundBlurriness().set(0);   // the blur post-pass takes seconds per frame on software GL
            client.options.renderDistance().set(2);
            client.options.simulationDistance().set(5);
            client.options.framerateLimit().set(10);   // keep the CPU free for the server while it generates the world
        });
        checkTitle(context);
        try (TestSingleplayerContext world = context.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(ui -> {
                // A flat world is far cheaper to generate on a slow CI runner.
                for (var entry : ui.getNormalPresetList()) {
                    if (entry.preset() != null && entry.preset().is(WorldPresets.FLAT)) {
                        ui.setWorldType(entry);
                        break;
                    }
                }
                ui.setGenerateStructures(false);
            })
            .create()) {
            context.runOnClient(client -> {
                client.options.renderDistance().set(3);
                client.options.framerateLimit().set(30);
            });
            // A mob must not kill the test player in the middle of the night screenshots.
            world.getServer().runCommand("difficulty peaceful");
            world.getServer().runCommand("gamemode creative @p");
            world.getServer().runCommand("time set midnight");
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("tp @p ~ ~ ~ 20 -38");
            world.getClientWorld().waitForChunksRender();
            context.waitTicks(40);

            VisualsConfig cfg = VisualsConfig.get();
            cfg.enabled = true;
            // CI renders in software, so the adaptive control would only degrade the screenshots.
            cfg.perfMode = VisualsConfig.PerfMode.OFF;
            cfg.auroraSky = true;
            cfg.skyStars = true;
            cfg.skyNebula = true;
            context.waitTicks(10);
            shot(context, "wv_sky_a");
            world.getServer().runCommand("tp @p ~ ~ ~ 200 -60");
            context.waitTicks(10);
            shot(context, "wv_sky_b");
            world.getServer().runCommand("tp @p ~ ~ ~ 20 -12");
            context.waitTicks(10);
            shot(context, "wv_sky_horizon");

            // Every sky preset, looked at from a direction where its main feature is in view.
            for (VisualsConfig.SkyPreset preset : VisualsConfig.SkyPreset.values()) {
                cfg.skyPreset = preset;
                String view = switch (preset) {
                    case BLOOD, FULLMOON, ECLIPSE -> "212 -30";
                    case BLACKHOLE -> "209 -22";
                    case ANCIENT -> "148 -19";
                    default -> "20 -40";
                };
                world.getServer().runCommand("tp @p ~ ~ ~ " + view);
                context.waitTicks(8);
                shot(context, "wv_skyp_" + preset.name().toLowerCase());
            }
            cfg.skyPreset = VisualsConfig.SkyPreset.COSMIC;
            world.getServer().runCommand("tp @p ~ ~ ~ 20 -12");
            context.waitTicks(4);

            // Freelook: the camera turns half way round while the player keeps looking where it looked.
            context.runOnClient(client -> {
                cfg.freeLook = true;
                cfg.freeLookThird = true;
                ru.winlaunch.visuals.FreeLook.testHold = true;
            });
            context.waitTicks(4);
            context.runOnClient(client -> ru.winlaunch.visuals.FreeLook.turn(1000, 100));
            context.waitTicks(8);
            shot(context, "wv_freelook_on");
            context.runOnClient(client -> {
                float playerYaw = client.player.getYRot();
                float camYaw = ru.winlaunch.visuals.FreeLook.yaw();
                if (Math.abs(net.minecraft.util.Mth.wrapDegrees(camYaw - playerYaw)) < 20f) {
                    throw new AssertionError("freelook did not turn the camera away from the player");
                }
                ru.winlaunch.visuals.FreeLook.testHold = false;
            });
            context.waitTicks(6);
            shot(context, "wv_freelook_off");

            // Right Shift must open the menu.
            context.getInput().pressKey(WinVisuals.openKey());
            context.waitTicks(10);
            boolean opened = context.computeOnClient(client -> client.screen instanceof WinVisualsScreen);
            System.out.println("WVTEST right-shift-opens-menu=" + opened);
            if (!opened) {
                throw new AssertionError("Right Shift did not open the Win Visuals menu");
            }
            context.waitTicks(30);
            shot(context, "wv_gui_0");
            for (int tab = 1; tab < WinVisualsScreen.tabCount(); tab++) {
                final int t = tab;
                context.runOnClient(client -> ((WinVisualsScreen) client.screen).selectTab(t));
                context.waitTicks(10);
                shot(context, "wv_gui_" + tab);
            }
            checkCategories(context);
            checkTouchScroll(context, cfg);
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)));
            context.waitTicks(5);
            check("pause-menu-has-button", context.computeOnClient(client ->
                net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(client.screen).stream()
                    .anyMatch(b -> b.getMessage().getString().equals("WinVisuals"))));
            shot(context, "wv_pause");

            context.runOnClient(client -> client.setScreen(null));
            cfg.auroraSky = false;
            cfg.skyNebula = false;
            cfg.skyStars = false;
            context.waitTicks(5);
            shot(context, "wv_sky_effects_off");

            // Own particles: spawn every effect on the player and screenshot it from behind.
            cfg.color = "FF8FB8";
            world.getServer().runCommand("tp @p ~ ~ ~ 20 20");
            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            context.waitTicks(10);
            context.runOnClient(client -> {
                ru.winlaunch.visuals.Effects.landing(client.level, client.player);
                ru.winlaunch.visuals.HitEffects.hit(client.level, client.player, false);
                ru.winlaunch.visuals.TrailEffects.tick(client.level, client.player, 1.5, 0.0);
            });
            context.waitTicks(4);
            shot(context, "wv_particles");

            // Cosmetics: from behind and from the front, first the reference look, then the halo.
            world.getServer().runCommand("difficulty peaceful");
            world.getServer().runCommand("time set 12800");
            world.getServer().runCommand("tp @p ~ ~ ~ 20 12");
            cfg.cosmeticHat = true;
            cfg.cosmeticWings = true;
            context.waitTicks(80);
            shot(context, "wv_cosmetic_back");
            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            context.waitTicks(10);
            shot(context, "wv_cosmetic_front");
            cfg.cosmeticHat = false;
            cfg.cosmeticHalo = true;
            context.waitTicks(10);
            shot(context, "wv_cosmetic_halo");

            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
            cfg.cosmeticHalo = false;
            cfg.cosmeticWings = false;
            checkCombat(context, world, cfg);
            checkHuds(context, world, cfg);
            checkMenuExtras(context, cfg);
            checkNewVisuals(context, world, cfg);
            checkCosmeticUpdate(context, world, cfg);
            checkKillSelection(context, cfg);
            checkStretch(context, cfg);
            checkTrails(context, cfg);
            checkRibbons(context, world, cfg);
            checkKillModes(context, world, cfg);
            checkLimit(context, cfg);
            System.out.println("WVTEST done");
        }
    }
}
