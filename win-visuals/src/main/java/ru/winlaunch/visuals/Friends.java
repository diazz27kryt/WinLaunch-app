package ru.winlaunch.visuals;

import com.mojang.authlib.GameProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Friends: the list (saved by {@link FriendStore}) plus what the game knows about them right now. Only information the
 * client already has is used: the tab list of the current server and the players the client has loaded. Nothing is
 * requested from outside, and a friend who is not loaded is never placed anywhere.
 */
public final class Friends {
    private Friends() {}

    /** A player of the current server (from the tab list). */
    public record Online(UUID id, String name) {}

    private static FriendStore store;
    private static int tickCount;
    /** Whether the local player has a clear line to each loaded friend; refreshed a few times a second. */
    private static final Map<UUID, Boolean> LOS = new HashMap<>();
    private static ClientLevel lastLevel;

    public static synchronized FriendStore store() {
        if (store == null) {
            store = new FriendStore(FabricLoader.getInstance().getConfigDir().resolve("winvisuals-friends.json"));
            store.load();
            if (store.recovered()) WinVisuals.LOGGER.warn("winvisuals-friends.json was broken; a copy was kept next to it");
        }
        return store;
    }

    public static FriendStore.Settings settings() {
        return store().settings();
    }

    public static void save() {
        if (!store().save()) WinVisuals.LOGGER.warn("Could not save winvisuals-friends.json");
    }

    /** True when the module is switched on (and WinVisuals as a whole is on). */
    public static boolean active() {
        return VisualsConfig.get().enabled && settings().enabled;
    }

    // ------------------------------------------------------------------ players

    /** The players in the tab list of the current server, without the local player, sorted by name. */
    public static List<Online> online(Minecraft mc) {
        List<Online> out = new ArrayList<>();
        if (mc.getConnection() == null) return out;
        UUID self = mc.player == null ? null : mc.player.getUUID();
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            GameProfile p = info.getProfile();
            if (p == null || p.id() == null || p.id().equals(self)) continue;
            out.add(new Online(p.id(), p.name() == null ? "" : p.name()));
        }
        out.sort(Comparator.comparing(o -> o.name().toLowerCase(Locale.ROOT)));
        return out;
    }

    /** The loaded player with this UUID, or null when the client has not loaded them (or it is the local player). */
    public static Player loaded(Minecraft mc, UUID id) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || id.equals(mc.player.getUUID())) return null;
        Player p = level.getPlayerByUUID(id);
        return p == null || p.isSpectator() || p.isRemoved() ? null : p;
    }

    /** True when the local player can see this friend (no block in the way), as of the last check. */
    public static boolean visible(UUID id) {
        return Boolean.TRUE.equals(LOS.get(id));
    }

    /** Adds a friend from the tab list and saves. Returns what happened. */
    public static FriendStore.AddResult add(UUID id, String name) {
        FriendStore.AddResult r = store().add(id, name);
        if (r != FriendStore.AddResult.INVALID) save();
        return r;
    }

    public static void remove(UUID id) {
        if (store().remove(id)) {
            LOS.remove(id);
            save();
        }
    }

    // ------------------------------------------------------------------ tick

    /** Called every client tick. Cheap: the list is short and the work is spread over several ticks. */
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level != lastLevel) { // another world or server: nothing seen before counts any more
            lastLevel = level;
            LOS.clear();
        }
        if (level == null || mc.player == null || !active()) {
            if (!LOS.isEmpty()) LOS.clear();
            return;
        }
        FriendStore s = store();
        if (s.size() == 0) return;
        tickCount++;
        if (tickCount % 4 == 0) refreshLineOfSight(mc, level, s);
        if (tickCount % 60 == 0) refreshNames(mc, s);
    }

    /** Forget everything that belongs to the running world (called when the world is left). */
    public static void clear() {
        LOS.clear();
        lastLevel = null;
    }

    private static void refreshLineOfSight(Minecraft mc, ClientLevel level, FriendStore s) {
        LocalPlayer me = mc.player;
        Vec3 eye = me.getEyePosition();
        Set<UUID> seen = new HashSet<>();
        for (FriendStore.Friend f : s.list()) {
            UUID id = f.id();
            Player p = loaded(mc, id);
            if (p == null || f.hidden) continue;
            seen.add(id);
            Vec3 base = p.position();
            boolean clear = clear(level, me, eye, base.add(0, p.getBbHeight() * 0.9, 0))
                || clear(level, me, eye, base.add(0, p.getBbHeight() * 0.4, 0));
            LOS.put(id, clear);
        }
        LOS.keySet().retainAll(seen);
    }

    private static boolean clear(ClientLevel level, LocalPlayer me, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me))
            .getType() == HitResult.Type.MISS;
    }

    /** Keeps the last known names up to date with what the tab list says. */
    private static void refreshNames(Minecraft mc, FriendStore s) {
        boolean changed = false;
        for (Online o : online(mc)) {
            if (s.isFriend(o.id()) && s.rename(o.id(), o.name())) changed = true;
        }
        if (changed) save();
    }
}
