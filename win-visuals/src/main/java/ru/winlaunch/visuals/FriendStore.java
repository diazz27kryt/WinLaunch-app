package ru.winlaunch.visuals;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The friends list and the settings of the friends module, kept in a file of their own
 * ({@code winvisuals-friends.json}) so that {@code winvisuals.json} does not change.
 *
 * <p>This class knows nothing about the game, so it can be tested on its own. Reading never throws: a broken file is
 * copied aside ({@code .broken-<time>}) and the list starts empty, so nothing the player had is lost. Writing goes
 * through a temporary file. A player is identified by UUID only; the name is just the last one seen.
 */
public final class FriendStore {
    public static final int VERSION = 1;
    public static final int MAX_NAME = 32;
    /** Colours given to new friends one after another. */
    public static final int[] PALETTE = {0x4CD964, 0x4C9EFF, 0xFFC93C, 0xFF8FB8, 0x5CF2C0, 0xF28A3C, 0x9B6BFF, 0xFF4D6D};

    /** One friend. Plain fields so that Gson can read and write it. */
    public static final class Friend {
        public String uuid = "";
        public String name = "";
        public String color = "4CD964";
        /** Hidden from the marks over players and the arrows. */
        public boolean hidden;
        /** Hidden from the friends panel of the HUD. */
        public boolean hudHidden;

        public UUID id() {
            return UUID.fromString(uuid);
        }

        public int rgb() {
            return VisualsConfig.hex(color, 0x4CD964);
        }
    }

    /** Settings of the module. */
    public static final class Settings {
        public boolean enabled = false;
        public boolean marker = true;
        public boolean showName = true;
        public boolean showDistance = true;
        public boolean arrow = true;
        public boolean hud = true;
        public boolean hudCompact = false;
        public float size = 1f;
        public float alpha = 1f;

        void clamp() {
            size = size >= 0.6f ? Math.min(size, 2f) : 1f;
            alpha = alpha >= 0.2f ? Math.min(alpha, 1f) : 1f;
        }
    }

    public enum AddResult { ADDED, UPDATED, INVALID }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private final List<Friend> friends = new ArrayList<>();
    private Settings settings = new Settings();
    private boolean recovered;

    public FriendStore(Path file) {
        this.file = file;
    }

    // ------------------------------------------------------------------ reading

    /** Reads the file. Never throws; see the class comment for what happens to a broken file. */
    public void load() {
        friends.clear();
        settings = new Settings();
        recovered = false;
        if (!Files.exists(file)) return;
        String text;
        try {
            text = Files.readString(file);
        } catch (IOException | RuntimeException e) {
            recovered = true;
            backup();
            return;
        }
        if (text.isBlank()) return;
        try {
            JsonElement root = JsonParser.parseString(text);
            if (!root.isJsonObject()) throw new IllegalStateException("not an object");
            JsonObject obj = root.getAsJsonObject();
            JsonElement s = obj.get("settings");
            if (s != null && s.isJsonObject()) {
                try {
                    Settings read = GSON.fromJson(s, Settings.class);
                    if (read != null) settings = read;
                } catch (RuntimeException ignored) {
                    settings = new Settings();
                }
            }
            settings.clamp();
            JsonElement list = obj.get("friends");
            if (list != null && list.isJsonArray()) readFriends(list.getAsJsonArray());
        } catch (RuntimeException e) {
            // Broken JSON: keep a copy of the file and start with an empty list.
            friends.clear();
            settings = new Settings();
            recovered = true;
            backup();
        }
    }

    private void readFriends(JsonArray array) {
        for (JsonElement el : array) {
            if (!el.isJsonObject()) continue;
            Friend f;
            try {
                f = GSON.fromJson(el, Friend.class);
            } catch (RuntimeException e) {
                continue;
            }
            if (f == null) continue;
            UUID id = parseUuid(f.uuid);
            if (id == null) continue; // an entry without a valid UUID cannot be matched with a player
            Friend have = find(id);
            String name = cleanName(f.name);
            if (have != null) {
                if (have.name.isEmpty() && !name.isEmpty()) have.name = name; // duplicate: the first one wins
                continue;
            }
            f.uuid = id.toString();
            f.name = name;
            f.color = validHex(f.color) ? f.color.toUpperCase(Locale.ROOT) : defaultColorHex(friends.size());
            friends.add(f);
        }
    }

    private void backup() {
        try {
            Path copy = file.resolveSibling(file.getFileName() + ".broken-" + System.currentTimeMillis());
            Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException ignored) {
            // Nothing more can be done; the next save replaces the broken file.
        }
    }

    /** True when the last {@link #load()} found a file it could not read (a copy of it was kept). */
    public boolean recovered() {
        return recovered;
    }

    // ------------------------------------------------------------------ writing

    /** Writes the file through a temporary one. Returns false when it could not be written. */
    public boolean save() {
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        settings.clamp();
        root.add("settings", GSON.toJsonTree(settings));
        root.add("friends", GSON.toJsonTree(friends));
        try {
            Path dir = file.toAbsolutePath().getParent();
            if (dir != null) Files.createDirectories(dir);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(root));
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ the list

    public Settings settings() {
        return settings;
    }

    public List<Friend> list() {
        return Collections.unmodifiableList(friends);
    }

    public int size() {
        return friends.size();
    }

    public Friend find(UUID id) {
        if (id == null) return null;
        String s = id.toString();
        for (Friend f : friends) if (f.uuid.equals(s)) return f;
        return null;
    }

    public boolean isFriend(UUID id) {
        return find(id) != null;
    }

    /**
     * Adds a friend, or only refreshes the name when the UUID is already in the list (so a UUID is never twice in it).
     */
    public AddResult add(UUID id, String name) {
        if (id == null) return AddResult.INVALID;
        Friend have = find(id);
        String clean = cleanName(name);
        if (have != null) {
            if (!clean.isEmpty()) have.name = clean;
            return AddResult.UPDATED;
        }
        Friend f = new Friend();
        f.uuid = id.toString();
        f.name = clean;
        f.color = defaultColorHex(friends.size());
        friends.add(f);
        return AddResult.ADDED;
    }

    public boolean remove(UUID id) {
        Friend f = find(id);
        return f != null && friends.remove(f);
    }

    /** Updates the last known name. Returns true when it changed. */
    public boolean rename(UUID id, String name) {
        Friend f = find(id);
        String clean = cleanName(name);
        if (f == null || clean.isEmpty() || clean.equals(f.name)) return false;
        f.name = clean;
        return true;
    }

    public boolean setColor(UUID id, String hex) {
        Friend f = find(id);
        if (f == null || !validHex(hex)) return false;
        f.color = hex.startsWith("#") ? hex.substring(1).toUpperCase(Locale.ROOT) : hex.toUpperCase(Locale.ROOT);
        return true;
    }

    // ------------------------------------------------------------------ helpers

    /** The UUID in the text, or null. Accepts only the usual 8-4-4-4-12 form. */
    public static UUID parseUuid(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (!t.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) return null;
        try {
            return UUID.fromString(t);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** A name without control characters and not longer than {@link #MAX_NAME}. */
    public static String cleanName(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("\\p{Cntrl}", "").trim();
        return s.length() > MAX_NAME ? s.substring(0, MAX_NAME) : s;
    }

    public static boolean validHex(String v) {
        return v != null && v.matches("#?[0-9A-Fa-f]{6}");
    }

    private static String defaultColorHex(int index) {
        return String.format(Locale.ROOT, "%06X", PALETTE[Math.floorMod(index, PALETTE.length)]);
    }
}
