package ru.winlaunch.visuals.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import ru.winlaunch.visuals.VisualsConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Footage branch only: records the cosmetics in real gameplay, one PNG per game tick, with the whole GUI hidden. */
public class WinVisualsClientTest implements FabricClientGameTest {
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

    private static void camera(ClientGameTestContext context, CameraType type) {
        context.runOnClient(client -> client.options.setCameraType(type));
        context.waitTicks(8);
    }

    private static void none(VisualsConfig cfg) {
        cfg.cosmeticHalo = false;
        cfg.cosmeticHat = false;
        cfg.cosmeticWings = false;
        cfg.cosmeticCape = false;
        cfg.cosmeticMask = false;
        cfg.cosmeticAura = false;
        cfg.cosmeticGlow = false;
        cfg.glasses = VisualsConfig.GlassesStyle.OFF;
    }

    private static void hat(ClientGameTestContext context, VisualsConfig cfg, String clip, VisualsConfig.HatStyle hat,
                            VisualsConfig.GlassesStyle glasses) {
        none(cfg);
        cfg.cosmeticHat = true;
        cfg.hatStyle = hat;
        cfg.glasses = glasses;
        context.waitTicks(6);
        frames(context, clip, 40);
    }

    private static void aura(ClientGameTestContext context, VisualsConfig cfg, String clip, VisualsConfig.AuraStyle style) {
        none(cfg);
        cfg.cosmeticAura = true;
        cfg.cosmeticGlow = true;
        cfg.auraStyle = style;
        context.waitTicks(6);
        frames(context, clip, 44);
    }

    private static void record(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        run(world, "difficulty peaceful");
        run(world, "gamerule spawn_mobs false");
        run(world, "time set 13200");
        run(world, "gamerule advance_time false");
        run(world, "weather clear");
        run(world, "gamemode creative @p");
        cfg.showIsland = false;
        cfg.showHud = false;
        cfg.showFps = false;
        cfg.colorMode = VisualsConfig.ColorMode.RAINBOW;
        cfg.auroraSky = true;
        context.runOnClient(client -> {
            client.options.guiScale().set(3);
            client.options.hideGui = true;
            client.getWindow().setWindowed(720, 1280);
            client.resizeDisplay();
        });
        context.waitTicks(30);
        run(world, "tp @p ~ ~ ~ 0 6");
        context.waitTicks(40);

        // Seen from the front: hats and glasses.
        camera(context, CameraType.THIRD_PERSON_FRONT);
        hat(context, cfg, "c1_cone", VisualsConfig.HatStyle.CONE, VisualsConfig.GlassesStyle.PIXEL);
        hat(context, cfg, "c2_santa", VisualsConfig.HatStyle.SANTA, VisualsConfig.GlassesStyle.ROUND);
        hat(context, cfg, "c3_propeller", VisualsConfig.HatStyle.PROPELLER, VisualsConfig.GlassesStyle.HEART);
        hat(context, cfg, "c4_tophat", VisualsConfig.HatStyle.TOP_HAT, VisualsConfig.GlassesStyle.OFF);

        // Auras.
        aura(context, cfg, "c5_aura_rings", VisualsConfig.AuraStyle.RINGS);
        aura(context, cfg, "c6_aura_orbit", VisualsConfig.AuraStyle.ORBIT);
        aura(context, cfg, "c7_aura_helix", VisualsConfig.AuraStyle.HELIX);

        // Seen from behind: the cape while walking.
        none(cfg);
        cfg.cosmeticCape = true;
        cfg.capeDesign = VisualsConfig.CapeDesign.WINVISUALS;
        camera(context, CameraType.THIRD_PERSON_BACK);
        context.getInput().holdKey(options -> options.keyUp);
        context.waitTicks(10);
        frames(context, "c8_cape", 80);
        context.getInput().releaseKey(options -> options.keyUp);
        context.waitTicks(10);
        frames(context, "c8_cape", 20);

        // Wings and halo.
        none(cfg);
        cfg.cosmeticWings = true;
        cfg.cosmeticHalo = true;
        context.waitTicks(10);
        frames(context, "c9_wings", 44);

        // Everything at once, from behind while walking and then from the front.
        none(cfg);
        cfg.cosmeticHalo = true;
        cfg.cosmeticHat = true;
        cfg.hatStyle = VisualsConfig.HatStyle.TOP_HAT;
        cfg.glasses = VisualsConfig.GlassesStyle.ROUND;
        cfg.cosmeticWings = true;
        cfg.cosmeticCape = true;
        cfg.cosmeticAura = true;
        cfg.cosmeticGlow = true;
        cfg.auraStyle = VisualsConfig.AuraStyle.HELIX;
        context.getInput().holdKey(options -> options.keyUp);
        context.waitTicks(10);
        frames(context, "c10_all_back", 70);
        context.getInput().releaseKey(options -> options.keyUp);
        camera(context, CameraType.THIRD_PERSON_FRONT);
        context.waitTicks(10);
        frames(context, "c11_all_front", 60);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> {
            client.options.menuBackgroundBlurriness().set(0);
            client.options.renderDistance().set(2);
            client.options.simulationDistance().set(5);
            client.options.framerateLimit().set(10);
        });
        try (TestSingleplayerContext world = context.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(ui -> {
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
            context.waitTicks(60);
            record(context, world, cfg);
            System.out.println("WVTEST done");
        }
    }
}
