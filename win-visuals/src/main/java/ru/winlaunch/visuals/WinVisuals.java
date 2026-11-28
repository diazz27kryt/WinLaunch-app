package ru.winlaunch.visuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.winlaunch.visuals.gui.WinVisualsScreen;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class WinVisuals implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("winvisuals");

    private static KeyMapping openKey;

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

    private static final class HitTrack {
        final Entity entity;
        final long hitTick;

        HitTrack(Entity entity, long hitTick) {
            this.entity = entity;
            this.hitTick = hitTick;
        }
    }

    private static final class TargetTrack {
        final Entity entity;
        final VisualsConfig.TargetMode mode;
        final long startTick;
        final long endTick;

        TargetTrack(Entity entity, VisualsConfig.TargetMode mode, long startTick, long endTick) {
            this.entity = entity;
            this.mode = mode;
            this.startTick = startTick;
            this.endTick = endTick;
        }
    }

    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, HitTrack> recentHits = new HashMap<>();
    private final Map<UUID, TargetTrack> targetMarks = new HashMap<>();

    @Override
    public void onInitializeClient() {
        VisualsConfig.get();

        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.winvisuals.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "key.categories.winvisuals"));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            VisualsConfig cfg = VisualsConfig.get();
            Minecraft mc = Minecraft.getInstance();
            if (cfg.enabled && world.isClientSide && player == mc.player && world instanceof ClientLevel level) {
                Effects.hit(level, entity);
                Effects.targetMark(level, entity, cfg.targetMode);
                if (cfg.killEffects) {
                    recentHits.put(entity.getUUID(), new HitTrack(entity, level.getGameTime()));
                }
                if (cfg.targetEffects) {
                    long start = level.getGameTime();
                    long end = start + Math.round(cfg.targetSeconds * 20f);
                    targetMarks.put(entity.getUUID(), new TargetTrack(entity, cfg.targetMode, start, end));
                }
            }
            return InteractionResult.PASS;
        });
    }

    private void onTick(Minecraft mc) {
        while (openKey.consumeClick()) {
            if (mc.screen == null && mc.player != null) {
                mc.setScreen(new WinVisualsScreen());
            }
        }

        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            states.clear();
            recentHits.clear();
            targetMarks.clear();
            return;
        }
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled || mc.isPaused()) return;

        for (Player p : level.players()) {
            if (p != mc.player && !cfg.showOthers) continue;
            tickPlayer(level, p, cfg);
        }
        // Drop state of players that left the world.
        states.keySet().removeIf(id -> level.getPlayerByUUID(id) == null);

        processHits(level, cfg);
        processTargetMarks(level, cfg);
    }

    private void processHits(ClientLevel level, VisualsConfig cfg) {
        long now = level.getGameTime();
        Iterator<Map.Entry<UUID, HitTrack>> it = recentHits.entrySet().iterator();
        while (it.hasNext()) {
            HitTrack track = it.next().getValue();
            boolean dying = track.entity instanceof LivingEntity living && living.isDeadOrDying();
            if (cfg.killEffects && dying) {
                Effects.kill(level, track.entity);
                it.remove();
                continue;
            }
            if (now - track.hitTick > 40 || track.entity.isRemoved()) {
                it.remove();
            }
        }
    }

    private void processTargetMarks(ClientLevel level, VisualsConfig cfg) {
        if (!cfg.targetEffects) {
            targetMarks.clear();
            return;
        }
        long now = level.getGameTime();
        Iterator<TargetTrack> it = targetMarks.values().iterator();
        while (it.hasNext()) {
            TargetTrack track = it.next();
            if (track.entity.isRemoved() || now > track.endTick) {
                it.remove();
                continue;
            }
            int age = (int) Math.max(0, now - track.startTick);
            int maxAge = (int) Math.max(1, track.endTick - track.startTick);
            Effects.targetTick(level, track.entity, track.mode, age, maxAge);
        }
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
                Effects.trail(level, p, dx, dz);
            }
        }

        s.wasOnGround = onGround;
        s.prevDy = dy;
    }
}
