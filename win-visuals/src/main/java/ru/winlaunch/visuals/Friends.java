package ru.winlaunch.visuals;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Friends list: players of a server or a world that you marked. Friends get a green mark on the nametag and in the
 * target box, and (by default) the hit and kill effects stay quiet for them. Nothing else changes.
 */
public final class Friends {
    private Friends() {}

    public static final int COLOR = 0x5CF2A0;

    public static boolean is(Entity e) {
        VisualsConfig cfg = VisualsConfig.get();
        return cfg.friendsOn && e instanceof Player p && cfg.friends.containsKey(p.getUUID().toString());
    }

    public static int count() {
        return VisualsConfig.get().friends.size();
    }

    public static boolean add(UUID id, String name) {
        VisualsConfig cfg = VisualsConfig.get();
        if (cfg.friends.put(id.toString(), name) != null) return false;
        cfg.save();
        return true;
    }

    public static boolean remove(UUID id) {
        VisualsConfig cfg = VisualsConfig.get();
        boolean had = cfg.friends.remove(id.toString()) != null;
        cfg.friendData.remove(id.toString());
        if (had) cfg.save();
        return had;
    }

    public static List<String> names() {
        return new ArrayList<>(VisualsConfig.get().friends.values());
    }

    /** The player under the crosshair, or null. */
    public static Player looked(Minecraft mc) {
        return mc.crosshairPickEntity instanceof Player p && p != mc.player ? p : null;
    }

    /** The closest other player, or null. */
    public static Player nearest(Minecraft mc) {
        if (mc.level == null || mc.player == null) return null;
        Player best = null;
        double bd = Double.MAX_VALUE;
        for (Player p : mc.level.players()) {
            if (p == mc.player) continue;
            double d = p.distanceToSqr(mc.player);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    private static void say(Minecraft mc, String text) {
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("[WinVisuals] " + text), false);
    }

    /** Toggles the friend under the crosshair (or the closest player); used by the menu buttons. */
    public static void toggleLooked(Minecraft mc, boolean nearest) {
        Player p = nearest ? nearest(mc) : looked(mc);
        if (p == null) {
            say(mc, net.minecraft.client.resources.language.I18n.get("winvisuals.gui.friends.none"));
            return;
        }
        String name = p.getGameProfile().name();
        if (is(p) || VisualsConfig.get().friends.containsKey(p.getUUID().toString())) {
            remove(p.getUUID());
            say(mc, name + " - " + net.minecraft.client.resources.language.I18n.get("winvisuals.gui.friends.removed"));
        } else {
            add(p.getUUID(), name);
            say(mc, name + " - " + net.minecraft.client.resources.language.I18n.get("winvisuals.gui.friends.added"));
        }
    }

    private static List<String> onlineNames(Minecraft mc) {
        List<String> out = new ArrayList<>();
        if (mc.getConnection() != null) {
            for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) out.add(info.getProfile().name());
        }
        return out;
    }

    private static UUID idOf(Minecraft mc, String name) {
        if (mc.getConnection() != null) {
            for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
                if (info.getProfile().name().equalsIgnoreCase(name)) return info.getProfile().id();
            }
        }
        return null;
    }

    public static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var nameArg = ClientCommandManager.argument("name", StringArgumentType.word()).suggests((ctx, builder) -> {
                String start = builder.getRemaining().toLowerCase(Locale.ROOT);
                for (String n : onlineNames(Minecraft.getInstance())) {
                    if (n.toLowerCase(Locale.ROOT).startsWith(start)) builder.suggest(n);
                }
                return builder.buildFuture();
            });
            dispatcher.register(ClientCommandManager.literal("wvfriend")
                .then(ClientCommandManager.literal("add").then(nameArg.executes(ctx -> {
                    Minecraft mc = Minecraft.getInstance();
                    String n = StringArgumentType.getString(ctx, "name");
                    UUID id = idOf(mc, n);
                    if (id == null) {
                        say(mc, net.minecraft.client.resources.language.I18n.get("winvisuals.gui.friends.unknown"));
                        return 0;
                    }
                    add(id, n);
                    say(mc, n + " - " + net.minecraft.client.resources.language.I18n.get("winvisuals.gui.friends.added"));
                    return 1;
                })))
                .then(ClientCommandManager.literal("remove").then(ClientCommandManager.argument("who", StringArgumentType.word())
                    .suggests((ctx, builder) -> {
                        for (String n : names()) builder.suggest(n);
                        return builder.buildFuture();
                    }).executes(ctx -> {
                        Minecraft mc = Minecraft.getInstance();
                        String n = StringArgumentType.getString(ctx, "who");
                        VisualsConfig cfg = VisualsConfig.get();
                        boolean gone = cfg.friends.values().removeIf(v -> v.equalsIgnoreCase(n));
                        if (gone) {
                            cfg.friendData.keySet().retainAll(cfg.friends.keySet());
                            cfg.save();
                        }
                        say(mc, n + " - " + net.minecraft.client.resources.language.I18n.get(gone ? "winvisuals.gui.friends.removed" : "winvisuals.gui.friends.unknown"));
                        return gone ? 1 : 0;
                    })))
                .then(ClientCommandManager.literal("list").executes(ctx -> {
                    say(Minecraft.getInstance(), names().isEmpty() ? "-" : String.join(", ", names()));
                    return 1;
                }))
                .then(ClientCommandManager.literal("clear").executes(ctx -> {
                    VisualsConfig.get().friends.clear();
                    VisualsConfig.get().friendData.clear();
                    VisualsConfig.get().save();
                    return 1;
                })));
        });
    }
}
