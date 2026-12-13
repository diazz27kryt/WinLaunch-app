package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;

/** Custom world fog: its own colour, the distance where nothing is seen any more, and a soft start. */
public final class FogFx {
    private FogFx() {}

    private static long applied;

    /** Times the fog values were replaced (used by the game test). */
    public static long applied() {
        return applied;
    }

    public static boolean active() {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || !cfg.worldFog) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.gameRenderer == null) return false;
        // Water, lava and powder snow keep their own fog.
        return mc.gameRenderer.getMainCamera().getFluidInCamera() == FogType.NONE;
    }

    public static float end() {
        return VisualsConfig.get().fogDistance;
    }

    public static float start() {
        VisualsConfig cfg = VisualsConfig.get();
        return cfg.fogDistance * (1f - cfg.fogSoftness);
    }

    public static int rgb() {
        VisualsConfig cfg = VisualsConfig.get();
        if (cfg.fogTheme) {
            Minecraft mc = Minecraft.getInstance();
            return Palette.rgb(mc.level == null ? 0L : mc.level.getGameTime(), 0f);
        }
        return VisualsConfig.hex(cfg.fogColor, 0x9AA7C7);
    }

    public static Vector4f color(Vector4f orig) {
        if (!active()) return orig;
        int c = rgb();
        applied++;
        return new Vector4f(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, 1f);
    }

    /** Replaces a vanilla distance only for real values (the empty fog buffer uses huge numbers). */
    public static float distance(float orig, boolean isEnd) {
        if (orig >= 1e20f || !active()) return orig;
        return isEnd ? end() : start();
    }
}
