package ru.winlaunch.autosave.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import ru.winlaunch.autosave.AutoSave;

/** Drops the player from a height in a flat world and checks that AutoSave stops the damage. */
public class AutoSaveClientTest implements FabricClientGameTest {
    private static void check(String name, boolean ok) {
        System.out.println("ASTEST " + name + "=" + ok);
        if (!ok) throw new AssertionError("AutoSave check failed: " + name);
    }

    private static float health(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.player.getHealth());
    }

    private static void reset(ClientGameTestContext context, TestSingleplayerContext world) {
        world.getServer().runCommand("clear @p");
        world.getServer().runCommand("effect clear @p");
        world.getServer().runCommand("fill -3 -60 -3 6 -20 3 minecraft:air");
        world.getServer().runCommand("tp @p 0.5 -60 0.5 0 0");
        world.getServer().runCommand("effect give @p minecraft:instant_health 1 10 true");
        world.getServer().runCommand("effect give @p minecraft:saturation 1 10 true");
        context.waitTicks(30);
    }

    private static void fall(ClientGameTestContext context, TestSingleplayerContext world, int height) {
        world.getServer().runCommand("tp @p 0.5 " + (-60 + height) + " 0.5 0 0");
        context.waitTicks(40 + height * 3);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> {
            client.options.renderDistance().set(2);
            client.options.simulationDistance().set(5);
            client.options.framerateLimit().set(30);
        });
        try (TestSingleplayerContext world = context.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(ui -> {
                for (var entry : ui.getNormalPresetList()) {
                    if (entry.preset() != null && entry.preset().is(WorldPresets.FLAT)) {
                        ui.setWorldType(entry);
                        break;
                    }
                }
                ui.setGenerateStructures(false);
            })
            .create()) {
            world.getServer().runCommand("gamemode survival @p");
            world.getServer().runCommand("time set noon");
            context.waitTicks(20);

            // Control: with an empty hotbar the fall hurts, so the other checks mean something.
            reset(context, world);
            fall(context, world, 14);
            float hurt = health(context);
            System.out.println("ASTEST control-health=" + hurt);
            check("control-fall-hurts", hurt < 20f);
            check("control-no-save", AutoSave.saves() == 0);

            // Water bucket: no damage, and the bucket comes back empty-to-filled cycle (picked up again).
            reset(context, world);
            world.getServer().runCommand("item replace entity @p hotbar.3 with minecraft:water_bucket");
            fall(context, world, 14);
            check("water-bucket-no-damage", health(context) >= 20f);
            check("water-bucket-used", AutoSave.saves() >= 1);
            context.waitTicks(40);
            check("water-bucket-picked-up", context.computeOnClient(client -> {
                for (int i = 0; i < 9; i++) if (client.player.getInventory().getItem(i).is(net.minecraft.world.item.Items.WATER_BUCKET)) return true;
                return false;
            }));

            // Slime block.
            reset(context, world);
            int before = AutoSave.saves();
            world.getServer().runCommand("item replace entity @p hotbar.5 with minecraft:slime_block 4");
            fall(context, world, 14);
            check("slime-no-damage", health(context) >= 20f);
            check("slime-used", AutoSave.saves() > before);

            // Cobweb.
            reset(context, world);
            before = AutoSave.saves();
            world.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:cobweb 4");
            fall(context, world, 14);
            check("cobweb-no-damage", health(context) >= 20f);
            check("cobweb-used", AutoSave.saves() > before);

            // Ladder along a wall.
            reset(context, world);
            before = AutoSave.saves();
            world.getServer().runCommand("fill 1 -60 0 1 -44 0 minecraft:stone");
            world.getServer().runCommand("item replace entity @p hotbar.2 with minecraft:ladder 32");
            fall(context, world, 14);
            check("ladder-no-damage", health(context) >= 20f);
            check("ladder-used", AutoSave.saves() > before);

            // Off switch.
            reset(context, world);
            AutoSave.setEnabled(false);
            before = AutoSave.saves();
            world.getServer().runCommand("item replace entity @p hotbar.3 with minecraft:water_bucket");
            fall(context, world, 14);
            check("disabled-does-nothing", AutoSave.saves() == before && health(context) < 20f);
            AutoSave.setEnabled(true);
            System.out.println("ASTEST done");
        }
    }
}
