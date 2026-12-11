package ru.winlaunch.visuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Quick commands shown in the "Quick commands" tab of the Win Visuals menu. One tap runs the commands as the
 * player, so operator rights (or cheats in singleplayer) are needed.
 *
 * To add a command: add one line to {@link #ENTRIES} and two lang lines
 * ({@code winvisuals.gui.opt.qc_<id>} and {@code winvisuals.gui.desc.qc_<id>}) to both lang files.
 */
public final class QuickCommands {
    private QuickCommands() {}

    public record Entry(String id, String icon, String... commands) {}

    public static final List<Entry> ENTRIES = List.of(
        new Entry("survival", "cube", "gamemode survival"),
        new Entry("creative", "star", "gamemode creative"),
        new Entry("adventure", "arrow_up", "gamemode adventure"),
        new Entry("spectator", "monitor", "gamemode spectator"),
        new Entry("day", "sun", "time set day"),
        // Strength V (amplifier 4) for 10 hours = 36000 seconds.
        new Entry("strength", "bolt", "effect give @s minecraft:strength 36000 4"),
        // Night vision with no end, particles hidden.
        new Entry("nightvision", "moon", "effect give @s minecraft:night_vision infinite 0 true")
    );

    public static void run(Entry e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.connection == null) return;
        for (String cmd : e.commands()) mc.player.connection.sendCommand(cmd);
        mc.player.displayClientMessage(Component.literal(I18n.get("winvisuals.gui.qc.done") + ": "
            + I18n.get("winvisuals.gui.opt.qc_" + e.id())), true);
    }
}
