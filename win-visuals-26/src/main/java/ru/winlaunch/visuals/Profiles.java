package ru.winlaunch.visuals;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Ready performance profiles and three slots for the player's own settings. */
public final class Profiles {
    private Profiles() {}

    public enum Builtin { WEAK_PHONE, BALANCED, BEAUTY }

    /** Changes only quality settings; which features and HUD panels are on stays as the player set it. */
    public static void apply(Builtin profile) {
        VisualsConfig c = VisualsConfig.get();
        boolean weak = profile == Builtin.WEAK_PHONE, beauty = profile == Builtin.BEAUTY;
        c.perfMode = weak ? VisualsConfig.PerfMode.MAX : VisualsConfig.PerfMode.AUTO;
        c.targetFps = beauty ? 45 : 60;
        c.effectIntensity = weak ? 0.4f : beauty ? 1.4f : 0.9f;
        c.maxParticles = weak ? 80 : beauty ? 600 : 240;
        c.effectDistance = weak ? 24 : beauty ? 64 : 40;
        c.reducedParticles = weak;
        c.skyNebula = !weak;
        c.uiAnimations = !weak;
        c.save();
    }

    private static Path file(int slot) {
        return FabricLoader.getInstance().getConfigDir().resolve("winvisuals-profile-" + slot + ".json");
    }

    public static boolean exists(int slot) {
        return Files.exists(file(slot));
    }

    public static boolean save(int slot) {
        try {
            Files.writeString(file(slot), VisualsConfig.get().toJson());
            return true;
        } catch (Exception e) {
            WinVisuals.LOGGER.warn("Could not save profile " + slot, e);
            return false;
        }
    }

    public static boolean load(int slot) {
        try {
            return VisualsConfig.get().loadFrom(Files.readString(file(slot)));
        } catch (Exception e) {
            WinVisuals.LOGGER.warn("Could not load profile " + slot, e);
            return false;
        }
    }
}
