package ru.winlaunch.visuals;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Where the friends are, without any hidden data. Two sources only:
 * <ul>
 * <li>players the client has loaded: a friend who has not linked with you is updated only while you can really
 * see them (line of sight, not invisible), so the list cannot be used to find anyone behind walls;</li>
 * <li>coordinates a linked friend sends you themselves, by private message.</li>
 * </ul>
 * Linking needs both sides to agree: req(A) - acc(A, B) - ok(B). The pair of halves is the secret that later
 * messages must carry.
 */
public final class FriendTracker {
    private FriendTracker() {}

    public enum Status { ONLINE, STALE, LOST, OFFLINE }

    private static final long FRESH_CLIENT = 5_000L;
    private static final long FRESH_SHARED = 30_000L;
    private static final long LOST_AFTER = 5 * 60_000L;
    private static final String TAG = "wvf1 ";
    private static final Pattern MESSAGE = Pattern.compile("wvf1 (req|acc|ok|pos|ask|bye) ([0-9a-f]{6,12})(?: ([0-9a-f]{6}))?(?: (-?\\d{1,8}) (-?\\d{1,5}) (-?\\d{1,8}) ([a-z0-9_./-]{1,64}))?\\s*$");

    private static final Map<String, Long> SENT = new HashMap<>();
    private static final Map<String, Long> LAST_SEND = new HashMap<>();
    /** Requests from players who are not in the list yet: lower-case name to their half of the code. */
    private static final Map<String, String> EARLY = new HashMap<>();
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    private static int ticks;
    private static boolean dirty;

    public static void init() {
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) ->
            !receive(sender, signed != null ? signed.signedContent() : message.getString()));
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !receive(null, message.getString()));
    }

    public static VisualsConfig.FriendData data(String id) {
        return VisualsConfig.get().friendData.computeIfAbsent(id, k -> new VisualsConfig.FriendData());
    }

    public static PlayerInfo info(Minecraft mc, String id) {
        if (mc.getConnection() == null) return null;
        try {
            return mc.getConnection().getPlayerInfo(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static boolean linked(String id) {
        return !data(id).code.isEmpty();
    }

    /** True when there is a position for the world the player is in (any dimension). */
    public static boolean hasPosition(Minecraft mc, VisualsConfig.FriendData d) {
        return d.seen > 0 && Waypoints.worldKey(mc).equals(d.world);
    }

    public static Status status(Minecraft mc, String id) {
        VisualsConfig.FriendData d = data(id);
        if (info(mc, id) == null) return Status.OFFLINE;
        if (!hasPosition(mc, d) || !Waypoints.dimKey(mc).equals(d.dim)) return Status.LOST;
        return statusForAge(System.currentTimeMillis() - d.seen, d.shared);
    }

    public static Status statusForAge(long age, boolean shared) {
        if (age <= (shared ? FRESH_SHARED : FRESH_CLIENT)) return Status.ONLINE;
        return age <= LOST_AFTER ? Status.STALE : Status.LOST;
    }

    /** The loaded entity of a friend, only if it may be shown right now. */
    public static Player visible(Minecraft mc, String id) {
        if (mc.level == null || mc.player == null) return null;
        Player p;
        try {
            p = mc.level.getPlayerByUUID(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (p == null || p == mc.player) return null;
        if (linked(id)) return p;
        return !p.isInvisible() && !p.isSpectator() && mc.player.hasLineOfSight(p) ? p : null;
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (dirty) save();
            return;
        }
        if (++ticks % 5 == 0) update(mc);
        if (ticks % 600 == 0 && dirty) save();
    }

    private static void save() {
        dirty = false;
        VisualsConfig.get().save();
    }

    private static void update(Minecraft mc) {
        for (String id : VisualsConfig.get().friends.keySet()) {
            VisualsConfig.FriendData d = data(id);
            if (!d.track) continue;
            Player p = visible(mc, id);
            if (p != null) put(mc, d, p.position(), Waypoints.dimKey(mc), false);
        }
    }

    private static void put(Minecraft mc, VisualsConfig.FriendData d, Vec3 pos, String dim, boolean shared) {
        d.x = pos.x;
        d.y = pos.y;
        d.z = pos.z;
        d.dim = dim;
        d.world = Waypoints.worldKey(mc);
        d.seen = System.currentTimeMillis();
        d.shared = shared;
        dirty = true;
    }

    // ------------------------------------------------------------------ actions of the menu

    /** Re-reads what the client has and asks linked friends who are not in sight to send their position. */
    public static void refresh(Minecraft mc) {
        update(mc);
        for (Map.Entry<String, String> f : VisualsConfig.get().friends.entrySet()) {
            VisualsConfig.FriendData d = data(f.getKey());
            if (d.track && !d.code.isEmpty() && info(mc, f.getKey()) != null && visible(mc, f.getKey()) == null) {
                send(mc, f.getValue(), "ask " + d.code, 10_000L);
            }
        }
    }

    /** Sends a link request, or accepts the friend's one. */
    public static void link(Minecraft mc, String id) {
        String name = VisualsConfig.get().friends.get(id);
        if (name == null || info(mc, id) == null) return;
        VisualsConfig.FriendData d = data(id);
        String early = EARLY.get(name.toLowerCase(java.util.Locale.ROOT));
        if (early != null) d.theirs = early;
        d.code = "";
        d.mine = String.format("%06x", RANDOM.nextInt(1 << 24));
        send(mc, name, d.theirs.isEmpty() ? "req " + d.mine : "acc " + d.theirs + " " + d.mine, 3_000L);
        VisualsConfig.get().save();
    }

    public static boolean requested(String id) {
        VisualsConfig cfg = VisualsConfig.get();
        String name = cfg.friends.get(id);
        return !data(id).theirs.isEmpty() || (name != null && EARLY.containsKey(name.toLowerCase(java.util.Locale.ROOT)));
    }

    /** Sends my own position to one linked friend (my explicit choice, or the auto-share setting). */
    public static boolean share(Minecraft mc, String id) {
        String name = VisualsConfig.get().friends.get(id);
        VisualsConfig.FriendData d = data(id);
        if (mc.player == null || name == null || d.code.isEmpty() || info(mc, id) == null) return false;
        return send(mc, name, "pos " + d.code + " " + (int) Math.floor(mc.player.getX()) + " " + (int) Math.floor(mc.player.getY())
            + " " + (int) Math.floor(mc.player.getZ()) + " " + Waypoints.dimKey(mc), 5_000L);
    }

    private static boolean send(Minecraft mc, String name, String body, long gap) {
        if (mc.player == null || !name.matches("\\w{1,16}")) return false;
        long now = System.currentTimeMillis();
        String key = name + " " + body.substring(0, body.indexOf(' '));
        Long last = LAST_SEND.get(key);
        if (last != null && now - last < gap) return false;
        LAST_SEND.put(key, now);
        SENT.values().removeIf(t -> now - t > 60_000L);
        SENT.put(TAG + body, now);
        mc.player.connection.sendCommand("msg " + name + " " + TAG + body);
        return true;
    }

    // ------------------------------------------------------------------ incoming

    private static void say(Minecraft mc, String key, String name) {
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("[WinVisuals] " + name + " "
                + net.minecraft.client.resources.language.I18n.get("winvisuals.gui.fr.msg." + key)), false);
        }
    }

    /** Returns true when the line was a protocol message and should not be shown in chat. */
    public static boolean receive(GameProfile sender, String text) {
        int at = text.indexOf(TAG);
        if (at < 0) return false;
        Matcher m = MESSAGE.matcher(text.substring(at));
        if (!m.matches()) return false;
        if (SENT.containsKey(m.group().trim())) return true; // the echo of my own message
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        VisualsConfig cfg = VisualsConfig.get();
        String id = null, name = null;
        if (sender != null) {
            if (sender.id().equals(mc.player.getUUID())) return true;
            id = sender.id().toString();
            name = sender.name();
        } else {
            // Plugin servers format private messages as system text: find the friend's name before the message.
            String head = text.substring(0, at);
            for (Map.Entry<String, String> f : cfg.friends.entrySet()) {
                if (Pattern.compile("(?<!\\w)" + Pattern.quote(f.getValue()) + "(?!\\w)").matcher(head).find()) {
                    id = f.getKey();
                    name = f.getValue();
                    break;
                }
            }
            if (id == null) return false;
        }
        String kind = m.group(1), code = m.group(2);
        if (!cfg.friends.containsKey(id)) {
            if (!kind.equals("req")) return false;
            EARLY.put(name.toLowerCase(java.util.Locale.ROOT), code);
            say(mc, "unknown", name);
            return true;
        }
        VisualsConfig.FriendData d = data(id);
        switch (kind) {
            case "req" -> {
                d.theirs = code;
                say(mc, "request", name);
            }
            case "acc" -> {
                if (m.group(3) == null || d.mine.isEmpty() || !d.mine.equals(code)) return true;
                d.code = code + m.group(3);
                d.mine = "";
                d.theirs = "";
                send(mc, name, "ok " + m.group(3), 0L);
                say(mc, "linked", name);
            }
            case "ok" -> {
                if (d.mine.isEmpty() || !d.mine.equals(code) || d.theirs.isEmpty()) return true;
                d.code = d.theirs + code;
                d.mine = "";
                d.theirs = "";
                say(mc, "linked", name);
            }
            default -> {
                if (d.code.isEmpty() || !d.code.equals(code)) return true;
                if (kind.equals("pos") && m.group(4) != null) {
                    if (d.track) {
                        put(mc, d, new Vec3(Integer.parseInt(m.group(4)) + 0.5, Integer.parseInt(m.group(5)),
                            Integer.parseInt(m.group(6)) + 0.5), m.group(7), true);
                    }
                } else if (kind.equals("ask")) {
                    if (cfg.friendAutoShare) share(mc, id);
                    else say(mc, "asks", name);
                } else if (kind.equals("bye")) {
                    d.code = "";
                    say(mc, "unlinked", name);
                }
            }
        }
        cfg.save();
        return true;
    }

    /** Removes a friend, telling a linked one that the link is over. */
    public static void remove(Minecraft mc, String id) {
        String name = VisualsConfig.get().friends.get(id);
        VisualsConfig.FriendData d = data(id);
        if (name != null && !d.code.isEmpty() && info(mc, id) != null) send(mc, name, "bye " + d.code, 0L);
        try {
            Friends.remove(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            VisualsConfig.get().friends.remove(id);
            VisualsConfig.get().friendData.remove(id);
            VisualsConfig.get().save();
        }
    }
}
