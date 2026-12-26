package ru.winlaunch.visuals;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.PackRepository;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** Registers and switches the two optional resource packs shipped inside WinVisuals. */
public final class RenderResources {
    private static final String FOCUS = "player_focus";
    private static final String BEAUTY = "player_beauty";
    private static boolean registered;

    private RenderResources() {}

    private static boolean register() {
        if (registered) return true;
        ModContainer mod = FabricLoader.getInstance().getModContainer("winvisuals").orElse(null);
        if (mod == null) return false;

        boolean focus = ResourceLoader.registerBuiltinPack(
            Identifier.fromNamespaceAndPath("winvisuals", FOCUS),
            mod, Component.literal("WinVisuals · Player Focus 8×8"), PackActivationType.NORMAL);
        boolean beauty = ResourceLoader.registerBuiltinPack(
            Identifier.fromNamespaceAndPath("winvisuals", BEAUTY),
            mod, Component.literal("WinVisuals · Player Beauty"), PackActivationType.NORMAL);
        registered = focus && beauty;
        WinVisuals.LOGGER.info("Registered built-in resource packs: Player Focus={}, Player Beauty={}", focus, beauty);
        return registered;
    }

    /** Activates a WinVisuals profile while leaving every unrelated user pack selected. */
    public static boolean apply(VisualsConfig.RenderPack profile) {
        if (profile == null || !register()) return false;

        Minecraft minecraft = Minecraft.getInstance();
        PackRepository repository = minecraft.getResourcePackRepository();
        repository.reload();

        String target = switch (profile) {
            case PLAYER_FOCUS -> find(repository, FOCUS);
            case PLAYER_BEAUTY -> find(repository, BEAUTY);
            case OFF -> null;
        };
        if (profile != VisualsConfig.RenderPack.OFF && target == null) {
            WinVisuals.LOGGER.error("Built-in resource pack is missing: {}", profile);
            return false;
        }

        Set<String> selected = new LinkedHashSet<>(repository.getSelectedIds());
        selected.removeIf(RenderResources::isWinVisualsPack);
        if (target != null) selected.add(target);

        repository.setSelected(selected);
        minecraft.options.save();
        minecraft.reloadResourcePacks();
        return true;
    }

    private static String find(PackRepository repository, String path) {
        for (String id : repository.getAvailableIds()) {
            if (id.contains("winvisuals:" + path) || id.endsWith(path)) return id;
        }
        return null;
    }

    private static boolean isWinVisualsPack(String id) {
        return id.contains("winvisuals:" + FOCUS)
            || id.contains("winvisuals:" + BEAUTY)
            || id.endsWith(FOCUS)
            || id.endsWith(BEAUTY);
    }
}
