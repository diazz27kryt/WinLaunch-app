package ru.winlaunch.visuals.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import ru.winlaunch.visuals.HudPlus;
import ru.winlaunch.visuals.VisualsConfig;
import ru.winlaunch.visuals.WinVisuals;
import ru.winlaunch.visuals.gui.SnowFx;
import ru.winlaunch.visuals.gui.WinVisualsScreen;
import ru.winlaunch.visuals.gui.XmasCursor;
import ru.winlaunch.visuals.gui.XmasSettings;
import ru.winlaunch.visuals.gui.XmasThemes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Boots a real client, checks Right Shift opens the menu, and screenshots the sky and every tab. */
public class WinVisualsClientTest implements FabricClientGameTest {
    private static final Path SHOTS = Path.of(System.getProperty("java.io.tmpdir"), "wvshots");

    /** Writes the main framebuffer (world + GUI) to a PNG that CI prints afterwards. */
    private static void shot(ClientGameTestContext context, String name) {
        context.runOnClient(client -> Screenshot.takeScreenshot(client.getMainRenderTarget(), image -> {
            try (NativeImage img = image) {
                Files.createDirectories(SHOTS);
                img.writeToFile(SHOTS.resolve(name + ".png"));
                System.out.println("WVSHOT saved " + name);
            } catch (IOException e) {
                System.out.println("WVSHOT failed " + name + " " + e);
            }
        }));
        context.waitTicks(6);
    }

    private static void check(String name, boolean ok) {
        System.out.println("WVTEST " + name + "=" + ok);
        if (!ok) throw new AssertionError("Win Visuals check failed: " + name);
    }

    private static WinVisualsScreen screen(net.minecraft.client.Minecraft client) {
        return (WinVisualsScreen) client.screen;
    }

    /** The whole menu: categories, switches, settings, search, favourites, palette, themes, configs. */
    private static void checkGui(ClientGameTestContext context, VisualsConfig cfg) {
        check("eight-categories", WinVisualsScreen.categoryCount() == 8);
        int modules = WinVisualsScreen.moduleCount();
        check("modules-listed(" + modules + ")", modules >= 30);
        context.runOnClient(client -> client.setScreen(new WinVisualsScreen()));
        context.waitTicks(25);
        shot(context, "wv_gui_home");
        check("menu-not-pausing", context.computeOnClient(client -> !client.screen.isPauseScreen()));
        // The three window styles, and the classic one with the world blurred behind it.
        for (VisualsConfig.UiStyle st : VisualsConfig.UiStyle.values()) {
            cfg.uiStyle = st;
            context.waitTicks(10);
            shot(context, "wv_gui_style_" + st.name().toLowerCase());
        }
        cfg.menuOverlay = false;
        context.waitTicks(8);
        shot(context, "wv_gui_blurred");
        cfg.menuOverlay = true;
        cfg.uiStyle = VisualsConfig.UiStyle.LIQUID;
        context.waitTicks(6);
        // The walk pad holds a key while the menu is open (the touch stick does not work there).
        context.runOnClient(client -> screen(client).latchPadKey(0));
        context.waitTicks(5);
        check("walk-pad-holds-forward", context.computeOnClient(client -> client.options.keyUp.isDown()));
        shot(context, "wv_gui_walkpad");
        context.runOnClient(client -> screen(client).latchPadKey(0));
        context.waitTicks(3);
        check("walk-pad-releases", context.computeOnClient(client -> !client.options.keyUp.isDown()));

        // Every category opens and shows at least one card.
        for (int i = 0; i < WinVisualsScreen.categoryCount(); i++) {
            final int c = i;
            context.runOnClient(client -> screen(client).selectCategory(c));
            context.waitTicks(8);
            int shown = context.computeOnClient(client -> screen(client).shownCount());
            check("category-" + ru.winlaunch.visuals.gui.Modules.CATEGORIES[i] + "-has-cards(" + shown + ")", shown > 0);
            shot(context, "wv_gui_cat_" + ru.winlaunch.visuals.gui.Modules.CATEGORIES[i]);
        }

        // Every card with a switch really flips its setting, and flips it back.
        int flipped = 0;
        for (ru.winlaunch.visuals.gui.Modules.Module m : ru.winlaunch.visuals.gui.Modules.all()) {
            if (!m.hasSwitch() || m.id.equals("resources")) continue;
            boolean was = m.on.getAsBoolean();
            m.setOn.accept(!was);
            boolean now = m.on.getAsBoolean();
            m.setOn.accept(was);
            if (now == was || m.on.getAsBoolean() != was) check("switch-" + m.id, false);
            flipped++;
        }
        check("switches-flip(" + flipped + ")", flipped >= 25);

        // Christmas effects: every one has a card, all are off by default, and a card really drives its setting.
        int xfx = 0;
        boolean allOff = true;
        for (ru.winlaunch.visuals.christmas.XmasModules.Module x : ru.winlaunch.visuals.christmas.XmasModules.ALL) {
            ru.winlaunch.visuals.gui.Modules.Module card = ru.winlaunch.visuals.gui.Modules.find(x.id());
            if (card == null || !card.hasSwitch()) { check("xmasfx-card-" + x.id(), false); continue; }
            xfx++;
            allOff &= !card.on.getAsBoolean();
        }
        check("xmasfx-cards(" + xfx + ")", xfx == ru.winlaunch.visuals.christmas.XmasModules.ALL.size() && xfx >= 25);
        check("xmasfx-all-off-by-default", allOff && !VisualsConfig.get().xmas.any());
        ru.winlaunch.visuals.gui.Modules.find("fx_snowfall").setOn.accept(true);
        check("xmasfx-card-turns-on", VisualsConfig.get().xmas.any());
        ru.winlaunch.visuals.gui.Modules.find("fx_snowfall").setOn.accept(false);
        check("xmasfx-card-turns-off", !VisualsConfig.get().xmas.any());

        // The settings panel of a card opens.
        context.runOnClient(client -> {
            screen(client).selectCategory(4);
            screen(client).openModule("crosshair");
        });
        context.waitTicks(15);
        check("settings-open", context.computeOnClient(client -> screen(client).openedModule().equals("crosshair")));
        shot(context, "wv_gui_settings");
        context.runOnClient(client -> screen(client).openModule("kill"));
        context.waitTicks(15);
        shot(context, "wv_gui_settings_kill");
        context.runOnClient(client -> screen(client).showNav("all"));
        context.waitTicks(5);

        // A real mouse drag on the grid scrolls it and does not flip anything.
        boolean fpsBefore = cfg.showFps;
        context.runOnClient(client -> screen(client).showNav("all"));
        context.waitTicks(5);
        double[] p = context.computeOnClient(client -> {
            double[] cc = screen(client).cardCentre("sky");
            double k = client.getWindow().getGuiScale();
            return cc == null ? null : new double[] {cc[0] * k, cc[1] * k, k};
        });
        if (p != null) {
            context.getInput().setCursorPos(p[0], p[1]);
            context.waitTicks(2);
            context.getInput().holdMouse(0);
            context.waitTicks(2);
            for (int i = 1; i <= 6; i++) {
                context.getInput().setCursorPos(p[0], p[1] - i * 14 * p[2]);
                context.waitTicks(2);
            }
            context.getInput().releaseMouse(0);
            context.waitTicks(3);
            int scrolled = context.computeOnClient(client -> screen(client).scrollOffset());
            shot(context, "wv_gui_scrolled");
            check("drag-scrolls-grid(" + scrolled + ")", scrolled > 0);
        }
        check("drag-does-not-toggle", cfg.showFps == fpsBefore);

        // Search by name and by description.
        context.runOnClient(client -> screen(client).setQuery("totem"));
        context.waitTicks(8);
        check("search-by-name", context.computeOnClient(client -> screen(client).shownCount()) >= 1);
        shot(context, "wv_gui_search");
        context.runOnClient(client -> screen(client).setQuery("qqqzzz"));
        context.waitTicks(5);
        check("search-nothing", context.computeOnClient(client -> screen(client).shownCount()) == 0);
        context.runOnClient(client -> screen(client).setQuery(""));
        context.waitTicks(5);
        check("search-cleared", context.computeOnClient(client -> screen(client).shownCount()) == WinVisualsScreen.moduleCount());

        // Favourites.
        context.runOnClient(client -> {
            cfg.favorites.clear();
            screen(client).toggleFavorite("showfps");
            screen(client).showFavorites();
        });
        context.waitTicks(8);
        check("favorites-list", context.computeOnClient(client -> screen(client).shownCount()) == 1);
        shot(context, "wv_gui_favorites");
        context.runOnClient(client -> screen(client).toggleFavorite("showfps"));
        context.waitTicks(3);
        check("favorites-removed", context.computeOnClient(client -> screen(client).shownCount()) == 0);

        checkInterfacePage(context, cfg);
        checkConfigs(context, cfg);
        checkXmas(context, cfg);
        context.runOnClient(client -> client.setScreen(null));
        context.waitTicks(3);
    }

    private static void moveMouse(ClientGameTestContext context, double guiX, double guiY) {
        double k = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
        context.getInput().setCursorPos(guiX * k, guiY * k);
        context.waitTicks(3);
    }

    /** The Christmas look: themes, preview, snow, cursor, saving, old configs. */
    private static void checkXmas(ClientGameTestContext context, VisualsConfig cfg) {
        XmasSettings xs = XmasSettings.get();
        XmasSettings fresh = new XmasSettings();
        check("xmas-defaults-standard", fresh.theme == XmasSettings.Theme.OFF && !fresh.snowOn && fresh.cursor == XmasSettings.Cursor.OFF);

        // an old config file has no "xmas" part, and a damaged one has wrong numbers: both come out valid
        VisualsConfig old = new com.google.gson.Gson().fromJson("{\"menuOpacity\":0.8,\"xmasGui\":null}", VisualsConfig.class);
        check("xmas-old-config-has-no-section", old.xmasGui == null);
        XmasSettings bad = new com.google.gson.Gson().fromJson(
            "{\"theme\":\"NOPE\",\"snowCount\":99999,\"snowSpeed\":-4,\"cursorSize\":50,\"snowColor\":\"zz\"}", XmasSettings.class);
        bad.sanitize();
        check("xmas-bad-values-fixed", bad.theme == XmasSettings.Theme.OFF && bad.snowCount == XmasSettings.SNOW_MAX
            && bad.snowSpeed >= 0.3f && bad.cursorSize <= 2f && VisualsConfig.validColor(bad.snowColor));

        context.runOnClient(client -> screen(client).showNav("xmas"));
        context.waitTicks(12);
        shot(context, "wv_xmas_page");
        check("xmas-standard-by-default", XmasThemes.active() == null);

        int mainBefore = ru.winlaunch.visuals.gui.UiColors.argb(ru.winlaunch.visuals.gui.UiColors.Slot.MAIN);
        for (XmasThemes.Pal pal : XmasThemes.ALL) {
            xs.theme = pal.id();
            context.waitTicks(8);
            check("xmas-theme-" + pal.key() + "-instant", XmasThemes.active() == pal);
            shot(context, "wv_xmas_theme_" + pal.key());
        }
        // the player's own menu colours are not overwritten by a theme
        check("xmas-theme-keeps-own-colours", ru.winlaunch.visuals.gui.UiColors.argb(ru.winlaunch.visuals.gui.UiColors.Slot.MAIN) == mainBefore);

        // preview of a theme: shown at once, ends by itself
        xs.theme = XmasSettings.Theme.OFF;
        XmasThemes.setPreview(XmasThemes.FROST, false);
        check("xmas-preview-shows", XmasThemes.active() == XmasThemes.FROST);
        context.waitTicks(12);
        check("xmas-preview-ends", XmasThemes.active() == null);

        // back to the standard look
        xs.theme = XmasSettings.Theme.FROST;
        context.waitTicks(4);
        xs.theme = XmasSettings.Theme.OFF;
        context.waitTicks(4);
        check("xmas-back-to-standard", XmasThemes.active() == null);
        shot(context, "wv_xmas_standard");

        // snow: the flakes are created once (at most the cap), counts follow the setting, and it stops with the menu
        xs.theme = XmasSettings.Theme.MIDNIGHT;
        xs.snowOn = true;
        xs.snowCount = 200;
        context.waitTicks(30);
        check("xmas-snow-count", SnowFx.liveCount() == 200);
        shot(context, "wv_xmas_snow");
        xs.snowCount = 99999;
        xs.sanitize();
        context.waitTicks(10);
        check("xmas-snow-capped", SnowFx.liveCount() <= SnowFx.capacity() && SnowFx.capacity() == XmasSettings.SNOW_MAX);
        xs.snowCount = 30;
        context.waitTicks(10);
        check("xmas-snow-fewer", SnowFx.liveCount() == 30);
        xs.snowCount = 160;
        xs.snowGlow = true;
        xs.snowColor = "BFE6FF";
        xs.snowSize = 1.6f;
        context.waitTicks(20);
        shot(context, "wv_xmas_snow_blue");
        xs.snowOn = false;
        context.waitTicks(6);
        xs.snowOn = true;

        // cursors
        xs.snowCount = 60;
        for (XmasSettings.Cursor cur : XmasSettings.Cursor.values()) {
            if (cur == XmasSettings.Cursor.OFF) continue;
            xs.cursor = cur;
            moveMouse(context, 200, 120);
            moveMouse(context, 260, 150);
            moveMouse(context, 300, 160);
            shot(context, "wv_xmas_cursor_" + cur.name().toLowerCase());
            check("xmas-cursor-" + cur.name().toLowerCase() + "-hides-pointer", XmasCursor.pointerHidden());
        }
        xs.cursorColorOn = true;
        xs.cursorColor = "FF4BD8";
        xs.cursorSize = 1.5f;
        xs.cursor = XmasSettings.Cursor.GOLDEN;
        moveMouse(context, 220, 140);
        moveMouse(context, 280, 170);
        shot(context, "wv_xmas_cursor_custom");
        xs.cursorColorOn = false;
        xs.cursorSize = 1f;
        xs.cursor = XmasSettings.Cursor.OFF;
        context.waitTicks(6);
        check("xmas-cursor-off-gives-pointer-back", !XmasCursor.pointerHidden());

        // the page with the settings of snow and cursor
        xs.theme = XmasSettings.Theme.CLASSIC;
        context.runOnClient(client -> screen(client).showNav("xmas"));
        context.waitTicks(10);
        shot(context, "wv_xmas_page_classic");

        // saved after a restart: written to the file and read back
        xs.theme = XmasSettings.Theme.GOLDEN;
        xs.snowOn = true;
        xs.snowCount = 222;
        xs.cursor = XmasSettings.Cursor.FROST;
        cfg.save();
        Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("winvisuals.json");
        VisualsConfig back;
        try {
            back = new com.google.gson.Gson().fromJson(Files.readString(file), VisualsConfig.class);
        } catch (IOException e) {
            back = null;
        }
        check("xmas-settings-saved", back != null && back.xmasGui != null && back.xmasGui.theme == XmasSettings.Theme.GOLDEN
            && back.xmasGui.snowOn && back.xmasGui.snowCount == 222 && back.xmasGui.cursor == XmasSettings.Cursor.FROST);

        // closing the menu stops the snow and gives the pointer back
        context.runOnClient(client -> client.setScreen(null));
        context.waitTicks(4);
        check("xmas-snow-stops-on-close", SnowFx.liveCount() == 0);
        check("xmas-pointer-restored-on-close", !XmasCursor.pointerHidden());
        check("xmas-theme-stays-after-close", XmasThemes.active() == XmasThemes.GOLDEN);

        // everything off again for the other checks
        xs.snowOn = false;
        xs.cursor = XmasSettings.Cursor.OFF;
        xs.theme = XmasSettings.Theme.OFF;
        xs.snowCount = 140;
        xs.snowColor = "FFFFFF";
        xs.snowSize = 1f;
        cfg.save();
        context.runOnClient(client -> client.setScreen(new WinVisualsScreen()));
        context.waitTicks(10);
    }

    /** Palette (HEX and RGB), themes, appearance sliders. */
    private static void checkInterfacePage(ClientGameTestContext context, VisualsConfig cfg) {
        context.runOnClient(client -> screen(client).showNav("uipage"));
        context.waitTicks(10);
        shot(context, "wv_gui_interface");
        String before = ru.winlaunch.visuals.gui.UiColors.get(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT);
        context.runOnClient(client -> screen(client).openPalette(1));
        context.waitTicks(10);
        check("palette-opens", context.computeOnClient(client -> screen(client).popupOpen()));
        shot(context, "wv_gui_palette");
        context.runOnClient(client -> screen(client).closePopup());
        context.waitTicks(3);
        check("palette-closes", !context.computeOnClient(client -> screen(client).popupOpen()));

        // HEX and RGB values reach the interface colour at once.
        ru.winlaunch.visuals.gui.UiColors.set(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT, "12AB34");
        context.waitTicks(3);
        check("palette-hex-sets-colour", ru.winlaunch.visuals.gui.UiColors.get(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT).equalsIgnoreCase("12AB34")
            && cfg.uiAccent.equalsIgnoreCase("12AB34")
            && (ru.winlaunch.visuals.gui.UiColors.argb(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT) & 0xFFFFFF) == 0x12AB34);
        int rgb = (200 << 16) | (30 << 8) | 90;
        ru.winlaunch.visuals.gui.UiColors.set(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT, String.format("%06X", rgb));
        check("palette-rgb-sets-colour", (ru.winlaunch.visuals.gui.UiColors.argb(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT) & 0xFFFFFF) == rgb);
        context.waitTicks(5);
        shot(context, "wv_gui_interface_recoloured");

        // Own theme: save, change the colour, apply the theme back, delete it.
        String theme = ru.winlaunch.visuals.gui.UiColors.saveCurrent("Test theme");
        check("theme-saved", ru.winlaunch.visuals.gui.UiColors.themes().stream().anyMatch(t -> t.name().equals(theme)));
        ru.winlaunch.visuals.gui.UiColors.set(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT, "FFFFFF");
        check("theme-applies", ru.winlaunch.visuals.gui.UiColors.apply(theme)
            && (ru.winlaunch.visuals.gui.UiColors.argb(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT) & 0xFFFFFF) == rgb);
        check("theme-deleted", ru.winlaunch.visuals.gui.UiColors.delete(theme)
            && ru.winlaunch.visuals.gui.UiColors.themes().stream().noneMatch(t -> t.name().equals(theme)));
        ru.winlaunch.visuals.gui.UiColors.set(ru.winlaunch.visuals.gui.UiColors.Slot.ACCENT, before);
        context.waitTicks(3);
    }

    private static void storeFails(String name, String key, java.util.concurrent.Callable<?> call) {
        try {
            call.call();
            check(name, false);
        } catch (ru.winlaunch.visuals.ConfigStore.StoreException e) {
            check(name + "(" + e.key + ")", e.key.equals(key));
        } catch (Exception e) {
            check(name + "-unexpected-" + e, false);
        }
    }

    /** .wvcfg: create, load, update, rename, duplicate, delete, export, import, bad import, share code. */
    private static void checkConfigs(ClientGameTestContext context, VisualsConfig cfg) {
        try {
            for (ru.winlaunch.visuals.ConfigStore.Entry e : ru.winlaunch.visuals.ConfigStore.list()) ru.winlaunch.visuals.ConfigStore.delete(e.name());
            cfg.maxParticles = 111;
            String a = ru.winlaunch.visuals.ConfigStore.create("Alpha");
            check("cfg-created", a.equals("Alpha") && ru.winlaunch.visuals.ConfigStore.exists("Alpha")
                && ru.winlaunch.visuals.ConfigStore.active().equals("Alpha"));
            cfg.maxParticles = 222;
            ru.winlaunch.visuals.ConfigStore.load("Alpha");
            check("cfg-loaded", cfg.maxParticles == 111);
            cfg.maxParticles = 333;
            ru.winlaunch.visuals.ConfigStore.update("Alpha");
            cfg.maxParticles = 50;
            ru.winlaunch.visuals.ConfigStore.load("Alpha");
            check("cfg-updated", cfg.maxParticles == 333);
            String r = ru.winlaunch.visuals.ConfigStore.rename("Alpha", "Beta");
            check("cfg-renamed", r.equals("Beta") && !ru.winlaunch.visuals.ConfigStore.exists("Alpha") && ru.winlaunch.visuals.ConfigStore.exists("Beta"));
            String d = ru.winlaunch.visuals.ConfigStore.duplicate("Beta");
            check("cfg-duplicated", !d.equals("Beta") && ru.winlaunch.visuals.ConfigStore.exists(d));
            storeFails("cfg-duplicate-name-rejected", "exists", () -> ru.winlaunch.visuals.ConfigStore.create("Beta"));
            storeFails("cfg-empty-name-rejected", "noname", () -> ru.winlaunch.visuals.ConfigStore.create("   "));
            storeFails("cfg-missing-rejected", "missing", () -> { ru.winlaunch.visuals.ConfigStore.load("Nope"); return null; });

            // The window shows them.
            context.runOnClient(client -> screen(client).showNav("configs"));
            context.runOnClient(client -> screen(client).refresh());
            context.waitTicks(10);
            shot(context, "wv_gui_configs");

            // Export to a file and a share code, import both back.
            java.nio.file.Path file = ru.winlaunch.visuals.ConfigStore.exportFile("Beta");
            check("cfg-exported-file", Files.isRegularFile(file) && file.getFileName().toString().endsWith(".wvcfg"));
            String code = ru.winlaunch.visuals.ConfigStore.exportCode("Beta");
            check("cfg-share-code", code.startsWith("WVCFG1:"));
            String fromFile = ru.winlaunch.visuals.ConfigStore.importFrom(file.toString());
            String fromCode = ru.winlaunch.visuals.ConfigStore.importFrom(code);
            check("cfg-imported", ru.winlaunch.visuals.ConfigStore.exists(fromFile) && ru.winlaunch.visuals.ConfigStore.exists(fromCode));
            cfg.maxParticles = 50;
            ru.winlaunch.visuals.ConfigStore.load(fromCode);
            check("cfg-imported-values", cfg.maxParticles == 333);

            // A broken import must be rejected and must not touch the live settings.
            cfg.maxParticles = 77;
            Path bad = SHOTS.resolve("broken.wvcfg");
            Files.createDirectories(SHOTS);
            Files.writeString(bad, "{ this is not json");
            storeFails("cfg-bad-file-rejected", "badfile", () -> ru.winlaunch.visuals.ConfigStore.importFrom(bad.toString()));
            Path foreign = SHOTS.resolve("foreign.wvcfg");
            Files.writeString(foreign, "{\"format\":\"something-else\",\"version\":1}");
            storeFails("cfg-foreign-file-rejected", "notconfig", () -> ru.winlaunch.visuals.ConfigStore.importFrom(foreign.toString()));
            Path future = SHOTS.resolve("future.wvcfg");
            Files.writeString(future, "{\"format\":\"wvcfg\",\"version\":999,\"settings\":{}}");
            storeFails("cfg-future-version-rejected", "version", () -> ru.winlaunch.visuals.ConfigStore.importFrom(future.toString()));
            storeFails("cfg-bad-code-rejected", "badcode", () -> ru.winlaunch.visuals.ConfigStore.importFrom("WVCFG1:!!!not-base64!!!"));
            storeFails("cfg-missing-file-rejected", "nofile", () -> ru.winlaunch.visuals.ConfigStore.importFrom("does-not-exist-123"));
            check("bad-import-keeps-settings", cfg.maxParticles == 77);

            // Delete.
            ru.winlaunch.visuals.ConfigStore.delete(d);
            check("cfg-deleted", !ru.winlaunch.visuals.ConfigStore.exists(d));
            for (ru.winlaunch.visuals.ConfigStore.Entry e : ru.winlaunch.visuals.ConfigStore.list()) ru.winlaunch.visuals.ConfigStore.delete(e.name());
            check("cfg-all-deleted", ru.winlaunch.visuals.ConfigStore.list().isEmpty());
            cfg.maxParticles = 300;
        } catch (Exception e) {
            e.printStackTrace();
            check("configs-no-exception-" + e, false);
        }
    }

    /** The held item moved and turned, and one swing style in the middle of its movement. */
    private static void checkHands(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:diamond_sword");
        context.waitTicks(30);
        shot(context, "wv_hands_vanilla");
        int before = ru.winlaunch.visuals.HandView.applied();
        check("hands-off-changes-nothing", before == 0);
        cfg.handView = true;
        cfg.handX = -4;
        cfg.handY = 3;
        cfg.handSize = 0.7f;
        cfg.handTilt = 20f;
        context.waitTicks(10);
        shot(context, "wv_hands_moved");
        check("hands-applied", ru.winlaunch.visuals.HandView.applied() > before);
        // every swing style from the normal place, caught in the middle of the movement
        cfg.handX = 0;
        cfg.handY = 0;
        cfg.handSize = 1f;
        cfg.handTilt = 0f;
        for (VisualsConfig.SwingStyle style : VisualsConfig.SwingStyle.values()) {
            cfg.swingStyle = style;
            context.waitTicks(20);
            context.runOnClient(client -> client.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND));
            context.waitTicks(2);
            shot(context, "wv_hands_swing_" + style.name().toLowerCase());
        }
        cfg.handView = false;
        cfg.swingStyle = VisualsConfig.SwingStyle.VANILLA;
        cfg.handX = 0;
        cfg.handY = 0;
        cfg.handSize = 1f;
        cfg.handTilt = 0f;
        world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:air");
        context.waitTicks(10);
    }

    /** A model picked from a file replaces the player's body; a broken file is refused. */
    private static void checkCharacter(ClientGameTestContext context, VisualsConfig cfg) {
        try {
            Files.createDirectories(SHOTS);
            Path good = SHOTS.resolve("wv_test_model.glb");
            try (java.io.InputStream in = WinVisualsClientTest.class.getResourceAsStream("/wv_test_model.glb")) {
                Files.write(good, in.readAllBytes());
            }
            Path bad = SHOTS.resolve("broken.glb");
            Files.writeString(bad, "not a model");
            check("character-off-draws-nothing", ru.winlaunch.visuals.model.CharacterModel.drawn() == 0);
            check("character-broken-refused", context.computeOnClient(c -> ru.winlaunch.visuals.model.CharacterModel.use(bad)) != null && !cfg.charModel);
            check("character-loaded", context.computeOnClient(c -> ru.winlaunch.visuals.model.CharacterModel.use(good)) == null && cfg.charModel);
            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            context.waitTicks(20);
            shot(context, "wv_character");
            check("character-drawn", ru.winlaunch.visuals.model.CharacterModel.drawn() > 0);
            context.runOnClient(client -> client.setScreen(new ru.winlaunch.visuals.gui.ModelPickScreen(null)));
            context.waitTicks(5);
            shot(context, "wv_character_files");
            context.runOnClient(client -> {
                client.setScreen(null);
                client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            });
            cfg.charModel = false;
            context.waitTicks(5);
        } catch (IOException e) {
            check("character-test-" + e, false);
        }
    }

    /** Real attack key on a real mob: hit effects, every ESP style, no ESP through a wall, kill effect. */
    private static void checkCombat(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("gamemode creative @p");
        world.getServer().runCommand("tp @p ~ ~ ~ 0 28");
        context.waitTicks(10);
        world.getServer().runCommand("execute at @p run summon minecraft:cow ~ ~ ~2.2 {NoAI:1b,Silent:1b}");
        context.waitTicks(30);

        cfg.targetEsp = true;
        cfg.targetHud = true;
        for (VisualsConfig.EspStyle style : VisualsConfig.EspStyle.values()) {
            cfg.espStyle = style;
            long frames = ru.winlaunch.visuals.TargetEsp.frames();
            context.waitTicks(8);
            check("esp-" + style, ru.winlaunch.visuals.TargetEsp.frames() > frames);
            shot(context, "wv_esp_" + style.name().toLowerCase());
        }

        cfg.hitEffects = true;
        cfg.targetEsp = false;
        for (VisualsConfig.HitStyle only : new VisualsConfig.HitStyle[] {VisualsConfig.HitStyle.CUBES, VisualsConfig.HitStyle.AURA, VisualsConfig.HitStyle.BLOOD, VisualsConfig.HitStyle.STARS, VisualsConfig.HitStyle.RINGS}) {
            for (VisualsConfig.HitStyle st : VisualsConfig.HitStyle.values()) cfg.hitStyles.put(st.name(), st == only);
            context.runOnClient(client -> {
                for (net.minecraft.world.entity.Entity e : client.level.entitiesForRendering()) {
                    if (e.getType() == net.minecraft.world.entity.EntityType.COW) {
                        ru.winlaunch.visuals.HitEffects.hit(client.level, e, false);
                        break;
                    }
                }
            });
            context.waitTicks(7);
            shot(context, "wv_hitone_" + only.name().toLowerCase());
            context.waitTicks(25);
        }
        cfg.targetEsp = true;
        for (VisualsConfig.HitStyle style : VisualsConfig.HitStyle.values()) cfg.hitStyles.put(style.name(), true);
        cfg.hitEffects = true;
        long spawned = ru.winlaunch.visuals.PerfGovernor.spawnedTotal();
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(3);
        check("real-hit-spawns-particles", ru.winlaunch.visuals.PerfGovernor.spawnedTotal() > spawned);
        shot(context, "wv_hit");

        world.getServer().runCommand("execute at @p run fill ~-2 ~ ~1 ~2 ~3 ~1 minecraft:stone");
        context.waitTicks(15);
        long hidden = ru.winlaunch.visuals.TargetEsp.frames();
        context.waitTicks(10);
        check("esp-hidden-behind-wall", ru.winlaunch.visuals.TargetEsp.frames() == hidden);
        world.getServer().runCommand("execute at @p run fill ~-2 ~ ~1 ~2 ~3 ~1 minecraft:air");
        context.waitTicks(15);

        cfg.killEffects = true;
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(3);
        world.getServer().runCommand("kill @e[type=minecraft:cow]");
        context.waitTicks(5);
        check("real-kill-starts-effect", ru.winlaunch.visuals.KillEffects.active() > 0);
        shot(context, "wv_kill_real");
        // The target window with a fully equipped target and golden hearts.
        context.waitTicks(40);
        cfg.killEffects = false;
        world.getServer().runCommand("execute at @p run summon minecraft:armor_stand ~ ~ ~2.2 {NoGravity:0b,ShowArms:1b,AbsorptionAmount:8f,"
            + "equipment:{mainhand:{id:\"minecraft:diamond_sword\"},offhand:{id:\"minecraft:shield\"},"
            + "head:{id:\"minecraft:diamond_helmet\",components:{\"minecraft:damage\":120}},chest:{id:\"minecraft:diamond_chestplate\"},"
            + "legs:{id:\"minecraft:diamond_leggings\"},feet:{id:\"minecraft:diamond_boots\"}}}");
        context.waitTicks(40);
        cfg.targetHud = true;
        context.waitTicks(10);
        shot(context, "wv_target_window");
        check("target-kept-while-looking", context.computeOnClient(client ->
            ru.winlaunch.visuals.CombatTracker.visibleTarget(client) != null));
        world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 180 0");
        context.waitTicks(30);
        check("target-gone-after-looking-away", context.computeOnClient(client ->
            ru.winlaunch.visuals.CombatTracker.visibleTarget(client) == null));
        world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
        world.getServer().runCommand("kill @e[type=minecraft:armor_stand]");
        cfg.targetEsp = false;
        cfg.targetHud = false;
        context.waitTicks(60);
    }

    /** All HUD panels with real armour, items and effects, then real damage from a known side. */
    private static void checkHuds(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        check("combat-hud-counted-real-hits", ru.winlaunch.visuals.Huds.hits() >= 2);
        world.getServer().runCommand("item replace entity @p armor.head with minecraft:diamond_helmet[damage=100]");
        world.getServer().runCommand("item replace entity @p armor.chest with minecraft:iron_chestplate[damage=200]");
        world.getServer().runCommand("item replace entity @p weapon.mainhand with minecraft:diamond_sword[damage=40]");
        world.getServer().runCommand("effect give @p minecraft:speed 120 1");
        world.getServer().runCommand("gamemode survival @p");
        context.waitTicks(40);
        cfg.armorHud = true;
        cfg.potionHud = true;
        cfg.keystrokes = true;
        cfg.combatHud = true;
        cfg.itemHud = true;
        cfg.damageIndicator = true;
        long panels = ru.winlaunch.visuals.Huds.panels();
        context.waitTicks(10);
        check("hud-panels-drawn", ru.winlaunch.visuals.Huds.panels() > panels);
        int taken = ru.winlaunch.visuals.Huds.damageTaken();
        // Damage coming from the player's right side (yaw 0 looks along +Z, so right is -X).
        world.getServer().runCommand("execute at @p run damage @p 2 minecraft:mob_attack at ~-3 ~ ~");
        context.waitTicks(4);
        // Advancement pop-ups would cover the potion panel on the screenshot.
        context.runOnClient(client -> client.getToastManager().clear());
        context.waitTicks(1);
        shot(context, "wv_huds");
        check("damage-indicator-saw-damage", ru.winlaunch.visuals.Huds.damageTaken() > taken);
        world.getServer().runCommand("gamemode creative @p");
        cfg.armorHud = false;
        cfg.potionHud = false;
        cfg.keystrokes = false;
        cfg.combatHud = false;
        cfg.itemHud = false;
        cfg.damageIndicator = false;
    }

    private static void drag(ClientGameTestContext context, double fromX, double fromY, double toX, double toY) {
        double k = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
        context.getInput().setCursorPos(fromX * k, fromY * k);
        context.waitTicks(2);
        context.getInput().holdMouse(0);
        context.waitTicks(2);
        for (int i = 1; i <= 4; i++) {
            context.getInput().setCursorPos((fromX + (toX - fromX) * i / 4) * k, (fromY + (toY - fromY) * i / 4) * k);
            context.waitTicks(2);
        }
        context.getInput().releaseMouse(0);
        context.waitTicks(3);
    }

    /** Menu extras: themes, search, favourites, colour picker, HUD editor and profiles. */
    private static void checkMenuExtras(ClientGameTestContext context, VisualsConfig cfg) {
        context.runOnClient(client -> client.setScreen(new WinVisualsScreen()));
        context.waitTicks(5);
        cfg.theme = VisualsConfig.Theme.VIOLET;
        context.waitTicks(5);
        shot(context, "wv_theme");
        String[] picked = {"3366FF"};
        context.runOnClient(client -> client.setScreen(new ru.winlaunch.visuals.gui.ColorPickerScreen(
            client.screen, () -> picked[0], v -> picked[0] = v)));
        context.waitTicks(5);
        shot(context, "wv_picker");
        context.runOnClient(client -> ((ru.winlaunch.visuals.gui.ColorPickerScreen) client.screen).accept());
        context.waitTicks(3);
        check("picker-keeps-color(" + picked[0] + ")", picked[0].equals("3366FF") && cfg.recentColors.contains("3366FF"));

        cfg.hudLayout.clear();
        context.runOnClient(client -> client.setScreen(new ru.winlaunch.visuals.gui.HudEditorScreen(client.screen)));
        context.waitTicks(5);
        int[] r = context.computeOnClient(client -> ru.winlaunch.visuals.Huds.rect("keys",
            client.screen.width, client.screen.height));
        drag(context, r[0] + 8, r[1] + 8, r[0] + 78, r[1] + 40);
        check("hud-editor-drag-moves-panel", cfg.hud("keys").x > 40 && cfg.hud("keys").y > 15);
        shot(context, "wv_hudedit");
        context.runOnClient(client -> client.setScreen(null));

        cfg.maxParticles = 333;
        check("profile-save", ru.winlaunch.visuals.Profiles.save(1));
        ru.winlaunch.visuals.Profiles.apply(ru.winlaunch.visuals.Profiles.Builtin.WEAK_PHONE);
        check("builtin-profile", cfg.maxParticles == 80);
        check("profile-load", ru.winlaunch.visuals.Profiles.load(1) && cfg.maxParticles == 333);
        cfg.theme = VisualsConfig.Theme.MONO;
        cfg.maxParticles = 300;
        cfg.favorites.clear();
        context.waitTicks(5);
    }

    /** Crosshair, block outline, totem effects (including a real totem pop), hit sounds and new cosmetics. */
    private static void checkNewVisuals(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("tp @p ~ ~ ~ 0 55");
        context.waitTicks(20);
        cfg.crosshair = true;
        cfg.crosshairStyle = VisualsConfig.CrosshairStyle.CIRCLE;
        cfg.crosshairColor = "5CF2C0";
        cfg.blockOutline = true;
        cfg.outlineStyle = VisualsConfig.OutlineStyle.FILLED;
        cfg.outlineWidth = 2f;
        long crosshairs = ru.winlaunch.visuals.Crosshair.drawn();
        long outlines = ru.winlaunch.visuals.WorldExtras.outlines();
        context.waitTicks(10);
        check("custom-crosshair-drawn", ru.winlaunch.visuals.Crosshair.drawn() > crosshairs);
        check("block-outline-drawn", ru.winlaunch.visuals.WorldExtras.outlines() > outlines);
        shot(context, "wv_crosshair_outline");
        cfg.outlineStyle = VisualsConfig.OutlineStyle.CORNERS;
        cfg.crosshairStyle = VisualsConfig.CrosshairStyle.CROSS;
        context.waitTicks(5);
        shot(context, "wv_crosshair_corners");
        cfg.crosshair = false;
        cfg.blockOutline = false;

        for (VisualsConfig.HitSound sound : VisualsConfig.HitSound.values()) {
            cfg.hitSound = sound;
            context.runOnClient(client -> ru.winlaunch.visuals.HitSounds.play(client.level, client.player));
        }
        cfg.hitSound = VisualsConfig.HitSound.OFF;

        world.getServer().runCommand("tp @p ~ ~ ~ 0 5");
        context.waitTicks(20);
        for (VisualsConfig.TotemStyle style : VisualsConfig.TotemStyle.values()) {
            long spawned = ru.winlaunch.visuals.PerfGovernor.spawnedTotal();
            context.runOnClient(client -> ru.winlaunch.visuals.TotemEffects.preview(client.level, client.player.getX(),
                client.player.getY(), client.player.getZ() + 4.0, 180f, style));
            context.waitTicks(8);
            shot(context, "wv_totem_" + style.name().toLowerCase());
            context.waitTicks(40);
            check("totem-" + style, ru.winlaunch.visuals.PerfGovernor.spawnedTotal() > spawned
                && ru.winlaunch.visuals.TotemEffects.active() == 0);
        }

        // A real totem pop: the server reports it and the network hook must start the effect.
        cfg.totemEffects = true;
        world.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:totem_of_undying");
        world.getServer().runCommand("gamemode survival @p");
        context.waitTicks(30);
        world.getServer().runCommand("damage @p 100 minecraft:magic");
        context.waitTicks(4);
        check("real-totem-pop-starts-effect", ru.winlaunch.visuals.TotemEffects.active() > 0);
        world.getServer().runCommand("gamemode creative @p");
        world.getServer().runCommand("effect clear @p");
        cfg.totemEffects = false;
        context.waitTicks(50);

        cfg.cosmeticCape = true;
        cfg.cosmeticMask = true;
        cfg.cosmeticAura = true;
        world.getServer().runCommand("tp @p ~ ~ ~ 20 12");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        context.waitTicks(15);
        shot(context, "wv_cos2_back");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(10);
        shot(context, "wv_cos2_front");
        // Without armour the cape and mask can be checked on the screenshot as well.
        for (String slot : new String[] {"armor.head", "armor.chest"}) {
            world.getServer().runCommand("item replace entity @p " + slot + " with minecraft:air");
        }
        context.runOnClient(client -> client.getToastManager().clear());
        context.waitTicks(10);
        shot(context, "wv_cos3_front");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        context.waitTicks(10);
        shot(context, "wv_cos3_back");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        cfg.cosmeticCape = false;
        cfg.cosmeticMask = false;
        cfg.cosmeticAura = false;
    }

    /** Cosmetic Studio: the screen and its preview, every new style, presets, export/import and a damaged file. */
    private static void checkStudio(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        for (var e : ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.values()) {
            context.runOnClient(client -> ru.winlaunch.visuals.cosmetic.studio.StudioConfig.wear(e, false));
        }
        context.runOnClient(client -> client.setScreen(new ru.winlaunch.visuals.gui.CosmeticStudioScreen(null)));
        context.waitTicks(10);
        studio(context, "wings_feather", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.WINGS, 1, 0, 0, 200f);
        studio(context, "wings_energy", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.WINGS, 2, 0, 0, 20f);
        studio(context, "wings_crystal", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.WINGS, 3, 0, 0, 200f);
        studio(context, "wings_neon", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.WINGS, 4, 0, 2, 20f);
        studio(context, "cape_pattern", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.CAPE, 3, 1, 1, 200f);
        studio(context, "back_seal", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.BACK, 0, 0, 0, 200f);
        studio(context, "back_construction", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.BACK, 2, 0, 0, 200f);
        studio(context, "back_emblem", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.BACK, 3, 0, 0, 200f);
        context.runOnClient(client -> ru.winlaunch.visuals.cosmetic.studio.StudioConfig.part(
            ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.AURA).layers = 30);
        studio(context, "aura_layers", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.AURA, 0, 0, 0, 180f);
        studio(context, "halo_crown", ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.HALO, 2, 0, 0, 180f);
        context.runOnClient(client -> ((ru.winlaunch.visuals.gui.CosmeticStudioScreen) client.screen).showTab(9, 0, 180f));
        context.waitTicks(8);
        shot(context, "wv_studio_presets");
        boolean ok = context.computeOnClient(client -> {
            var halo = ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.HALO;
            ru.winlaunch.visuals.cosmetic.studio.StudioConfig.part(halo).size = 1.4f;
            ru.winlaunch.visuals.cosmetic.studio.StudioConfig.savePreset(1);
            String text = ru.winlaunch.visuals.cosmetic.studio.StudioConfig.export();
            ru.winlaunch.visuals.cosmetic.studio.StudioConfig.resetAll();
            boolean reset = ru.winlaunch.visuals.cosmetic.studio.StudioConfig.part(halo).size == 1f;
            boolean imported = ru.winlaunch.visuals.cosmetic.studio.StudioConfig.importText(text)
                && ru.winlaunch.visuals.cosmetic.studio.StudioConfig.part(halo).size == 1.4f;
            boolean rejected = !ru.winlaunch.visuals.cosmetic.studio.StudioConfig.importText("{oops");
            ru.winlaunch.visuals.cosmetic.studio.StudioConfig.flush();
            ru.winlaunch.visuals.cosmetic.studio.StudioConfig.load();
            boolean kept = ru.winlaunch.visuals.cosmetic.studio.StudioConfig.hasPreset(1);
            try {
                Files.writeString(ru.winlaunch.visuals.cosmetic.studio.StudioConfig.file(), "{broken");
            } catch (IOException e) {
                return false;
            }
            ru.winlaunch.visuals.cosmetic.studio.StudioConfig.load();
            boolean survived = ru.winlaunch.visuals.cosmetic.studio.StudioConfig.part(halo).size == 1f;
            return reset && imported && rejected && kept && survived;
        });
        check("studio-save-export-import-broken", ok);
        context.runOnClient(client -> {
            for (var e : ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.values()) {
                ru.winlaunch.visuals.cosmetic.studio.StudioConfig.wear(e, false);
            }
            client.setScreen(null);
        });
        context.waitTicks(5);
    }

    private static void studio(ClientGameTestContext context, String name,
                               ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element element, int variant,
                               int edge, int mode, float turn) {
        context.runOnClient(client -> {
            for (var e : ru.winlaunch.visuals.cosmetic.studio.StudioConfig.Element.values()) {
                ru.winlaunch.visuals.cosmetic.studio.StudioConfig.wear(e, e == element);
            }
            var part = ru.winlaunch.visuals.cosmetic.studio.StudioConfig.part(element);
            part.variant = variant;
            part.edge = edge == 1;
            ((ru.winlaunch.visuals.gui.CosmeticStudioScreen) client.screen).showTab(element.ordinal(), mode, turn);
        });
        context.waitTicks(8);
        shot(context, "wv_studio_" + name);
    }

    /** The cosmetic update: capes, hats, glasses, auras and the silhouette glow, from the front and from behind. */
    private static void checkCosmeticUpdate(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("gamemode creative @p");
        for (String slot : new String[] {"armor.head", "armor.chest", "armor.legs", "armor.feet"}) {
            world.getServer().runCommand("item replace entity @p " + slot + " with minecraft:air");
        }
        world.getServer().runCommand("tp @p ~ ~ ~ 20 12");
        context.runOnClient(client -> {
            client.getToastManager().clear();
            client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        });
        context.waitTicks(20);
        long before = ru.winlaunch.visuals.cosmetic.CosmeticsLayer.drawn();
        cfg.cosmeticCape = true;
        cfg.capeDesign = VisualsConfig.CapeDesign.WINVISUALS;
        context.waitTicks(10);
        check("cosmetic-layer-drawn", ru.winlaunch.visuals.cosmetic.CosmeticsLayer.drawn() > before);
        shot(context, "wv_cos4_cape_back");
        cfg.capeDesign = VisualsConfig.CapeDesign.COLOR;
        context.waitTicks(5);
        shot(context, "wv_cos4_cape_color");
        // The cape over armour, seen straight from behind: armour must not paint over it.
        world.getServer().runCommand("item replace entity @p armor.chest with minecraft:netherite_chestplate");
        world.getServer().runCommand("item replace entity @p armor.legs with minecraft:netherite_leggings");
        cfg.capeDesign = VisualsConfig.CapeDesign.WINVISUALS;
        world.getServer().runCommand("tp @p ~ ~ ~ 0 12");
        context.waitTicks(10);
        context.runOnClient(client -> {
            client.player.yBodyRot = client.player.getYRot();
            client.player.yBodyRotO = client.player.getYRot();
        });
        context.waitTicks(3);
        shot(context, "wv_cos4_cape_armor");
        world.getServer().runCommand("item replace entity @p armor.chest with minecraft:air");
        world.getServer().runCommand("item replace entity @p armor.legs with minecraft:air");
        world.getServer().runCommand("tp @p ~ ~ ~ 20 12");
        context.waitTicks(5);
        cfg.cosmeticCape = false;

        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(10);
        cfg.cosmeticHat = true;
        for (VisualsConfig.HatStyle style : VisualsConfig.HatStyle.values()) {
            cfg.hatStyle = style;
            context.waitTicks(8);
            shot(context, "wv_cos4_hat_" + style.name().toLowerCase());
        }
        cfg.cosmeticHat = false;
        for (VisualsConfig.GlassesStyle style : VisualsConfig.GlassesStyle.values()) {
            if (style == VisualsConfig.GlassesStyle.OFF) continue;
            cfg.glasses = style;
            context.waitTicks(8);
            shot(context, "wv_cos4_glasses_" + style.name().toLowerCase());
        }
        cfg.glasses = VisualsConfig.GlassesStyle.OFF;
        cfg.cosmeticAura = true;
        for (VisualsConfig.AuraStyle style : VisualsConfig.AuraStyle.values()) {
            cfg.auraStyle = style;
            context.waitTicks(8);
            shot(context, "wv_cos4_aura_" + style.name().toLowerCase());
        }
        cfg.cosmeticAura = false;
        cfg.cosmeticGlow = true;
        context.waitTicks(8);
        shot(context, "wv_cos4_glow");
        // Everything at once must still draw without errors.
        cfg.cosmeticHat = true;
        cfg.hatStyle = VisualsConfig.HatStyle.SANTA;
        cfg.glasses = VisualsConfig.GlassesStyle.PIXEL;
        cfg.cosmeticCape = true;
        cfg.cosmeticAura = true;
        cfg.auraStyle = VisualsConfig.AuraStyle.HELIX;
        context.waitTicks(8);
        shot(context, "wv_cos4_all_front");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        context.waitTicks(8);
        shot(context, "wv_cos4_all_back");
        cfg.cosmeticHat = false;
        cfg.glasses = VisualsConfig.GlassesStyle.OFF;
        cfg.cosmeticCape = false;
        cfg.cosmeticAura = false;
        cfg.cosmeticGlow = false;
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    /** A kill must play the effect picked in the menu, not another one. */
    private static void checkKillSelection(ClientGameTestContext context, VisualsConfig cfg) {
        cfg.killRandom = false;
        for (VisualsConfig.KillMode mode : VisualsConfig.KillMode.values()) {
            context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.clear());
            cfg.killEdit = mode;
            context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.start(client.level, client.player));
            check("kill-selected-" + mode, context.computeOnClient(client ->
                ru.winlaunch.visuals.KillEffects.lastMode() == mode));
        }
        context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.clear());
        cfg.killEdit = VisualsConfig.KillMode.EXPLOSION;
    }

    /** Every stretch ratio must scale the world projection horizontally and leave it alone vertically. */
    private static void checkStretch(ClientGameTestContext context, VisualsConfig cfg) {
        float[] normal = context.computeOnClient(client -> {
            var m = client.gameRenderer.getProjectionMatrix(70f);
            return new float[] {m.m00(), m.m11(), (float) client.getWindow().getWidth() / client.getWindow().getHeight()};
        });
        shot(context, "wv_stretch_off");
        for (VisualsConfig.Stretch s : VisualsConfig.Stretch.values()) {
            cfg.stretch = s;
            float[] now = context.computeOnClient(client -> {
                var m = client.gameRenderer.getProjectionMatrix(70f);
                return new float[] {m.m00(), m.m11()};
            });
            float expected = s == VisualsConfig.Stretch.OFF ? 1f : Math.max(1f, normal[2] / s.ratio);
            check("stretch-" + s, Math.abs(now[0] / normal[0] - expected) < 0.001f && now[1] == normal[1]);
        }
        cfg.stretch = VisualsConfig.Stretch.R4_3;
        context.waitTicks(5);
        shot(context, "wv_stretch_43");
        cfg.stretch = VisualsConfig.Stretch.OFF;
    }

    /** Each trail type alone must create particles. */
    private static boolean isRibbon(VisualsConfig.TrailType t) {
        return t == VisualsConfig.TrailType.RIBBON || t == VisualsConfig.TrailType.DOUBLE_SPIRAL
            || t == VisualsConfig.TrailType.TAIL || t == VisualsConfig.TrailType.DASH;
    }

    /** Ribbon trails: run the player along a curve, every ribbon type must be drawn and is photographed. */
    private static void checkRibbons(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        cfg.trails = true;
        cfg.trailSize = 1.3f;
        cfg.trailLength = 1.4f;
        world.getServer().runCommand("time set noon");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        for (VisualsConfig.TrailType type : VisualsConfig.TrailType.values()) {
            if (!isRibbon(type)) continue;
            for (VisualsConfig.TrailType other : VisualsConfig.TrailType.values()) {
                cfg.trailTypes.put(other.name(), other == type);
            }
            world.getServer().runCommand("tp @p 0 -60 0 0 0");
            context.waitTicks(3);
            ru.winlaunch.visuals.RibbonTrails.clear();
            long before = ru.winlaunch.visuals.RibbonTrails.frames();
            for (int i = 0; i < 34; i++) {
                world.getServer().runCommand("execute as @p at @s run tp @s ~0.3 ~ ~ 0 0");
                context.runOnClient(client -> ru.winlaunch.visuals.TrailEffects.tick(client.level, client.player, 0.3, 0.0));
                context.waitTicks(1);
            }
            shot(context, "wv_ribbon_" + type.name().toLowerCase());
            check("ribbon-" + type, ru.winlaunch.visuals.RibbonTrails.frames() > before);
        }
        for (VisualsConfig.TrailType other : VisualsConfig.TrailType.values()) {
            cfg.trailTypes.put(other.name(), other == VisualsConfig.TrailType.PARTICLE);
        }
        cfg.trailSize = 1.0f;
        cfg.trailLength = 1.0f;
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    private static void checkTrails(ClientGameTestContext context, VisualsConfig cfg) {
        cfg.trails = true;
        cfg.trailDensity = 6;
        for (VisualsConfig.TrailType type : VisualsConfig.TrailType.values()) {
            if (isRibbon(type)) continue;
            for (VisualsConfig.TrailType other : VisualsConfig.TrailType.values()) {
                cfg.trailTypes.put(other.name(), other == type);
            }
            long spawned = ru.winlaunch.visuals.PerfGovernor.spawnedTotal();
            // Some trails only emit on a random share of ticks.
            for (int i = 0; i < 20; i++) {
                context.runOnClient(client -> ru.winlaunch.visuals.TrailEffects.tick(client.level, client.player, 0.3, 0.0));
                context.waitTicks(1);
            }
            check("trail-" + type, ru.winlaunch.visuals.PerfGovernor.spawnedTotal() > spawned);
        }
    }

    /** Info line, module list, notifications and motion blur draw something and are off by default. */
    private static void checkOverlays(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        VisualsConfig fresh = new VisualsConfig();
        check("overlays-off-by-default", !fresh.nametags && !fresh.infoLine && !fresh.moduleList
            && !fresh.notifications && !fresh.motionBlur);
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("tp @p ~ ~ ~ 0 0");
        cfg.showHud = true;
        cfg.infoLine = true;
        cfg.moduleList = true;
        cfg.notifications = true;
        cfg.nightVision = false;
        context.waitTicks(4);
        context.runOnClient(client -> cfg.nightVision = true);
        context.waitTicks(3);
        check("notification-pushed", context.computeOnClient(client -> HudPlus.noteCount() > 0));
        check("module-list-has-entries", context.computeOnClient(client -> !HudPlus.enabledNames().isEmpty()));
        long before = HudPlus.framesDrawn();
        context.waitTicks(4);
        check("overlays-drawn", HudPlus.framesDrawn() > before);
        shot(context, "wv_overlays");
        cfg.motionBlur = true;
        cfg.motionBlurStrength = 0.8f;
        for (int i = 0; i < 12; i++) {
            world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ ~14 ~");
            context.waitTicks(1);
        }
        shot(context, "wv_motionblur");
        check("motion-blur-ran", ru.winlaunch.visuals.MotionBlur.applied() > 0);
        cfg.globalColor = "112233";
        cfg.globalColorOn = true;
        check("global-colour", ru.winlaunch.visuals.Palette.pick(VisualsConfig.ColorSource.NATURAL, "", 0xABCDEF, 0L, 0f) == 0x112233);
        cfg.globalColorOn = false;
        check("global-colour-off", ru.winlaunch.visuals.Palette.pick(VisualsConfig.ColorSource.NATURAL, "", 0xABCDEF, 0L, 0f) == 0xABCDEF);
        check("global-colour-off-by-default", !fresh.globalColorOn);
        check("fog-off-by-default", !fresh.fog);
        cfg.fog = true;
        cfg.fogColor = "B07CFF";
        cfg.fogDistance = 40f;
        cfg.fogSoftness = 0.5f;
        context.waitTicks(6);
        shot(context, "wv_fog");
        check("fog-applied", ru.winlaunch.visuals.FogFx.applied() > 0);
        world.getServer().runCommand("tp @p 0 -60 0 0 -25");
        context.waitTicks(8);
        shot(context, "wv_fog_sky");
        world.getServer().runCommand("tp @p 0 -60 0 0 0");
        check("fog-sky-tint", context.computeOnClient(client -> ru.winlaunch.visuals.FogFx.sky(0xFF78A7FF) == (0xFF000000 | ru.winlaunch.visuals.FogFx.rgb())));
        cfg.fogDistance = 150f;
        cfg.fog = false;
        cfg.motionBlur = false;
        cfg.infoLine = false;
        cfg.moduleList = false;
        cfg.notifications = false;
        cfg.nightVision = false;
    }

    /** Every kill effect runs to its end in front of the player and creates particles. */
    private static void checkKillModes(ClientGameTestContext context, TestSingleplayerContext world, VisualsConfig cfg) {
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("effect clear @p");
        world.getServer().runCommand("tp @p ~ ~ ~ 0 0");
        context.waitTicks(60);
        for (VisualsConfig.KillMode mode : VisualsConfig.KillMode.values()) {
            long spawned = ru.winlaunch.visuals.PerfGovernor.spawnedTotal();
            context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.start(client.level,
                client.player.getX(), client.player.getY(), client.player.getZ() + 6.0, 1.8, mode));
            context.waitTicks(13);
            shot(context, "wv_killmode_" + mode.name().toLowerCase());
            if (mode == VisualsConfig.KillMode.PITBIKE) {
                // The shot itself takes 6 ticks, so this one shows the bike carrying the victim away.
                shot(context, "wv_pitbike_away");
                context.waitTicks(40);
                context.runOnClient(client -> ru.winlaunch.visuals.KillEffects.start(client.level,
                    client.player.getX(), client.player.getY(), client.player.getZ() + 3.2, 1.8, mode));
                context.waitTicks(11);
                world.getServer().runCommand("tp @p ~ ~ ~ 18 12");
                shot(context, "wv_pitbike_close");
                world.getServer().runCommand("tp @p ~ ~ ~ 0 0");
            }
            if (mode == VisualsConfig.KillMode.SHAHED) {
                // The shot itself takes about 6 ticks, so these frames follow the whole sequence.
                context.waitTicks(6);
                shot(context, "wv_shahed_a_impact");
                context.waitTicks(10);
                shot(context, "wv_shahed_b_fireball");
                context.waitTicks(24);
                shot(context, "wv_shahed_c_fire");
                context.waitTicks(40);
                shot(context, "wv_shahed_d_smoke");
                context.waitTicks(70);
                shot(context, "wv_shahed_e_aftermath");
            }
            if (mode == VisualsConfig.KillMode.UFO || mode == VisualsConfig.KillMode.DRAGON) {
                context.waitTicks(4);
                shot(context, "wv_killmode_" + mode.name().toLowerCase() + "_b");
            }
            if (mode.ordinal() >= VisualsConfig.KillMode.SHOCKWAVE.ordinal()) {
                context.waitTicks(16);
                shot(context, "wv_killmode_" + mode.name().toLowerCase() + "_b");
            }
            context.waitTicks(50);
            check("kill-" + mode, ru.winlaunch.visuals.PerfGovernor.spawnedTotal() > spawned
                && ru.winlaunch.visuals.KillEffects.active() == 0);
        }
    }

    /** The particle limit of the menu is a hard cap. */
    private static void checkLimit(ClientGameTestContext context, VisualsConfig cfg) {
        context.waitTicks(60);
        cfg.maxParticles = 40;
        context.runOnClient(client -> {
            for (int i = 0; i < 20; i++) {
                ru.winlaunch.visuals.HitEffects.preview(client.level, client.player.getX(), client.player.getY(),
                    client.player.getZ() + 4.0);
            }
        });
        int alive = context.computeOnClient(client -> ru.winlaunch.visuals.PerfGovernor.particles());
        check("particle-limit(alive=" + alive + ")", alive <= 40);
        cfg.maxParticles = 300;
    }

    /** The main menu of the game: the still wallpaper is drawn. */
    private static void checkTitle(ClientGameTestContext context) {
        context.waitTicks(60);
        check("title-screen-is-open", context.computeOnClient(client ->
            client.screen instanceof net.minecraft.client.gui.screens.TitleScreen));
        check("wallpaper-default-still", ru.winlaunch.visuals.TitleWallpaper.index() == 0);
        long drawn = ru.winlaunch.visuals.TitleWallpaper.drawn();
        context.waitTicks(10);
        check("wallpaper-drawn", ru.winlaunch.visuals.TitleWallpaper.drawn() > drawn);
        shot(context, "wv_title_0");
        check("wallpaper-only-one", ru.winlaunch.visuals.TitleWallpaper.COUNT == 1);
    }

    /** A real tap on a title button (button >= 0) or on a preview of the wallpaper menu (preview >= 0). */
    private static void tap(ClientGameTestContext context, int button, int preview) {
        double[] p = context.computeOnClient(client -> {
            int[] a = button >= 0
                ? ru.winlaunch.visuals.TitleWallpaper.area(client.screen.width, client.screen.height, button)
                : new int[] {0, 0, 1, 1};
            double k = client.getWindow().getGuiScale();
            return new double[] {(a[0] + a[2] / 2.0) * k, (a[1] + a[3] / 2.0) * k};
        });
        context.getInput().setCursorPos(p[0], p[1]);
        context.waitTicks(2);
        context.getInput().holdMouse(0);
        context.waitTicks(2);
        context.getInput().releaseMouse(0);
        context.waitTicks(10);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        // Software rendering on a CI runner is slow, so keep chunk generation and drawing minimal.
        context.runOnClient(client -> {
            client.options.menuBackgroundBlurriness().set(0);   // the blur post-pass takes seconds per frame on software GL
            client.options.renderDistance().set(2);
            client.options.simulationDistance().set(5);
            client.options.framerateLimit().set(10);   // keep the CPU free for the server while it generates the world
        });
        checkTitle(context);
        try (TestSingleplayerContext world = context.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(ui -> {
                // A flat world is far cheaper to generate on a slow CI runner.
                for (var entry : ui.getNormalPresetList()) {
                    if (entry.preset() != null && entry.preset().is(WorldPresets.FLAT)) {
                        ui.setWorldType(entry);
                        break;
                    }
                }
                ui.setGenerateStructures(false);
            })
            .create()) {
            context.runOnClient(client -> {
                client.options.renderDistance().set(3);
                client.options.framerateLimit().set(30);
            });
            // A mob must not kill the test player in the middle of the night screenshots.
            world.getServer().runCommand("difficulty peaceful");
            world.getServer().runCommand("gamemode creative @p");
            world.getServer().runCommand("time set midnight");
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("tp @p ~ ~ ~ 20 -38");
            world.getClientWorld().waitForChunksRender();
            context.waitTicks(40);

            VisualsConfig cfg = VisualsConfig.get();
            cfg.enabled = true;
            // CI renders in software, so the adaptive control would only degrade the screenshots.
            cfg.perfMode = VisualsConfig.PerfMode.OFF;
            cfg.auroraSky = true;
            cfg.skyStars = true;
            cfg.skyNebula = true;
            context.waitTicks(10);
            shot(context, "wv_sky_a");
            world.getServer().runCommand("tp @p ~ ~ ~ 200 -60");
            context.waitTicks(10);
            shot(context, "wv_sky_b");
            world.getServer().runCommand("tp @p ~ ~ ~ 20 -12");
            context.waitTicks(10);
            shot(context, "wv_sky_horizon");

            // Every sky preset, looked at from a direction where its main feature is in view.
            for (VisualsConfig.SkyPreset preset : VisualsConfig.SkyPreset.values()) {
                cfg.skyPreset = preset;
                String view = switch (preset) {
                    case BLOOD, FULLMOON, ECLIPSE -> "212 -30";
                    case BLACKHOLE -> "209 -22";
                    case ANCIENT -> "148 -19";
                    default -> "20 -40";
                };
                world.getServer().runCommand("tp @p ~ ~ ~ " + view);
                context.waitTicks(8);
                shot(context, "wv_skyp_" + preset.name().toLowerCase());
            }
            cfg.skyPreset = VisualsConfig.SkyPreset.COSMIC;
            world.getServer().runCommand("tp @p ~ ~ ~ 20 -12");
            context.waitTicks(4);

            // Freelook: the camera turns half way round while the player keeps looking where it looked.
            context.runOnClient(client -> {
                cfg.freeLook = true;
                cfg.freeLookThird = true;
                ru.winlaunch.visuals.FreeLook.testHold = true;
            });
            context.waitTicks(4);
            context.runOnClient(client -> ru.winlaunch.visuals.FreeLook.turn(1000, 100));
            context.waitTicks(8);
            shot(context, "wv_freelook_on");
            context.runOnClient(client -> {
                float playerYaw = client.player.getYRot();
                float camYaw = ru.winlaunch.visuals.FreeLook.yaw();
                if (Math.abs(net.minecraft.util.Mth.wrapDegrees(camYaw - playerYaw)) < 20f) {
                    throw new AssertionError("freelook did not turn the camera away from the player");
                }
                ru.winlaunch.visuals.FreeLook.testHold = false;
            });
            context.waitTicks(6);
            shot(context, "wv_freelook_off");

            // Right Shift must open the menu.
            context.getInput().pressKey(WinVisuals.openKey());
            context.waitTicks(10);
            boolean opened = context.computeOnClient(client -> client.screen instanceof WinVisualsScreen);
            System.out.println("WVTEST right-shift-opens-menu=" + opened);
            if (!opened) {
                throw new AssertionError("Right Shift did not open the Win Visuals menu");
            }
            context.waitTicks(30);
            shot(context, "wv_gui_0");
            checkGui(context, cfg);
            context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)));
            context.waitTicks(5);
            check("pause-menu-has-button", context.computeOnClient(client ->
                net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(client.screen).stream()
                    .anyMatch(b -> b.getMessage().getString().equals("WinVisuals"))));
            shot(context, "wv_pause");

            context.runOnClient(client -> client.setScreen(null));
            cfg.auroraSky = false;
            cfg.skyNebula = false;
            cfg.skyStars = false;
            context.waitTicks(5);
            shot(context, "wv_sky_effects_off");

            // Own particles: spawn every effect on the player and screenshot it from behind.
            cfg.color = "FF8FB8";
            world.getServer().runCommand("tp @p ~ ~ ~ 20 20");
            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            context.waitTicks(10);
            context.runOnClient(client -> {
                ru.winlaunch.visuals.Effects.landing(client.level, client.player);
                ru.winlaunch.visuals.HitEffects.hit(client.level, client.player, false);
                ru.winlaunch.visuals.TrailEffects.tick(client.level, client.player, 1.5, 0.0);
            });
            context.waitTicks(4);
            shot(context, "wv_particles");

            // Landing marks under the player, one screenshot per style, from above and behind.
            world.getServer().runCommand("tp @p ~ ~ ~ 0 55");
            context.waitTicks(6);
            for (VisualsConfig.LandingStyle style : VisualsConfig.LandingStyle.values()) {
                if (style == VisualsConfig.LandingStyle.CLASSIC) continue;
                cfg.landingStyle = style;
                context.runOnClient(client -> {
                    ru.winlaunch.visuals.LandingDecals.clear();
                    ru.winlaunch.visuals.Effects.landing(client.level, client.player);
                });
                context.waitTicks(9);
                check("landing-" + style, ru.winlaunch.visuals.LandingDecals.active() > 0 && ru.winlaunch.visuals.LandingDecals.frames() > 0);
                shot(context, "wv_land_" + style.name().toLowerCase());
            }
            cfg.landingStyle = VisualsConfig.LandingStyle.CLASSIC;
            context.runOnClient(client -> ru.winlaunch.visuals.LandingDecals.clear());

            // The same marks where a jump starts.
            check("jump-style-default", new VisualsConfig().jumpStyle == VisualsConfig.LandingStyle.CLASSIC);
            for (VisualsConfig.LandingStyle style : VisualsConfig.LandingStyle.values()) {
                if (style == VisualsConfig.LandingStyle.CLASSIC) continue;
                cfg.jumpStyle = style;
                context.runOnClient(client -> {
                    ru.winlaunch.visuals.LandingDecals.clear();
                    ru.winlaunch.visuals.Effects.jump(client.level, client.player);
                });
                context.waitTicks(9);
                check("jump-" + style, ru.winlaunch.visuals.LandingDecals.active() > 0);
            }
            cfg.jumpStyle = VisualsConfig.LandingStyle.CLASSIC;
            context.runOnClient(client -> ru.winlaunch.visuals.LandingDecals.clear());

            // Dropped items: vanilla first, then lying flat.
            check("item-physics-default-off", !new VisualsConfig().itemPhysics);
            String[] drops = {"diamond_sword", "golden_apple", "ender_pearl", "totem_of_undying", "cobblestone", "diamond"};
            for (int i = 0; i < drops.length; i++) {
                world.getServer().runCommand("execute as @p at @s run summon minecraft:item ~" + (i % 3 - 1) * 0.8
                    + " ~0.5 ~" + (1.6 + (i / 3) * 0.8) + " {Tags:[\"wvdrop\"],PickupDelay:32767,Item:{id:\"minecraft:" + drops[i] + "\",count:1}}");
            }
            context.waitTicks(30);
            shot(context, "wv_items_vanilla");
            cfg.itemPhysics = true;
            context.waitTicks(10);
            check("item-physics-drawn", ru.winlaunch.visuals.ItemPhysics.drawn() > 0);
            shot(context, "wv_items_flat");
            cfg.itemPhysics = false;
            world.getServer().runCommand("kill @e[tag=wvdrop]");
            cfg.hitSound = VisualsConfig.HitSound.PING;
            context.runOnClient(client -> ru.winlaunch.visuals.HitSounds.play(client.level, client.player));
            check("hit-ping-registered", context.computeOnClient(client -> client.getSoundManager()
                .getSoundEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("winvisuals", "hit_ping")) != null));
            cfg.hitSound = VisualsConfig.HitSound.OFF;

            // Cosmetics: from behind and from the front, first the reference look, then the halo.
            world.getServer().runCommand("difficulty peaceful");
            world.getServer().runCommand("time set 12800");
            world.getServer().runCommand("tp @p ~ ~ ~ 20 12");
            cfg.cosmeticHat = true;
            cfg.cosmeticWings = true;
            context.waitTicks(80);
            shot(context, "wv_cosmetic_back");
            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            context.waitTicks(10);
            shot(context, "wv_cosmetic_front");
            cfg.cosmeticHat = false;
            cfg.cosmeticHalo = true;
            context.waitTicks(10);
            shot(context, "wv_cosmetic_halo");

            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
            cfg.cosmeticHalo = false;
            cfg.cosmeticWings = false;
            checkCombat(context, world, cfg);
            checkHands(context, world, cfg);
            checkCharacter(context, cfg);
            checkHuds(context, world, cfg);
            checkMenuExtras(context, cfg);
            checkNewVisuals(context, world, cfg);
            checkCosmeticUpdate(context, world, cfg);
            checkStudio(context, world, cfg);
            checkKillSelection(context, cfg);
            checkStretch(context, cfg);
            checkTrails(context, cfg);
            checkRibbons(context, world, cfg);
            checkOverlays(context, world, cfg);
            checkKillModes(context, world, cfg);
            checkLimit(context, cfg);
            System.out.println("WVTEST done");
        }
    }
}
