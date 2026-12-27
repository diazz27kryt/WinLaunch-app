package ru.winlaunch.visuals.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import ru.winlaunch.visuals.gui.WinVisualsScreen;

/** Starts the real client with the mod (all mixins are applied), opens the menu and enters a world. */
public class SmokeTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitTicks(40);
        System.out.println("WVSMOKE title-screen-reached");
        context.runOnClient(client -> client.gui.setScreen(new WinVisualsScreen()));
        context.waitTicks(20);
        System.out.println("WVSMOKE menu-opened");
        context.runOnClient(client -> client.gui.setScreen(null));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksDownload();
            context.waitTicks(100);
            System.out.println("WVSMOKE world-entered");
        }
        System.out.println("WVSMOKE done");
    }
}
