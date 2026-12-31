package ru.winlaunch.visuals;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/** An extra sound on your own hits, heard only by you. */
public final class HitSounds {
    private HitSounds() {}

    private static final SoundEvent MACE_SOUND =
        SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("winvisuals", "mace_hit"));

    /** Our own short bright ping, made from sine partials. */
    private static final SoundEvent PING_SOUND =
        SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("winvisuals", "hit_ping"));

    public static void play(ClientLevel level, Entity at) {
        VisualsConfig cfg = VisualsConfig.get();
        SoundEvent sound = switch (cfg.hitSound) {
            case DING -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case POP -> SoundEvents.ITEM_PICKUP;
            case CRIT -> SoundEvents.PLAYER_ATTACK_CRIT;
            case CHIME -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case ARROW -> SoundEvents.ARROW_HIT_PLAYER;
            case PING -> PING_SOUND;
            case MACE -> MACE_SOUND;
            case OFF -> null;
        };
        if (sound == null) return;
        level.playLocalSound(at.getX(), at.getY() + 1, at.getZ(), sound, SoundSource.PLAYERS, cfg.hitVolume, sound == PING_SOUND || sound == MACE_SOUND ? 1.0f : 1.2f, false);
    }
}
