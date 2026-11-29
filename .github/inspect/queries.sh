#!/usr/bin/env bash
S=$1
F=$2
f() { find "$S" -path "*$1" | head -n 1; }
echo "=== SoundEvents candidates"
SE=$(f net/minecraft/sounds/SoundEvents.java)
grep -nE '(EXPERIENCE_ORB_PICKUP|AMETHYST_BLOCK_CHIME|PLAYER_ATTACK_CRIT|ARROW_HIT_PLAYER|BUBBLE_COLUMN_BUBBLE_POP|FIREWORK_ROCKET_TWINKLE|NOTE_BLOCK_BELL|NOTE_BLOCK_CHIME|NOTE_BLOCK_PLING|NOTE_BLOCK_HAT|ANVIL_LAND|ANVIL_FALL|ENDER_DRAGON_GROWL|ENDER_DRAGON_FLAP|BEACON_ACTIVATE|BEACON_AMBIENT|TOTEM_USE|LIGHTNING_BOLT_THUNDER|GLASS_BREAK|TRIDENT_THUNDER|UI_BUTTON_CLICK|BELL_BLOCK|CHAIN_HIT|ENDER_EYE_DEATH|WARDEN_SONIC|BREEZE_WIND_CHARGE_BURST|ENDER_DRAGON_SHOOT|ILLUSIONER_CAST|EVOKER_CAST_SPELL|CROSSBOW_HIT|ARROW_HIT|PLAYER_LEVELUP|AMETHYST_CLUSTER_BREAK|ALLAY_ITEM_GIVEN|ZOMBIE_VILLAGER_CURE|SHIELD_BLOCK|IRON_GOLEM_ATTACK|SLIME_SQUISH|SNOWBALL|ELDER_GUARDIAN_CURSE|VAULT_ACTIVATE|TRIAL_SPAWNER_SPAWN_MOB|MACE_SMASH_AIR|MACE_SMASH_GROUND)\b' "$SE" | head -80
echo "=== ClientboundEntityEventPacket"
cat "$(f net/minecraft/network/protocol/game/ClientboundEntityEventPacket.java)" | grep -nE 'public|class'
echo "=== ClientPacketListener handleEntityEvent"
CPL=$(f net/minecraft/client/multiplayer/ClientPacketListener.java)
grep -n 'handleEntityEvent' "$CPL"
n=$(grep -n 'public void handleEntityEvent' "$CPL" | head -1 | cut -d: -f1); sed -n "${n},$((n+30))p" "$CPL"
echo "=== Gui crosshair"
GUI=$(f net/minecraft/client/gui/Gui.java)
grep -n 'rosshair' "$GUI" | head
echo "=== Fabric API hud / world render"
for j in $(find "$F" -name '*.jar'); do
  unzip -l "$j" 2>/dev/null | grep -E 'HudElementRegistry|VanillaHudElements|WorldRenderEvents|BlockOutline|HudElement\.class' | sed "s|^|$(basename $j): |"
done | head -30
echo "=== LevelRenderer outline"
LR=$(f net/minecraft/client/renderer/LevelRenderer.java)
grep -nE 'utline|Outline' "$LR" | head -30
ls "$S/net/minecraft/client/renderer" | grep -i -E 'outline|state' | head
find "$S" -iname '*BlockOutline*' | head
echo "=== done"
