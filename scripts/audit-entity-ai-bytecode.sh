#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

REPORT_DIR="build/reports/freakyfriday/entity-ai-audit"
mkdir -p "$REPORT_DIR"
MC_JAR="$(find build/moddev/artifacts -name 'minecraft-patched-26.2.0.95.jar' -print -quit)"
if [[ -z "$MC_JAR" || ! -f "$MC_JAR" ]]; then
  echo "Could not locate patched Minecraft 26.2.0.95 jar for entity/AI bytecode audit."
  find build/moddev/artifacts -maxdepth 1 -type f -name '*.jar' -print || true
  exit 1
fi

# Resolve all classes against the patched Minecraft artifacts as a set.
# The 26.2 client renderer classes may live in the client artifact rather than
# the common patched jar. Keep the actual classpath identical for every javap.
MC_CLASSPATH="$(find build/moddev/artifacts -type f -name '*.jar' -print | paste -sd: -)"
if [[ -z "$MC_CLASSPATH" ]]; then
  echo "No Minecraft bytecode artifacts found under build/moddev/artifacts." >&2
  exit 1
fi

find_minecraft_class() {
  local simple_name="$1"
  local candidate
  local entry
  while IFS= read -r candidate; do
    entry="$(jar tf "$candidate" | awk -F/ -v leaf="$simple_name.class" '$NF == leaf && $0 ~ /^net\/minecraft\// { print; exit }')"
    if [[ -n "$entry" ]]; then
      entry="${entry%.class}"
      entry="${entry//\//.}"
      printf '%s' "$entry"
      return 0
    fi
  done < <(find build/moddev/artifacts -type f -name '*.jar' -print | sort)
  echo "Could not find net.minecraft class with simple name $simple_name in resolved Minecraft artifacts." >&2
  return 1
}

VILLAGER_CLASS="$(find_minecraft_class Villager)"
ZOMBIE_CLASS="$(find_minecraft_class Zombie)"
COW_CLASS="$(find_minecraft_class Cow)"
CREEPER_CLASS="$(find_minecraft_class Creeper)"
CHICKEN_CLASS="$(find_minecraft_class Chicken)"
MONSTER_CLASS="$(find_minecraft_class Monster)"
echo "Resolved bytecode: Villager=$VILLAGER_CLASS Zombie=$ZOMBIE_CLASS Cow=$COW_CLASS Creeper=$CREEPER_CLASS Chicken=$CHICKEN_CLASS Monster=$MONSTER_CLASS"
echo "Classpath: $MC_CLASSPATH"

# Dump the exact bytecode used by this build. These reports are diagnostic
# inputs only; they are not gameplay tests and must never count as a swap pass.
for class in \
  net.minecraft.world.entity.Entity \
  net.minecraft.world.entity.LivingEntity \
  net.minecraft.world.entity.Mob \
  net.minecraft.world.entity.boss.enderdragon.EnderDragon \
  net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhaseManager \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonHoldingPatternPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonLandingApproachPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonLandingPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonTakeoffPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonSittingFlamingPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonSittingScanningPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonSittingAttackingPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonChargePlayerPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonDeathPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonHoverPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase \
  net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance \
  net.minecraft.world.level.Level \
  net.minecraft.world.level.LevelReader \
  net.minecraft.world.level.LevelAccessor \
  net.minecraft.world.level.EntityGetter \
  net.minecraft.world.level.entity.EntityTypeTest \
  net.minecraft.world.entity.ai.sensing.Sensor \
  net.minecraft.world.entity.ai.sensing.VillagerHostilesSensor \
  net.minecraft.world.entity.ai.behavior.VillagerPanicTrigger \
  net.minecraft.world.entity.ai.behavior.SetWalkTargetAwayFrom \
  net.minecraft.server.level.ServerLevel \
  "$VILLAGER_CLASS" \
  "$ZOMBIE_CLASS" \
  "$COW_CLASS" \
  "$CREEPER_CLASS" \
  "$CHICKEN_CLASS" \
  "$MONSTER_CLASS" \
  net.minecraft.world.entity.ai.goal.Goal \
  net.minecraft.world.entity.ai.goal.GoalSelector \
  net.minecraft.world.entity.ai.Brain \
  net.minecraft.world.entity.ai.ActivityData \
  net.minecraft.world.entity.ai.behavior.VillagerGoalPackages \
  net.minecraft.world.entity.ai.behavior.MoveToTargetSink \
  net.minecraft.world.entity.ai.memory.MemoryModuleType \
  net.minecraft.world.entity.ai.memory.WalkTarget \
  net.minecraft.world.entity.ai.memory.MemoryStatus \
  net.minecraft.world.entity.schedule.Activity \
  net.minecraft.world.entity.ai.navigation.PathNavigation \
  net.minecraft.world.entity.ai.control.MoveControl \
  net.minecraft.world.entity.ai.control.LookControl \
  net.minecraft.world.entity.ai.control.JumpControl \
  net.minecraft.world.entity.ai.sensing.Sensing \
  net.minecraft.server.level.ServerPlayer \
  net.minecraft.server.level.ServerEntity \
  net.minecraft.server.level.ChunkMap \
  'net.minecraft.server.level.ChunkMap$TrackedEntity' \
  net.minecraft.server.level.ServerChunkCache \
  net.minecraft.world.level.entity.PersistentEntitySectionManager \
  net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket \
  net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket \
  net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket \
  net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket \
  net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket \
  net.minecraft.world.entity.player.Player \
  net.minecraft.network.protocol.game.ServerboundInteractPacket \
  net.minecraft.server.network.ServerGamePacketListenerImpl \
  net.minecraft.server.level.ServerLevel \
  net.minecraft.server.players.PlayerList \
  net.minecraft.client.player.LocalPlayer \
  net.minecraft.client.multiplayer.ClientPacketListener \
  net.minecraft.client.multiplayer.MultiPlayerGameMode \
  net.minecraft.client.multiplayer.ClientLevel \
  net.minecraft.client.Minecraft \
  net.minecraft.client.gui.Gui \
  net.minecraft.client.GameLoadCookie \
  net.minecraft.client.main.Main \
  net.minecraft.client.main.GameConfig \
  'net.minecraft.client.main.GameConfig$QuickPlayData' \
  net.minecraft.client.gui.screens.LoadingOverlay \
  net.minecraft.client.quickplay.QuickPlayLog \
  net.minecraft.client.quickplay.QuickPlay \
  'net.minecraft.client.main.GameConfig$QuickPlayMultiplayerData' \
  'net.minecraft.client.main.GameConfig$QuickPlayVariant' \
  net.minecraft.client.multiplayer.resolver.ServerAddress \
  net.minecraft.client.gui.screens.ConnectScreen \
  net.minecraft.client.multiplayer.ServerData \
  net.minecraft.client.renderer.entity.EntityRenderDispatcher \
  net.minecraft.client.renderer.entity.LivingEntityRenderer \
  net.minecraft.network.protocol.game.ClientboundSetCameraPacket \
  net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket \
  net.minecraft.network.protocol.game.ClientboundAddEntityPacket; do
  safe="$(printf '%s' "$class" | tr '.' '_')"
  javap -classpath "$MC_CLASSPATH" -p -c -s "$class" > "$REPORT_DIR/$safe.javap.txt"
done

# These names are the exact mapped private fields targeted by runtime
# Accessor Mixins. Java compilation alone cannot validate Mixin field lookup.
grep -q 'private final int cameraId;' "$REPORT_DIR/net_minecraft_network_protocol_game_ClientboundSetCameraPacket.javap.txt"
grep -q 'private final java.util.Map.*availableBehaviorsByPriority;' "$REPORT_DIR/net_minecraft_world_entity_ai_Brain.javap.txt"
grep -q 'private int remainingCooldown;' "$REPORT_DIR/net_minecraft_world_entity_ai_behavior_MoveToTargetSink.javap.txt"
grep -q 'private net.minecraft.world.level.pathfinder.Path path;' "$REPORT_DIR/net_minecraft_world_entity_ai_behavior_MoveToTargetSink.javap.txt"
grep -q 'private net.minecraft.core.BlockPos lastTargetPos;' "$REPORT_DIR/net_minecraft_world_entity_ai_behavior_MoveToTargetSink.javap.txt"
grep -q 'protected final net.minecraft.world.entity.Mob mob;' "$REPORT_DIR/net_minecraft_world_entity_ai_navigation_PathNavigation.javap.txt"
grep -q 'handleAddEntity(net.minecraft.network.protocol.game.ClientboundAddEntityPacket)' "$REPORT_DIR/net_minecraft_client_multiplayer_ClientPacketListener.javap.txt"
grep -q 'createEntityFromPacket(net.minecraft.network.protocol.game.ClientboundAddEntityPacket)' "$REPORT_DIR/net_minecraft_client_multiplayer_ClientPacketListener.javap.txt"
grep -q 'sendPairingData(net.minecraft.server.level.ServerPlayer' "$REPORT_DIR/net_minecraft_server_level_ServerEntity.javap.txt"
grep -q 'updatePlayer(net.minecraft.server.level.ServerPlayer' "$REPORT_DIR/net_minecraft_server_level_ChunkMap\$TrackedEntity.javap.txt"
grep -q 'private final net.minecraft.world.entity.Entity entity;' "$REPORT_DIR/net_minecraft_server_level_ChunkMap\$TrackedEntity.javap.txt"
grep -q 'private final net.minecraft.server.level.ServerEntity serverEntity;' "$REPORT_DIR/net_minecraft_server_level_ChunkMap\$TrackedEntity.javap.txt"
grep -q 'private final java.util.Set<net.minecraft.server.network.ServerPlayerConnection> seenBy;' "$REPORT_DIR/net_minecraft_server_level_ChunkMap\$TrackedEntity.javap.txt"
grep -q 'addPairing(net.minecraft.server.level.ServerPlayer)' "$REPORT_DIR/net_minecraft_server_level_ServerEntity.javap.txt"
# In 26.2 ChunkMap registers tracked entities through addEntity(Entity); the
# old startTracking(Entity) name is not present in this target's bytecode.
grep -q 'addEntity(net.minecraft.world.entity.Entity)' "$REPORT_DIR/net_minecraft_server_level_ChunkMap.javap.txt"
grep -q 'addNewPlayer(net.minecraft.server.level.ServerPlayer)' "$REPORT_DIR/net_minecraft_server_level_ServerLevel.javap.txt"
grep -q 'handleSetCamera(net.minecraft.network.protocol.game.ClientboundSetCameraPacket)' "$REPORT_DIR/net_minecraft_client_multiplayer_ClientPacketListener.javap.txt"
grep -q 'handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket)' "$REPORT_DIR/net_minecraft_server_network_ServerGamePacketListenerImpl.javap.txt"
grep -q 'interactOn(net.minecraft.world.entity.Entity, net.minecraft.world.InteractionHand, net.minecraft.world.phys.Vec3)' "$REPORT_DIR/net_minecraft_world_entity_player_Player.javap.txt"
grep -q 'entityId()' "$REPORT_DIR/net_minecraft_network_protocol_game_ServerboundInteractPacket.javap.txt"
grep -q 'hand()' "$REPORT_DIR/net_minecraft_network_protocol_game_ServerboundInteractPacket.javap.txt"

{
  echo "Exact Minecraft 26.2.0.95 bytecode audit"
  echo "Jar: $MC_JAR"
  echo "Generated by scripts/audit-entity-ai-bytecode.sh"
  echo "This report is diagnostic only; it does not certify gameplay."
  echo
  for file in "$REPORT_DIR"/*.javap.txt; do
    echo "$(basename "$file"): $(wc -l < "$file") lines"
  done
} > "$REPORT_DIR/INDEX.txt"

echo "Wrote exact 26.2 Entity/AI bytecode dumps to $REPORT_DIR"
