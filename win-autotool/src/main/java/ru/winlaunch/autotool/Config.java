package ru.winlaunch.autotool;

import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Stored in config/winautotool.json. Everything starts switched off. */
public final class Config {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("winautotool.json");

    public enum Priority { SPEED, FORTUNE, SILK_TOUCH }

    public boolean enabled = false;
    public boolean restoreSlot = true;
    /** Ticks of mining before the tool is switched. */
    public int switchDelay = 0;
    /** Ticks after mining stops before the previous slot comes back. */
    public int restoreDelay = 4;
    /** Tools with this much durability left or less are never picked. 0 = no limit. */
    public int minDurability = 5;
    public Priority priority = Priority.SPEED;

    public static Config load() {
        Config c = null;
        try {
            if (Files.exists(FILE)) c = new GsonBuilder().create().fromJson(Files.readString(FILE), Config.class);
        } catch (Exception e) {
            AutoToolMod.LOGGER.warn("Could not read winautotool.json, using defaults", e);
        }
        if (c == null) c = new Config();
        if (c.priority == null) c.priority = Priority.SPEED;
        c.switchDelay = Math.max(0, Math.min(c.switchDelay, 20));
        c.restoreDelay = Math.max(0, Math.min(c.restoreDelay, 40));
        c.minDurability = Math.max(0, Math.min(c.minDurability, 100));
        return c;
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, new GsonBuilder().setPrettyPrinting().create().toJson(this));
        } catch (Exception e) {
            AutoToolMod.LOGGER.warn("Could not save winautotool.json", e);
        }
    }
}
