package ru.winlaunch.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import ru.winlaunch.visuals.cosmetic.CosmeticsLayer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import ru.winlaunch.visuals.gui.WinVisualsScreen;
import ru.winlaunch.visuals.gui.WaypointScreen;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class WinVisuals implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("winvisuals");

    private static KeyMapping openKey;
    private static KeyMapping nightKey;
    private static KeyMapping freeLookKey;
    private static KeyMapping waypointAddKey;
    private static KeyMapping waypointListKey;
    private static KeyMapping friendsKey;

    public static KeyMapping friendsKey() {
        return friendsKey;
    }

    public static KeyMapping freeLookKey() {
        return freeLookKey;
    }

    public static KeyMapping openKey() {
        return openKey;
    }

    /** Previous-tick state per player, used to detect jumps and landings. */
    private static final class State {
        boolean wasOnGround = true;
        double prevDy = 0;
        double prevX, prevZ;
        boolean hasPos = false;
    }

    private final Map<UUID, State> states = new HashMap<>();

    private ClientLevel particleLevel;

    @Override
    public void onInitializeClient() {
        VisualsConfig.get();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("winvisuals", "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        nightKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.nightvision", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, category));
        freeLookKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.freelook", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, category));
        waypointAddKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.waypoint_add", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
        waypointListKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.waypoint_list", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, category));
        friendsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.friends", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        SpearSwap.init(KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.spearswap", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, category)));
        TitleWallpaper.init();
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        Friends.registerCommands();
        FriendTracker.init();

        // Touch screens have no Right Shift: the pause menu gets a button that opens the same screen.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
                Screens.getButtons(screen).add(Button.builder(Component.literal("WinVisuals"),
                    b -> client.setScreen(new WinVisualsScreen())).bounds(6, 6, 90, 20).build());
                Screens.getButtons(screen).add(Button.builder(Component.literal("Вейпоинты"),
                    b -> client.setScreen(new WaypointScreen())).bounds(6, 30, 90, 20).build());
                Screens.getButtons(screen).add(Button.builder(Component.literal("Друзья"),
                    b -> client.setScreen(new ru.winlaunch.visuals.gui.FriendScreen())).bounds(6, 54, 90, 20).build());
            }
        });

        // Frame counter for the adaptive quality control, plus the optional FPS label.
        HudRenderCallback.EVENT.register((gui, tickDelta) -> {
            PerfGovernor.frame();
            Minecraft client = Minecraft.getInstance();
            VisualsConfig cfg = VisualsConfig.get();
            if (cfg.enabled && cfg.showIsland && client.player != null && client.screen == null) {
                Island.render(gui, client);
            }
            if (!cfg.enabled || !cfg.showFps || client.player == null || client.screen != null) return;
            String label = "FPS " + Math.round(PerfGovernor.fps()) + "  Q" + (PerfGovernor.MAX_LEVEL - PerfGovernor.level());
            gui.drawString(client.font, label, 8, cfg.showIsland ? 28 : (cfg.showHud ? 30 : 8), 0xFFE8ECF6, true);
        });

        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) {
                helper.register(new CosmeticsLayer(avatar));
                helper.register(new ru.winlaunch.visuals.christmas.XmasCosmetics(avatar));
            }
        });

        HudRenderCallback.EVENT.register((gui, tickDelta) -> {
            Minecraft client = Minecraft.getInstance();
            VisualsConfig cfg = VisualsConfig.get();
            if (!cfg.enabled || !cfg.showHud || client.player == null || client.screen != null) return;
            int accent = 0xFF000000 | Palette.rgb(client.level == null ? 0L : client.level.getGameTime(), 0f);
            gui.fill(8, 8, 112, 26, 0xB20B0E18);
            gui.fill(8, 8, 10, 26, accent);
            gui.drawString(client.font, "WIN VISUALS", 16, 14, 0xFFE8ECF6, false);
        });

        HudRenderCallback.EVENT.register((gui, tickDelta) -> {
            Minecraft client = Minecraft.getInstance();
            VisualsConfig cfg = VisualsConfig.get();
            if (!cfg.enabled || client.player == null || client.screen != null) return;
            CombatTracker.renderHud(gui, client, cfg);
            Waypoints.renderHud(gui, client, cfg, tickDelta.getGameTimeDeltaPartialTick(true));
            Huds.render(gui, client, cfg);
            FriendHud.render(gui, client, cfg, tickDelta.getGameTimeDeltaPartialTick(true));
            HudPlus.render(gui, client, cfg);
            ru.winlaunch.visuals.christmas.XmasFx.hud(gui, client);
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            VisualsConfig cfg = VisualsConfig.get();
            Minecraft mc = Minecraft.getInstance();
            if (cfg.enabled && world.isClientSide() && player == mc.player && world instanceof ClientLevel level) {
                if (cfg.hitEffects && !(cfg.friendsQuiet && Friends.is(entity))) {
                    boolean crit = entity instanceof net.minecraft.world.entity.LivingEntity
                        && player.getAttackStrengthScale(0.5f) > 0.9f && player.fallDistance > 0 && !player.onGround() && !player.onClimbable() && !player.isInWater()
                        && !player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) && !player.isPassenger()
                        && !player.isSprinting();
                    HitEffects.hit(level, entity, crit);
                }
                CombatTracker.onAttack(level, entity);
                if (entity instanceof net.minecraft.world.entity.LivingEntity) HitSounds.play(level, entity);
                if (entity instanceof net.minecraft.world.entity.LivingEntity) Huds.countHit();
            }
            return InteractionResult.PASS;
        });
    }

    private void onTick(Minecraft mc) {
        HudPlus.tick();
        while (openKey.consumeClick()) {
            if (mc.screen == null && mc.player != null) {
                mc.setScreen(new WinVisualsScreen());
            }
        }

        while (nightKey.consumeClick()) {
            if (mc.screen == null && mc.player != null) {
                VisualsConfig c = VisualsConfig.get();
                c.nightVision = !c.nightVision;
                c.save();
            }
        }

        while (waypointListKey.consumeClick()) {
            if (mc.screen == null && mc.player != null) mc.setScreen(new WaypointScreen());
        }
        while (friendsKey.consumeClick()) {
            if (mc.screen == null && mc.player != null) mc.setScreen(new ru.winlaunch.visuals.gui.FriendScreen());
        }
        FriendTracker.tick(mc);
        while (waypointAddKey.consumeClick()) {
            if (mc.screen == null && mc.player != null) {
                Waypoints.Waypoint w = Waypoints.addHere(mc, null);
                if (w != null) {
                    mc.player.displayClientMessage(Component.literal("Вейпоинт «" + w.name + "» добавлен"), true);
                    if (VisualsConfig.get().wpScreenshot) Waypoints.requestShot(w, null);
                }
            }
        }

        Waypoints.tickShot(mc);
        FreeLook.tick(mc, VisualsConfig.get(), freeLookKey);

        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            FreeLook.reset();
            states.clear();
            CombatTracker.clear();
            KillEffects.clear();
            TotemEffects.clear();
            PerfGovernor.reset();
            Huds.reset();
            return;
        }
        if (level != particleLevel) {
            particleLevel = level;
            PerfGovernor.clearParticles();
            states.clear();
            CombatTracker.clear();
        }
        VisualsConfig cfg = VisualsConfig.get();
        GameTuner.tickOnce(mc, cfg);
        NightVision.tick(mc, cfg);
        if (!cfg.enabled || mc.isPaused()) return;

        Huds.tick(mc.player, level.getGameTime());
        CombatTracker.tick(mc, level, cfg);
        KillEffects.tick(level);
        TotemEffects.tick(level);
        ru.winlaunch.visuals.christmas.XmasFx.tick(level, mc);

        for (Player p : level.players()) {
            if (p != mc.player && !cfg.showOthers) continue;
            tickPlayer(level, p, cfg);
        }
        // Drop state of players that left the world.
        states.keySet().removeIf(id -> level.getPlayerByUUID(id) == null);
    }

    private void tickPlayer(ClientLevel level, Player p, VisualsConfig cfg) {
        State s = states.computeIfAbsent(p.getUUID(), k -> new State());

        double dx = s.hasPos ? p.getX() - s.prevX : 0;
        double dz = s.hasPos ? p.getZ() - s.prevZ : 0;
        s.prevX = p.getX();
        s.prevZ = p.getZ();
        s.hasPos = true;

        boolean onGround = p.onGround();
        double dy = p.getDeltaMovement().y;

        if (cfg.jumpEffects && s.wasOnGround && !onGround && dy > 0.1 && !p.isInWater() && !p.isFallFlying()) {
            Effects.jump(level, p);
        }
        if (cfg.landingEffects && !s.wasOnGround && onGround && s.prevDy < -0.55) {
            Effects.landing(level, p);
        }

        if (cfg.trails && !p.isSpectator() && !p.isInvisible()) {
            boolean moving = dx * dx + dz * dz > 0.0004;
            boolean elytra = cfg.trailElytra && p.isFallFlying();
            boolean sprintOk = !cfg.trailOnlySprint || p.isSprinting() || elytra;
            if ((moving && sprintOk) || elytra) {
                TrailEffects.tick(level, p, dx, dz);
            }
        }

        s.wasOnGround = onGround;
        s.prevDy = dy;
    }
}
