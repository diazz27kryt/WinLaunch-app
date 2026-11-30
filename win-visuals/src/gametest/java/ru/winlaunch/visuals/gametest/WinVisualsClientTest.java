package ru.winlaunch.visuals.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Screenshot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Footage branch only: screenshot of the real title screen of the game. */
public class WinVisualsClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> client.options.menuBackgroundBlurriness().set(0));
        context.waitTicks(200);
        String screen = context.computeOnClient(client -> String.valueOf(client.screen));
        System.out.println("WVTITLE screen=" + screen);
        Path dir = Path.of(System.getProperty("java.io.tmpdir"), "wvtitle");
        context.runOnClient(client -> Screenshot.takeScreenshot(client.getMainRenderTarget(), image -> {
            try (NativeImage img = image) {
                Files.createDirectories(dir);
                img.writeToFile(dir.resolve("title.png"));
            } catch (IOException e) {
                System.out.println("WVTITLE failed " + e);
            }
        }));
        context.waitTicks(30);
    }
}
