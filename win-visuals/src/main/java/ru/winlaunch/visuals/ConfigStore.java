package ru.winlaunch.visuals;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Named configurations of WinVisuals. Each one is a {@code .wvcfg} file (JSON with a small header)
 * in {@code config/winvisuals/configs}. They can be loaded, updated, renamed, duplicated, deleted,
 * exported to a file or a share code and imported back. Importing validates the data first and never
 * touches the live settings; only loading a configuration does.
 */
public final class ConfigStore {
    public static final String EXT = ".wvcfg";
    public static final String FORMAT = "wvcfg";
    public static final int VERSION = 1;
    public static final String CODE_PREFIX = "WVCFG1:";
    private static final int MAX_BYTES = 2_000_000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private ConfigStore() {}

    /** Thrown with a language key suffix ("cfg.err.<key>") describing what went wrong. */
    public static final class StoreException extends Exception {
        public final String key;

        public StoreException(String key) {
            super(key);
            this.key = key;
        }
    }

    public record Entry(String name, long modified) {}

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("winvisuals").resolve("configs");
    }

    public static Path exportDir() {
        return FabricLoader.getInstance().getGameDir().resolve("winvisuals").resolve("export");
    }

    public static Path importDir() {
        return FabricLoader.getInstance().getGameDir().resolve("winvisuals").resolve("import");
    }

    private static Path state() {
        return FabricLoader.getInstance().getConfigDir().resolve("winvisuals").resolve("state.json");
    }

    // ---------------------------------------------------------------- names

    /** Cleans a user-typed name: letters, digits, space, dash, underscore and dot; at most 32 characters. */
    public static String cleanName(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[^\\p{L}\\p{N} _.\\-]", "").trim();
        while (s.startsWith(".")) s = s.substring(1);
        if (s.length() > 32) s = s.substring(0, 32).trim();
        return s;
    }

    private static Path file(String name) {
        return dir().resolve(name + EXT);
    }

    public static boolean exists(String name) {
        return !cleanName(name).isEmpty() && Files.isRegularFile(file(cleanName(name)));
    }

    /** A name that is not used yet, built from a base ("Base", "Base 2", ...). */
    public static String uniqueName(String base) {
        String b = cleanName(base);
        if (b.isEmpty()) b = "Config";
        if (!exists(b)) return b;
        for (int i = 2; i < 1000; i++) {
            String n = cleanName(b.length() > 28 ? b.substring(0, 28) : b) + " " + i;
            if (!exists(n)) return n;
        }
        return b + System.currentTimeMillis() % 10000;
    }

    // ---------------------------------------------------------------- listing and state

    public static List<Entry> list() {
        List<Entry> out = new ArrayList<>();
        Path d = dir();
        if (!Files.isDirectory(d)) return out;
        try (Stream<Path> s = Files.list(d)) {
            s.filter(p -> p.getFileName().toString().endsWith(EXT)).forEach(p -> {
                String n = p.getFileName().toString();
                long m = 0;
                try {
                    m = Files.getLastModifiedTime(p).toMillis();
                } catch (IOException ignored) {
                    // keep 0
                }
                out.add(new Entry(n.substring(0, n.length() - EXT.length()), m));
            });
        } catch (IOException e) {
            WinVisuals.LOGGER.warn("Could not list configurations", e);
        }
        out.sort((a, b) -> a.name().toLowerCase(Locale.ROOT).compareTo(b.name().toLowerCase(Locale.ROOT)));
        return out;
    }

    private static JsonObject readState() {
        try {
            if (Files.isRegularFile(state())) {
                JsonElement e = JsonParser.parseString(Files.readString(state()));
                if (e.isJsonObject()) return e.getAsJsonObject();
            }
        } catch (Exception ignored) {
            // fall through to a fresh state
        }
        return new JsonObject();
    }

    private static void writeState(JsonObject o) {
        try {
            Files.createDirectories(state().getParent());
            Files.writeString(state(), GSON.toJson(o));
        } catch (IOException e) {
            WinVisuals.LOGGER.warn("Could not save the configuration state", e);
        }
    }

    /** Name of the configuration last loaded or saved; empty when none (or when its file is gone). */
    public static String active() {
        JsonObject o = readState();
        String n = o.has("active") && o.get("active").isJsonPrimitive() ? o.get("active").getAsString() : "";
        return exists(n) ? n : "";
    }

    private static void setActive(String name) {
        JsonObject o = readState();
        o.addProperty("active", name);
        writeState(o);
    }

    /** When on, the active configuration is updated with the current settings whenever the menu closes. */
    public static boolean autoSave() {
        JsonObject o = readState();
        return o.has("auto") && o.get("auto").isJsonPrimitive() && o.get("auto").getAsBoolean();
    }

    public static void setAutoSave(boolean on) {
        JsonObject o = readState();
        o.addProperty("auto", on);
        writeState(o);
    }

    // ---------------------------------------------------------------- envelope

    private static JsonObject envelope(String name, JsonElement data) {
        JsonObject o = new JsonObject();
        o.addProperty("format", FORMAT);
        o.addProperty("version", VERSION);
        o.addProperty("name", name);
        o.addProperty("mod", modVersion());
        o.addProperty("created", System.currentTimeMillis());
        o.add("data", data);
        return o;
    }

    private static String modVersion() {
        return FabricLoader.getInstance().getModContainer("winvisuals")
            .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    /** Validates an envelope and returns the settings inside; the live settings stay untouched. */
    private static VisualsConfig readEnvelope(String text) throws StoreException {
        if (text == null || text.isBlank() || text.length() > MAX_BYTES) throw new StoreException("badfile");
        JsonObject o;
        try {
            JsonElement e = JsonParser.parseString(text);
            if (!e.isJsonObject()) throw new StoreException("badfile");
            o = e.getAsJsonObject();
        } catch (RuntimeException e) {
            throw new StoreException("badfile");
        }
        if (!o.has("format") || !o.get("format").isJsonPrimitive() || !FORMAT.equals(o.get("format").getAsString())) {
            throw new StoreException("notconfig");
        }
        int version;
        try {
            version = o.get("version").getAsInt();
        } catch (RuntimeException e) {
            throw new StoreException("badfile");
        }
        if (version < 1 || version > VERSION) throw new StoreException("version");
        VisualsConfig cfg = VisualsConfig.parse(o.get("data"));
        if (cfg == null) throw new StoreException("badfile");
        return cfg;
    }

    private static String envelopeName(String text, String fallback) {
        try {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            String n = cleanName(o.get("name").getAsString());
            if (!n.isEmpty()) return n;
        } catch (RuntimeException ignored) {
            // use the fallback
        }
        return fallback;
    }

    private static void write(String name, JsonElement data) throws StoreException {
        try {
            Files.createDirectories(dir());
            Path tmp = dir().resolve(name + ".tmp");
            Files.writeString(tmp, GSON.toJson(envelope(name, data)));
            Files.move(tmp, file(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            WinVisuals.LOGGER.warn("Could not write a configuration", e);
            throw new StoreException("io");
        }
    }

    private static String readText(String name) throws StoreException {
        try {
            return Files.readString(file(name));
        } catch (IOException e) {
            throw new StoreException("missing");
        }
    }

    // ---------------------------------------------------------------- operations

    /** Saves the current settings as a new configuration and makes it the active one. */
    public static String create(String rawName) throws StoreException {
        String name = cleanName(rawName);
        if (name.isEmpty()) throw new StoreException("noname");
        if (exists(name)) throw new StoreException("exists");
        write(name, VisualsConfig.get().toTree());
        setActive(name);
        return name;
    }

    /** Overwrites a configuration with the current settings. */
    public static void update(String name) throws StoreException {
        if (!exists(name)) throw new StoreException("missing");
        write(name, VisualsConfig.get().toTree());
        setActive(name);
    }

    /** Applies a configuration to the live settings (after validating it completely). */
    public static void load(String name) throws StoreException {
        if (!exists(name)) throw new StoreException("missing");
        VisualsConfig other = readEnvelope(readText(name));
        VisualsConfig.get().applyFrom(other);
        setActive(name);
    }

    public static String rename(String old, String rawNew) throws StoreException {
        String name = cleanName(rawNew);
        if (name.isEmpty()) throw new StoreException("noname");
        if (!exists(old)) throw new StoreException("missing");
        if (name.equals(old)) return name;
        if (exists(name)) throw new StoreException("exists");
        boolean wasActive = old.equals(active());
        try {
            VisualsConfig data = readEnvelope(readText(old));
            write(name, data.toTree());
            Files.deleteIfExists(file(old));
        } catch (IOException e) {
            throw new StoreException("io");
        }
        if (wasActive) setActive(name);
        return name;
    }

    public static String duplicate(String name) throws StoreException {
        if (!exists(name)) throw new StoreException("missing");
        VisualsConfig data = readEnvelope(readText(name));
        String copy = uniqueName(name + " copy");
        write(copy, data.toTree());
        return copy;
    }

    public static void delete(String name) throws StoreException {
        if (!exists(name)) throw new StoreException("missing");
        try {
            Files.delete(file(name));
        } catch (IOException e) {
            throw new StoreException("io");
        }
        if (name.equals(active())) setActive("");
    }

    // ---------------------------------------------------------------- export and import

    /** Writes the configuration to winvisuals/export/NAME.wvcfg in the game folder and returns that path. */
    public static Path exportFile(String name) throws StoreException {
        if (!exists(name)) throw new StoreException("missing");
        String text = readText(name);
        readEnvelope(text);
        try {
            Files.createDirectories(exportDir());
            Path out = exportDir().resolve(name + EXT);
            Files.writeString(out, text);
            return out;
        } catch (IOException e) {
            throw new StoreException("io");
        }
    }

    /** A short text (gzip + base64) that carries the whole configuration; paste it to import. */
    public static String exportCode(String name) throws StoreException {
        if (!exists(name)) throw new StoreException("missing");
        String text = readText(name);
        readEnvelope(text);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
                gz.write(compact(text).getBytes(StandardCharsets.UTF_8));
            }
            return CODE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bos.toByteArray());
        } catch (IOException e) {
            throw new StoreException("io");
        }
    }

    private static String compact(String pretty) {
        return JsonParser.parseString(pretty).toString();
    }

    /** Files that can be imported from the import folder. */
    public static List<String> importable() {
        List<String> out = new ArrayList<>();
        for (Path d : new Path[] {importDir(), exportDir()}) {
            if (!Files.isDirectory(d)) continue;
            try (Stream<Path> s = Files.list(d)) {
                s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(EXT)).sorted().forEach(n -> {
                    if (!out.contains(n)) out.add(n);
                });
            } catch (IOException ignored) {
                // an unreadable folder is just empty
            }
        }
        return out;
    }

    /**
     * Imports a configuration from a share code or a file (full path, or a file name in the import or
     * export folder). The result is stored as a new configuration; the live settings are not changed.
     */
    public static String importFrom(String source) throws StoreException {
        String src = source == null ? "" : source.trim();
        if (src.isEmpty()) throw new StoreException("empty");
        String text;
        String fallbackName = "Imported";
        if (src.startsWith(CODE_PREFIX)) {
            try {
                byte[] raw = Base64.getUrlDecoder().decode(src.substring(CODE_PREFIX.length()).trim());
                try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(raw))) {
                    text = new String(gz.readNBytes(MAX_BYTES + 1), StandardCharsets.UTF_8);
                }
            } catch (IOException | IllegalArgumentException e) {
                throw new StoreException("badcode");
            }
        } else {
            Path p = resolveImport(src);
            if (p == null) throw new StoreException("nofile");
            try {
                if (Files.size(p) > MAX_BYTES) throw new StoreException("badfile");
                text = Files.readString(p);
            } catch (IOException e) {
                throw new StoreException("nofile");
            }
            String fn = p.getFileName().toString();
            fallbackName = fn.endsWith(EXT) ? fn.substring(0, fn.length() - EXT.length()) : fn;
        }
        VisualsConfig data = readEnvelope(text);
        String name = uniqueName(envelopeName(text, fallbackName));
        write(name, data.toTree());
        return name;
    }

    private static Path resolveImport(String src) {
        try {
            String s = src.startsWith("\"") && src.endsWith("\"") && src.length() > 1 ? src.substring(1, src.length() - 1) : src;
            Path direct = Path.of(s);
            if (direct.isAbsolute() && Files.isRegularFile(direct)) return direct;
            String withExt = s.endsWith(EXT) ? s : s + EXT;
            for (Path base : new Path[] {importDir(), exportDir(), FabricLoader.getInstance().getGameDir()}) {
                Path c = base.resolve(withExt).normalize();
                if (c.startsWith(base.normalize()) && Files.isRegularFile(c)) return c;
            }
        } catch (RuntimeException ignored) {
            // an invalid path string
        }
        return null;
    }
}
