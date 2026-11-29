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

/** Footage branch only: records real gameplay of the mod, one PNG per game tick (20 fps). */
public class WinVisualsClientTest implements FabricClientGameTest {
    private static final Path SHOTS = Path.of(System.getProperty("java.io.tmpdir"), "wvshots");

    private static final Path FRAMES = Path.of(System.getProperty("java.io.tmpdir"), "wvframes");

    private static void frames(ClientGameTestContext context, String clip, int count) {
        Path dir = FRAMES.resolve(clip);
        int start = dir.toFile().isDirectory() ? dir.toFile().list().length : 0;
        for (int i = 0; i < count; i++) {
            Path file = dir.resolve(String.format("%05d.png", start + i));
            context.runOnClient(client -> {
                client.getToastManager().clear();
                Screenshot.takeScreenshot(client.getMainRenderTarget(), image -> {
                    try (NativeImage img = image) {
                        Files.createDirectories(dir);
                        img.writeToFile(file);
                    } catch (IOException e) {
                        System.out.println("WVREC failed " + file + " " + e);
                    }
                });
            });
            context.waitTick();
        }
        context.waitTicks(4);
        System.out.println("WVREC " + clip + " " + dir.toFile().list().length);
    }

    private static void run(TestSingleplayerContext world, String command) {
        world.getServer().runCommand(command);
    }

    private static void size(ClientGameTestContext context, int w, int h, int scale) {
        context.runOnClient(client -> {
            client.options.guiScale().set(scale);
            client.getWindow().setWindowed(w, h);
            client.resizeDisplay();
        });
        context.waitTicks(20);
    }

    private static void camera(ClientGameTestContext context, net.minecraft.client.CameraType type) {
        context.runOnClient(client -> client.options.setCameraType(type));
        context.waitTicks(5);
    }

    private static void mob(ClientGameTestContext context, TestSingleplayerContext world, String at) {
        run(world, "kill @e[type=!minecraft:player]");
        context.waitTicks(40);
        run(world, "execute at @p run summon minecraft:husk " + at
            + " {NoAI:1b,Silent:1b,PersistenceRequired:1b,Health:1f,Rotation:[180f,0f]}");
        context.waitTicks(20);
    }

    /** A real attack-key kill; with mode == null the kill effects stay off. */
    private static void kill(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg,
                             String clip, VisualsConfig.KillMode mode, String at, int after) {
        cfg.killEffects = false;
        context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.clear());
        mob(context, world, at);
        cfg.killEffects = mode != null;
        if (mode != null) cfg.killEdit = mode;
        frames(context, clip, 16);
        context.getInput().pressKey(options -> options.keyAttack);
        frames(context, clip, after);
        context.waitTicks(40);
    }

    private static void menu(ClientGameTestContext context, String section, String clip) {
        context.runOnClient(client -> client.setScreen(new WinVisualsScreen()));
        context.waitTicks(10);
        int index = java.util.List.of("sky", "visuals", "hits", "kill", "totem", "target", "particles", "trails",
            "cosmetics", "hud", "crosshair", "stretch", "interface", "performance", "settings").indexOf(section);
        context.runOnClient(client -> ((WinVisualsScreen) client.screen).selectTab(index));
        context.waitTicks(10);
        frames(context, clip, 4);
        context.runOnClient(client -> client.setScreen(null));
        context.waitTicks(10);
    }

    private static void record(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        var first = net.minecraft.client.CameraType.FIRST_PERSON;
        run(world, "difficulty easy");
        run(world, "gamerule spawn_mobs false");
        run(world, "time set noon");
        run(world, "weather clear");
        run(world, "gamemode creative @p");

        // Menu screens in landscape.
        size(context, 1280, 720, 2);
        cfg.killEffects = true;
        cfg.killEdit = VisualsConfig.KillMode.UFO;
        menu(context, "kill", "menu_kill");
        cfg.totemEffects = true;
        menu(context, "totem", "menu_totem");
        cfg.totemEffects = false;
        cfg.armorHud = true;
        menu(context, "hud", "menu_hud");
        cfg.armorHud = false;

        // Gameplay natively in 9:16.
        size(context, 720, 1280, 3);
        run(world, "tp @p ~ ~ ~ 0 12");
        context.waitTicks(40);
        kill(context, world, cfg, "kill_plain", null, "~ ~ ~4.4", 40);
        for (VisualsConfig.KillMode mode : new VisualsConfig.KillMode[] {VisualsConfig.KillMode.EXPLOSION,
                VisualsConfig.KillMode.DRAGON, VisualsConfig.KillMode.ANVIL}) {
            kill(context, world, cfg, "kill_" + mode.name().toLowerCase(), mode, "~ ~ ~4.4", 60);
        }
        run(world, "tp @p ~ ~ ~ 0 -2");
        kill(context, world, cfg, "ufo_a", VisualsConfig.KillMode.UFO, "~ ~ ~4.6", 70);
        run(world, "tp @p ~ ~ ~ 45 -4");
        context.waitTicks(10);
        kill(context, world, cfg, "ufo_b", VisualsConfig.KillMode.UFO, "~-3.2 ~ ~3.2", 70);
        cfg.killEffects = false;
        run(world, "kill @e[type=!minecraft:player]");

        // Totem: real pops, seen from the front.
        run(world, "tp @p ~ ~ ~ 0 8");
        camera(context, net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        VisualsConfig.TotemStyle[] styles = {null, VisualsConfig.TotemStyle.GOLD, VisualsConfig.TotemStyle.PHOENIX,
            VisualsConfig.TotemStyle.ANGEL, VisualsConfig.TotemStyle.LIGHTNING, VisualsConfig.TotemStyle.SAKURA};
        for (VisualsConfig.TotemStyle style : styles) {
            String clip = "totem_" + (style == null ? "plain" : style.name().toLowerCase());
            cfg.totemEffects = style != null;
            if (style != null) cfg.totemStyle = style;
            run(world, "gamemode survival @p");
            run(world, "item replace entity @p weapon.offhand with minecraft:totem_of_undying");
            context.waitTicks(30);
            frames(context, clip, 10);
            run(world, "damage @p 100 minecraft:magic");
            frames(context, clip, 45);
            run(world, "gamemode creative @p");
            run(world, "effect clear @p");
            context.waitTicks(40);
        }
        cfg.totemEffects = false;
        camera(context, first);

        // Armour HUD with real wear. Resistance V keeps health, the armour still takes the damage.
        run(world, "tp @p ~ ~ ~ 0 8");
        run(world, "item replace entity @p armor.head with minecraft:golden_helmet");
        run(world, "item replace entity @p armor.chest with minecraft:golden_chestplate");
        run(world, "item replace entity @p armor.legs with minecraft:golden_leggings");
        run(world, "item replace entity @p armor.feet with minecraft:golden_boots");
        run(world, "item replace entity @p weapon.mainhand with minecraft:diamond_sword");
        run(world, "gamemode survival @p");
        run(world, "effect give @p minecraft:resistance 600 4 true");
        cfg.armorHud = true;
        context.waitTicks(30);
        frames(context, "armor", 30);
        for (int i = 0; i < 9; i++) {
            run(world, "execute at @p run damage @p 24 minecraft:mob_attack at ~ ~ ~3");
            frames(context, "armor", 16);
        }
        frames(context, "armor", 20);

        // All information panels while walking and hitting.
        cfg.potionHud = true;
        cfg.keystrokes = true;
        cfg.combatHud = true;
        cfg.itemHud = true;
        cfg.damageIndicator = true;
        cfg.targetHud = true;
        run(world, "effect give @p minecraft:speed 300 0");
        context.getInput().holdKey(options -> options.keyUp);
        frames(context, "hud_move", 50);
        context.getInput().releaseKey(options -> options.keyUp);
        run(world, "execute at @p run summon minecraft:husk ~ ~ ~2.4 {NoAI:1b,Silent:1b,PersistenceRequired:1b}");
        context.waitTicks(25);
        for (int i = 0; i < 7; i++) {
            context.getInput().pressKey(options -> options.keyAttack);
            frames(context, "hud_fight", 14);
            if (i % 2 == 1) run(world, "execute at @p run damage @p 8 minecraft:mob_attack at ~-3 ~ ~");
        }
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
                client.options.renderDistance().set(5);
                client.options.framerateLimit().set(30);
            });
            VisualsConfig cfg = VisualsConfig.get();
            cfg.enabled = true;
            cfg.perfMode = VisualsConfig.PerfMode.OFF;
            context.runOnClient(client -> {
                client.getLanguageManager().setSelected("ru_ru");
                client.options.languageCode = "ru_ru";
                client.reloadResourcePacks();
            });
            context.waitTicks(100);
            record(context, world, cfg);
            System.out.println("WVTEST done");
        }
    }
}
