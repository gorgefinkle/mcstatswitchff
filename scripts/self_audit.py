#!/usr/bin/env python3
"""Source checkpoint audit. Fails on any detectable local test/structure error."""
import json, re, subprocess, sys, pathlib, tomllib
root=pathlib.Path(__file__).resolve().parent.parent
for cmd in (['sh',str(root/'scripts/test-core.sh')],[sys.executable,str(root/'scripts/test-minecraft-stubs.py')],[sys.executable,str(root/'scripts/test-goal-selector-state.py')]):
    print('+',' '.join(cmd),flush=True)
    subprocess.run(cmd,cwd=root,check=True)
resources=root/'src/main/resources'
for file in sorted(resources.rglob('*.json')):
    json.loads(file.read_text())
    print('JSON PASS',file.relative_to(root))
mods=tomllib.loads((resources/'META-INF/neoforge.mods.toml').read_text())
assert mods['mods'][0]['modId']=='freakyfriday'
assert mods['mods'][0]['version']=='${ff_mod_version}'
assert mods['mixins'][0]['config']=='freakyfriday.mixins.json'
assert (resources/'freakyfriday.mixins.json').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/MobServerAiStepMixin.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/MeleeAttackGoalProbeMixin.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/ServerLevelMobTickDispatchMixin.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/MobTickBodyBridgeMixin.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mind/LivingEntityTickInvoker.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/LivingEntityAiStepBodyBridgeMixin.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/MobBodyServicesMixin.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/EntityBodyContextMixin.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/LivingEntityBodyContextMixin.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mixin/MobAiStepBodyOwnershipMixin.java').exists()
mixin_config=json.loads((resources/'freakyfriday.mixins.json').read_text())
for mixin in ('ServerLevelMobTickDispatchMixin','MobTickBodyBridgeMixin',
              'LivingEntityAiStepBodyBridgeMixin','MobBodyServicesMixin','MobServerAiStepMixin',
              'EntityBodyContextMixin','LivingEntityBodyContextMixin','MobAiStepBodyOwnershipMixin'):
    assert mixin in mixin_config['mixins'], f'mixin not registered: {mixin}'
assert (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').exists()
assert 'debug-exchange' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'debug-tick' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'debugExchangeControllers' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'debugTickBody' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'debug-prime-creeper-loaded' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'debug-exchange-zombie-creeper-loaded' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'debug-creeper-progress-loaded' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'entityTicks=' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'setNoGravity(true)' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'resetFallDistance()' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'assert_one_concrete_mob_tick_per_entity_tick' in (root/'scripts/test-server-mixin.sh').read_text()
assert 'nativeTicks=' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'countDebugMobTick' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'freakyfriday$countDebugConcreteMobTick' in (root/'src/main/java/dev/freakyfriday/mixin/MobTickBodyBridgeMixin.java').read_text()
assert 'freakyfriday$invokeLivingEntityTick' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'getAllLevels()' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert '--runtime-smoke-test' in (root/'scripts/verify-build-artifact.py').read_text()
assert (root/'src/main/java/dev/freakyfriday/mind/MindBodyBindings.java').exists()
assert (root/'src/test/java/dev/freakyfriday/mind/MindBodyBindingsSelfTest.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mind/MindBodyContext.java').exists()
assert 'npcBodyForPlayer' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
possession_state_source = (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'surrogate.connection = connection' in possession_state_source
assert 'new ClientboundPlayerInfoRemovePacket(List.of(session.surrogateId()))' in possession_state_source
assert 'surrogate.connection = null' not in possession_state_source
assert 'surrogate.connection = connection' in possession_state_source
assert 'pairingTracker' not in possession_state_source
assert 'ClientboundPlayerInfoUpdatePacket' not in possession_state_source
assert 'serverEntity.addPairing(viewer)' in (root/'src/main/java/dev/freakyfriday/mixin/ChunkMapTrackedEntitySelfPairingMixin.java').read_text()
self_pairing_source = (root/'src/main/java/dev/freakyfriday/mixin/ChunkMapTrackedEntitySelfPairingMixin.java').read_text()
assert 'ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(viewer))' in self_pairing_source
assert self_pairing_source.index('ClientboundPlayerInfoUpdatePacket.createPlayerInitializing') < self_pairing_source.index('serverEntity.addPairing(viewer)')
assert 'PlayerBodyActions.dropMainHand' in (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
assert 'PlayerBodyActions.attack(npcBody, player)' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'PlayerBodyActions.attack(npcBody, npcBody)' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'baseline_before[0]' in (root/'scripts/test-server-mixin.sh').read_text()

assert 'body.doHurtTarget(level, target)' in (root/'src/main/java/dev/freakyfriday/mind/PlayerBodyActions.java').read_text()
assert (root/'src/main/java/dev/freakyfriday/mind/PlayerBodyActions.java').exists()
assert '@WrapMethod(method = "handleAttack")' in (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
assert "PlayerPossessionHarness" in (root/'scripts/test-minecraft-stubs.py').read_text()
assert "PlayerPossessionHarness" in (root/'scripts/test-minecraft-stubs.py').read_text()
assert 'Commands.literal("end")' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'Commands.literal("debug-prime-creeper")' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'creeper.setSwellDir(1)' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'swellDir=' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'Commands.literal("debug-creeper-progress")' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'Commands.literal("debug-ground-ai-test")' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'requires a non-air support block directly below the Mob' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'PlayerPossessionState.end(player)' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'ClientEntityTurnCameraMixin' in mixin_config['client'], 'client mouse-look bridge not registered'
assert (root/'src/main/java/dev/freakyfriday/mind/ClientPossessionLookRouter.java').exists()
assert 'body.turn(mouseX, mouseY)' in (root/'src/main/java/dev/freakyfriday/mind/ClientPossessionLookRouter.java').read_text()
# The title-screen-only client smoke script is historical diagnostics only.
# Real acceptance is exercised by the connected server/client integration.
hud_mixin=(root/'src/main/java/dev/freakyfriday/mixin/HudPossessionHealthMixin.java').read_text()
assert '@Mixin(targets = "net.minecraft.client.gui.Hud")' in hud_mixin
assert '@Inject(method = "getCameraPlayer"' in hud_mixin
assert 'method = "extractHealthLevel"' in hud_mixin
assert 'method = {"extractArmorLevel", "extractArmor"}' in hud_mixin
assert 'Lnet/minecraft/world/entity/player/Player;getHealth()F' in hud_mixin
assert 'Lnet/minecraft/world/entity/player/Player;getAttributeValue' in hud_mixin
assert 'net.minecraft.client.gui.hud.InGameHud' not in hud_mixin
assert (root/'src/main/java/dev/freakyfriday/mixin/PossessedLocalPlayerRenderMixin.java').exists()
assert 'PossessedLocalPlayerRenderMixin' in mixin_config['client']
assert 'ClientSetCameraPacketProbeMixin' in mixin_config['client']
client_camera_probe = (root/'src/main/java/dev/freakyfriday/mixin/ClientSetCameraPacketProbeMixin.java').read_text()
assert 'method = "handleSetCamera"' in client_camera_probe
assert 'cameraPacketHandled' in client_camera_probe
assert 'handleRemoveEntities' in client_camera_probe
assert 'removeEntities ids=' in client_camera_probe
assert 'handleAddEntity' in client_camera_probe
assert 'addEntity id=' in client_camera_probe
possession_state_source = (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert possession_state_source.index('level.addNewPlayer(surrogate)') < possession_state_source.index('refreshCameraChunkTracking(surrogate);') < possession_state_source.index('account.setCamera(npcBody);')
assert 'ClientboundSetCameraPacketAccessor' in mixin_config['client']
client_camera_probe = (root/'src/main/java/dev/freakyfriday/mixin/ClientSetCameraPacketProbeMixin.java').read_text()
assert '@Inject(method = "handleAddEntity", at = @At("TAIL"))' in client_camera_probe
assert '@Inject(method = "handleSetCamera", at = @At("TAIL"))' in client_camera_probe
assert 'freakyfriday$pendingCameraEntityId = cameraId' in client_camera_probe
assert 'packet.getId() == freakyfriday$pendingCameraEntityId' in client_camera_probe
assert 'minecraft.setCameraEntity(added)' in client_camera_probe
assert 'cameraDeferredResolved' in client_camera_probe
assert 'packet.getEntityIds().contains(freakyfriday$pendingCameraEntityId)' in client_camera_probe
camera_packet_accessor = (root/'src/main/java/dev/freakyfriday/mixin/ClientboundSetCameraPacketAccessor.java').read_text()
assert '@Mixin(ClientboundSetCameraPacket.class)' in camera_packet_accessor
assert '@Accessor("cameraId")' in camera_packet_accessor
assert 'freakyfriday$getCameraId' in client_camera_probe
assert 'packetCameraId=' in client_camera_probe
assert 'levelEntityById=' in client_camera_probe
assert 'Freaky Friday camera assignment begin' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'Freaky Friday camera assignment end' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'runs/client' in (root/'build.gradle').read_text()
workflow_source = (root/'.github/workflows/build.yml').read_text()
assert 'test-connected-client-possession.sh' in workflow_source
assert 'build/libs/*.jar' not in workflow_source, 'CI must not publish test JAR artifacts'
assert 'freakyfriday-mc26.2-failure-diagnostics' in workflow_source
connected_test = (root/'scripts/test-connected-client-possession.sh').read_text()
connected_probe = (root/'src/main/java/dev/freakyfriday/ConnectedPossessionProbe.java').read_text()
build_source = (root/'build.gradle').read_text()
assert "providers.gradleProperty('ffConnectedClientTest')" in build_source
assert "'--username', 'FFTestClient'" in build_source
assert "'--quickPlayMultiplayer', '127.0.0.1:25565'" in build_source
assert "'--server'" not in build_source and "'--port'" not in build_source
assert 'rglob("*ProgramArgs*")' in connected_test
assert 'rglob("*programArgs*")' not in connected_test
assert 'prepareClientRun' in connected_test
assert 'ALSOFT_DRIVERS=null' in connected_test
assert 'ALSOFT_LOGLEVEL=3' in connected_test
bytecode_audit = (root/'scripts/audit-entity-ai-bytecode.sh').read_text()
for quickplay_class in ('net.minecraft.client.gui.Gui',
                        'net.minecraft.client.GameLoadCookie',
                        'net.minecraft.client.main.Main',
                        'net.minecraft.client.main.GameConfig',
                        'net.minecraft.client.main.GameConfig$QuickPlayData',
                        'net.minecraft.client.gui.screens.LoadingOverlay',
                        'net.minecraft.client.quickplay.QuickPlayLog',
                        'net.minecraft.client.quickplay.QuickPlay',
                        'net.minecraft.client.main.GameConfig$QuickPlayMultiplayerData',
                        'net.minecraft.client.main.GameConfig$QuickPlayVariant',
                        'net.minecraft.client.multiplayer.resolver.ServerAddress',
                        'net.minecraft.client.gui.screens.ConnectScreen',
                        'net.minecraft.client.multiplayer.ServerData'):
    assert quickplay_class in bytecode_audit, f'missing Quick Play startup bytecode dump: {quickplay_class}'
assert 'net.minecraft.client.multiplayer.MultiPlayerGameMode' in bytecode_audit
for interaction_class in ('net.minecraft.world.entity.player.Player',
                          'net.minecraft.network.protocol.game.ServerboundInteractPacket'):
    assert interaction_class in bytecode_audit
assert "grep -q 'private final int cameraId;'" in bytecode_audit
assert "grep -q 'private final java.util.Map.*availableBehaviorsByPriority;'" in bytecode_audit
assert "grep -q 'private int remainingCooldown;'" in bytecode_audit
assert "grep -q 'private net.minecraft.world.level.pathfinder.Path path;'" in bytecode_audit
assert "grep -q 'private net.minecraft.core.BlockPos lastTargetPos;'" in bytecode_audit
assert "programArguments = [" in build_source
assert './gradlew -PffConnectedClientTest=true runClient' in connected_test
assert '--args=' not in connected_test
assert 'ensure_client_alive()' in connected_test
assert "Path(f'/proc/{client_pid}/stat')" in connected_test
assert "stat[2] in ('Z', 'X')" in connected_test
initial_rcon_setup = connected_test.split('CLIENT_PID=$!', 1)[0]
post_launch_rcon = connected_test.split('CLIENT_PID=$!', 1)[1]
assert 'ensure_client_alive' not in initial_rcon_setup
assert 'FF_CLIENT_PID="$CLIENT_PID" FF_CLIENT_CONSOLE="$CLIENT_CONSOLE" python3' in post_launch_rcon
assert 'def ensure_client_alive():' in post_launch_rcon
assert post_launch_rcon.index('    ensure_client_alive()') < post_launch_rcon.index('response = command("list")')
assert 'minecraft:zombie' in connected_test and 'minecraft:cow' in connected_test
assert connected_test.index('CLIENT_PID=$!') < connected_test.index('print("Waiting for real offline-mode client FFTestClient...")')
assert connected_test.index('wait "$CLIENT_PID"') > connected_test.index('FFTestClient did not join the dedicated server.')
assert 'import net.minecraft.world.entity.monster.zombie.Zombie;' in connected_probe
assert 'mob -> mob instanceof Zombie' in connected_probe
assert 'nearbyZombies=' in connected_probe
assert 'account.getBoundingBox().inflate(4.0D)' in connected_probe
assert 'account.distanceToSqr(mob) <= 9.0D' in connected_probe
assert 'Comparator.comparingDouble(account::distanceToSqr)' in connected_probe
assert 'nearest in-range test Zombie' in connected_probe
assert 'stale_zombies = command(' in connected_test
assert '1000 80 1000' in connected_test
assert 'waitSnapshot' in connected_probe and 'nearbyMobs=' in connected_probe
assert 'onboardAccessibility:false' in connected_test
assert 'pause-when-empty-seconds=0' in connected_test
assert 'data merge entity @e[tag=ff_player_test,limit=1] {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b}' in connected_test
assert 'data get entity @e[tag=ff_player_test,limit=1] NoAI' in connected_test
assert 'ff_npc_test_target' in connected_test
assert 'NPC mind did not move the displaced Player surrogate toward the Villager target' in connected_probe
assert 'Authenticated LocalPlayer account moved while input was driving the Mob body' in connected_probe
commands_source = (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
server_test = (root/'scripts/test-server-mixin.sh').read_text()
assert 'debug-seed-villager-brain-walk-target' in commands_source
assert 'MemoryModuleType.WALK_TARGET' in commands_source
assert 'new WalkTarget(target, 1.0F, 1)' in commands_source
assert 'debug-seed-villager-brain-walk-target' in server_test
assert 'Villager mind\'s native Brain WALK_TARGET did not move the receiving Zombie body' in server_test
assert 'brain_distance_before - brain_distance_after' in server_test
assert 'reverse_brain_seed_response' in server_test
assert 'tp {ai_test_zombie_selector} 30 80 8' in server_test
assert 'tp {ai_test_villager_selector} 12 80 8' in server_test
assert 'Villager WORK Brain could not be restored after reversal' in server_test
assert 'brain_target_x, brain_target_z = 12.0, 15.0' in server_test
assert 'expected_brain_target = "BlockPos{x=12,y=80,z=15}"' in server_test
assert 'BlockPos target = new BlockPos(12, 80, 15);' in commands_source
assert 'def wait_for_grounded_pair(' in server_test
assert 'stable_samples=4' in server_test
assert 'grounded_streak >= stable_samples' in server_test
assert 'direct_swapped_zombie_path_response' in server_test
assert 'direct_reversed_villager_path_response' in server_test
assert 'command(f"freakyfriday debug-remove-forward-goal {ai_test_zombie_selector}")' in server_test
assert 'Reinstall the previously verified Zombie Goal' in server_test
assert 'command_until(' in server_test[server_test.index('Reinstall the previously verified Zombie Goal'):]
swap_test_start = server_test.index('Initial Villager/Zombie exchange')
pause_goal_index = server_test.index('pause_zombie_goal = command(', swap_test_start)
settle_index = server_test.index('wait_for_grounded_pair("Villager/Zombie exchange before Brain path seed")', swap_test_start)
direct_path_index = server_test.index('direct_swapped_zombie_path_response = command(', settle_index)
resume_goal_index = server_test.index('debug-add-forward-goal {ai_test_zombie_selector}', direct_path_index)
brain_seed_index = server_test.index('brain_seed_response = command(', resume_goal_index)
initial_villager_enable_index = server_test.index('villager_enable_response = command(', brain_seed_index)
initial_zombie_enable_index = server_test.index('zombie_enable_response = command(', initial_villager_enable_index)
assert pause_goal_index < settle_index < direct_path_index < resume_goal_index < brain_seed_index < initial_villager_enable_index < initial_zombie_enable_index
assert 'zombie_physics_enable_response' not in server_test
initial_ground_index = server_test.index('debug-ground-ai-test {selector}', pause_goal_index)
assert pause_goal_index < initial_ground_index < settle_index
assert 'and "Nothing changed" not in zombie_enable_response' in server_test
reverse_start = server_test.index('exchange_and_assert_controls_cleared(\n    "Villager/Zombie reversal"')
reverse_freeze_index = server_test.index('reverse_villager_pause_response = command(', reverse_start)
reverse_zombie_freeze_index = server_test.index('reverse_zombie_pause_response = command(', reverse_freeze_index)
reverse_settle_index = server_test.index('wait_for_grounded_pair("Villager/Zombie reversal before Brain path seed")', reverse_start)
reverse_seed_index = server_test.index('reverse_brain_seed_response = command(', reverse_settle_index)
reverse_goal_index = server_test.index('debug-add-forward-goal {ai_test_zombie_selector}', reverse_seed_index)
reverse_villager_enable_index = server_test.index('reverse_villager_enable_response = command(', reverse_goal_index)
reverse_zombie_enable_index = server_test.index('reverse_zombie_enable_response = command(', reverse_villager_enable_index)
assert reverse_freeze_index < reverse_zombie_freeze_index < reverse_settle_index < reverse_seed_index < reverse_goal_index < reverse_villager_enable_index < reverse_zombie_enable_index
assert 'reverse_zombie_physics_response' not in server_test
reverse_ground_index = server_test.index('debug-ground-ai-test {selector}', reverse_zombie_freeze_index)
assert reverse_zombie_freeze_index < reverse_ground_index < reverse_settle_index
assert 'and "Nothing changed" not in reverse_villager_pause_response' in server_test
assert 'and "Nothing changed" not in reverse_zombie_pause_response' in server_test
assert 'wait_for_grounded_pair("native Zombie path control before exchange")' in server_test
assert 'wait_for_grounded_pair("native Villager Brain baseline before path seed")' in server_test
assert 'command(f"tp {ai_test_villager_selector} 30 80 8")' in server_test
first_forward_goal_index = server_test.index('debug-add-forward-goal')
native_baseline_index = server_test.index('native_brain_after = ai_pair_after_ticks')
direct_path_index = server_test.index('direct_zombie_path_response = command(')
assert native_baseline_index < first_forward_goal_index
assert direct_path_index < first_forward_goal_index
assert 'Keep this first pair frozen through the Creeper probe and direct path' in server_test
native_enable_index = server_test.index('villager_enable_response = command(', direct_path_index)
native_seed_index = server_test.index('native_brain_seed_response = command(', direct_path_index)
assert direct_path_index < native_enable_index < native_seed_index
assert 'data merge entity @e[tag=ff_ai_test_zombie,limit=1] {NoAI:0b' not in server_test[:native_seed_index]
assert 'path=canReach=true' in server_test
assert 'wait_for_grounded_pair("Villager/Zombie exchange before Brain path seed")' in server_test
assert 'wait_for_grounded_pair("Villager/Zombie reversal before Brain path seed")' in server_test
assert 'reverse_before, "native minds after reversal", minimum_ticks=8' in server_test
assert 'brain_target_after not in (expected_brain_target, "empty")' in server_test
assert 'brain_target_after == "empty" and brain_distance_after > 1.5' in server_test
assert 'brain_target_after == expected_brain_target' in server_test
assert 'BlockPos jobSitePosition = new BlockPos(12, 80, 15)' in commands_source
assert 'BlockPos target = new BlockPos(12, 80, 15)' in commands_source
assert 'villager_reverse_distance_after > villager_reverse_distance_before - 0.15' in server_test
assert 'assert_native_control_facing(reverse_after[0]' in server_test
assert 'assert_native_control_facing(reverse_after[1]' in server_test

assert 'brainWalkTargetPresent' in commands_source
assert 'brainWalkTargetBlock' in commands_source
assert 'brainActiveActivities' in commands_source
assert 'currentBlockPosition().toString().replace(" ", "")' in commands_source
assert 'brainWalkTargetBlock' in server_test
assert 'brainActiveActivities' in server_test
assert 'setblock 12 80 17 minecraft:composter' in server_test
assert 'expected_brain_target = "BlockPos{x=12,y=80,z=15}"' in server_test
assert 'assignedNavigation=' in commands_source
assert '"brainWalkTargetPresent"' in server_test
assert 'assignedNavigationBefore=' in server_test
assert 'first.setTarget(second)' in commands_source
assert 'second.setTarget(first)' in commands_source
assert 'firstSelfTargetCleared' in commands_source
assert 'secondSelfTargetCleared' in commands_source
assert 'firstSelfTargetCleared=true' in server_test
assert 'firstNormalSeesSecond=true' in server_test
for marker in ('firstNormalTypedSeesSecond=true','firstMindHidesSecond=true',
               'firstMindTypedHidesSecond=true','secondNormalSeesFirst=true',
               'secondNormalTypedSeesFirst=true','secondMindHidesFirst=true',
               'secondMindTypedHidesFirst=true'):
    assert marker in server_test
book_event_source = (root/'src/main/java/dev/freakyfriday/BookInteractions.java').read_text()
book_item_source = (root/'src/main/java/dev/freakyfriday/FreakyFridayBookItem.java').read_text()
assert 'if (player instanceof ServerPlayer serverPlayer)' in book_event_source
assert 'MindSwapSessions.selectFromInteraction(serverPlayer, target)' in book_event_source
assert 'event.setCanceled(true)' in book_event_source
assert 'return InteractionResult.SUCCESS;' in book_item_source
assert 'isClientSide()' not in book_item_source
assert 'clientOnly.isCanceled()' in (root/'scripts/test-minecraft-stubs.py').read_text()
assert 'EntityTypeTest.forClass(Mob.class)' in commands_source
assert 'def ai_pair_sample(first_selector=ai_test_villager_selector' in server_test
assert 'native_brain_seed_response' in server_test
assert 'debug-probe-mob-path' in commands_source
assert 'var navigation = mob.getNavigation();' in commands_source
assert 'navigation.createPath(target, 0)' in commands_source
assert 'direct_zombie_path_response' in server_test
assert 'Vanilla Zombie navigator cannot reach the same empty-floor target before the swap' in server_test
assert "direct path to the WORK target" in server_test
assert 'tp {ai_test_villager_selector} 18 80 12' in server_test
assert 'native Villager WORK Brain baseline' in server_test
assert 'PASS native Villager WORK Brain control:' in server_test
assert 'Discard the baseline pair entirely' in server_test
assert 'forceload add -16 -16 64 32' in server_test
assert 'fill -16 79 -16 64 79 32 minecraft:stone' in server_test
assert 'fill -16 80 -16 64 84 32 minecraft:air' in server_test
assert 'NoAI:1b,Invulnerable:1b' in server_test
assert 'NoAI:0b,Invulnerable:1b' in server_test
assert 'command(f"kill {ai_test_zombie_selector}")' in server_test
assert 'command(f"kill {ai_test_villager_selector}")' in server_test
assert 'summon minecraft:zombie 12 80 8 {Tags:["ff_ai_test_zombie"],NoAI:1b,Invulnerable:1b}' in server_test
assert 'summon minecraft:villager 12 80 12 {Tags:["ff_ai_test_villager"],NoAI:1b,Invulnerable:1b}' in server_test
assert 'Use fresh Mob pair after native Brain baseline' not in server_test
assert 'native_brain_distance_after > native_brain_distance_before - 0.15' in server_test
assert 'def run_generic_reciprocal_pair' in server_test
assert 'run_generic_reciprocal_pair("chicken", "ff_chicken_pair", "zombie", "ff_chicken_zombie", "Chicken/Zombie")' in server_test
assert 'run_generic_reciprocal_pair("skeleton", "ff_skeleton_pair", "zombie", "ff_skeleton_zombie", "Skeleton/Zombie")' in server_test
assert 'run_generic_reciprocal_pair("creeper", "ff_creeper_pair", "zombie", "ff_creeper_zombie", "Creeper/Zombie")' in server_test
assert 'first_body_delta < 0.25 or second_body_delta < 0.25' in server_test
assert 'first_reverse_delta < 0.25 or second_reverse_delta < 0.25' in server_test
assert 'firstMindHidesSecond=true' in server_test
assert 'secondNormalSeesFirst=true' in server_test
assert 'secondMindHidesFirst=true' in server_test
commands_source = (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'MindBodyContext.bind(first, second)' in commands_source
assert 'MindBodyContext.bind(second, first)' in commands_source
assert 'first.level().getEntities(' in commands_source
assert 'second.level().getEntities(' in commands_source
assert 'secondSelfTargetCleared=true' in server_test
mind_host_source = (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'prepareControllerForBody(first, second)' in mind_host_source
assert 'prepareControllerForBody(second, first)' in mind_host_source
assert 'clearBrainSelfReferences(controller, incomingBody)' in mind_host_source
assert 'private static Brain<?> brainFor(Mob controller)' in mind_host_source
assert 'MemoryModuleType.NEAREST_HOSTILE' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.NEAREST_HOSTILE)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.NEAREST_ATTACKABLE)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.NEAREST_VISIBLE_ADULT)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.NEAREST_VISIBLE_NEMESIS)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.NEAREST_VISIBLE_ZOMBIFIED)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.HURT_BY)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.HURT_BY_ENTITY)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.PATH)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.WALK_TARGET)' in mind_host_source
assert 'eraseBrainMemory(brain, MemoryModuleType.LOOK_TARGET)' in mind_host_source
assert 'brain.setActiveActivityIfPossible(Activity.IDLE)' in mind_host_source
assert 'private static void stopRunningBrainBehaviors(Brain<?> brain, Mob controller)' in mind_host_source
assert '((Brain) brain).stopAll((ServerLevel) controller.level(), controller)' in mind_host_source
assert 'stopRunningBrainBehaviors(brain, controller)' in mind_host_source
assert '((Brain) brain).stopAll((ServerLevel) controller.level(), controller)' in mind_host_source
assert 'resetMoveToTargetSinkState(brain)' in mind_host_source
assert 'sink.freakyfriday$setRemainingCooldown(0)' in mind_host_source
assert 'sink.freakyfriday$setPath(null)' in mind_host_source
assert 'sink.freakyfriday$setLastTargetPos(null)' in mind_host_source
assert 'setActiveActivityIfPossible(Activity.WORK)' in commands_source
assert 'MemoryModuleType.JOB_SITE' in commands_source
assert 'time set 5000' in server_test
assert 'minecraft:composter' in server_test
assert 'setblock 12 80 17 minecraft:composter' in server_test
assert 'jobSitePosition = new BlockPos(12, 80, 17)' in commands_source
assert 'walkTarget=' in commands_source
assert 'workActive=true' in server_test
assert 'eraseBrainMemoryIfReferences(brain, MemoryModuleType.ATTACK_TARGET, incomingBody)' in mind_host_source
assert 'MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES' in mind_host_source
assert 'debugSeedNearestHostileMemory' in mind_host_source
assert 'if (memorySlot == null) return false;' in mind_host_source
assert 'debugBrainNearestHostileTargets' in mind_host_source
assert 'brainNearestHostileIsAssignedBody' in commands_source
assert 'brainNearestHostileIsAssignedBody' in server_test
assert 'private static void clearBrainSelfReferences(Mob controller, LivingEntity incomingBody)' in mind_host_source
assert 'public static void prepareControllerForBody(Mob controller, LivingEntity incomingBody)' in mind_host_source
possession_state_source = (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'prepareControllerForBody(npcBody, account)' in possession_state_source
assert 'prepareControllerForBody(npcBody, surrogate)' in possession_state_source
assert 'prepareControllerForBody(session.npcBody(), session.npcBody())' in possession_state_source
assert 'firstBrainHostileSeeded=true' in server_test
assert 'firstBrainSelfHostileCleared=true' in server_test
bytecode_audit = (root/'scripts/audit-entity-ai-bytecode.sh').read_text()
for brain_class in (
    'net.minecraft.world.entity.boss.enderdragon.EnderDragon',
    'net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhaseManager',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonHoldingPatternPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonLandingApproachPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonLandingPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonTakeoffPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonSittingFlamingPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonSittingScanningPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonSittingAttackingPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonChargePlayerPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonDeathPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonHoverPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhaseManager',
    'net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase',
    'net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance',
    'net.minecraft.world.entity.ai.Brain',
    'net.minecraft.world.entity.ai.behavior.VillagerGoalPackages',
    'net.minecraft.world.entity.ai.behavior.MoveToTargetSink',
    'net.minecraft.world.entity.ai.memory.MemoryModuleType',
    'net.minecraft.world.entity.ai.memory.WalkTarget',
    'net.minecraft.world.entity.schedule.Activity'
):
    assert brain_class in bytecode_audit
assert 'data merge entity @e[tag=ff_player_test,limit=1] {NoAI:0b}' in connected_probe
assert 'candidate instanceof net.minecraft.world.entity.animal.cow.Cow' in connected_probe
assert 'Math.abs(candidate.getX() - 2.5D) < 0.75D' in connected_probe
assert 'Math.abs(candidate.getZ() - 1.5D) < 0.75D' in connected_probe
assert 'attackTargetWaitTicks > 40' in connected_probe
assert 'nearbyMobSnapshot(minecraft, mob)' in connected_probe
assert 'if (possessedBody == null)' in connected_probe
assert 'minecraft.gameMode.interact' in connected_probe
assert 'readyStableTicks < 60' in connected_probe
assert 'if (ticks == 20)' in connected_probe
assert 'hasClientLoaded' in connected_probe
assert 'minecraft.gameMode.attack' in connected_probe
assert 'possessionInventorySwitched' in connected_probe
assert 'attackDamageObserved' in connected_probe
assert 'camera and original Player book/inventory restored' in connected_probe
assert 'selectedTargetEntityId = target.getId()' in connected_probe
assert 'cameraWait ticks=' in connected_probe
assert 'minecraft.level.getEntity(selectedTargetEntityId)' in connected_probe
assert 'selectedStillTracked=' in connected_probe
assert 'cameraIsSelected=' in connected_probe
assert 'if (!originalBookRestored)' in connected_probe
assert 'getEntityRenderDispatcher().shouldRender(' in connected_probe
assert 'surrogateBodies.size() != 1' in connected_probe
assert 'surrogateBody.getUUID().equals(account.getUUID())' in connected_probe
assert 'surrogateBody.getId() == account.getId()' in connected_probe
assert 'accountHeadYawBeforeLook' in connected_probe
assert 'bodyHeadYawBeforeLook' in connected_probe
assert 'lookRoutingVerified' in connected_probe
assert 'float accountYawNow = account.getYRot();' in connected_probe
assert 'npcAiEnableSent' in connected_probe
assert 'Mouse-look routing changed the off-camera LocalPlayer yaw/head/body rotation.' in connected_probe
assert 'PASS look routing: Mob yaw/head rotated; account yaw/head remained isolated.' in connected_probe

assert 'account.setYRot(body.getYRot())' not in (root/'src/main/java/dev/freakyfriday/mind/ClientPossessionLookRouter.java').read_text()
assert '@WrapMethod(method = "sendPosition")' in (root/'src/main/java/dev/freakyfriday/mixin/LocalPlayerPossessionPacketsMixin.java').read_text()
assert 'account.setYRot(camera.getYRot())' in (root/'src/main/java/dev/freakyfriday/mixin/LocalPlayerPossessionPacketsMixin.java').read_text()
assert 'instanceof ServerPlayer' in (root/'src/main/java/dev/freakyfriday/mixin/LivingEntityAiStepBodyBridgeMixin.java').read_text()
# Mob-to-Mob AI must be routed at the real vanilla LivingEntity.aiStep
# serverAiStep invocation, not through the donor's early full aiStep wrapper.
ai_bridge = (root/'src/main/java/dev/freakyfriday/mixin/LivingEntityAiStepBodyBridgeMixin.java').read_text()
mob_ai_wrapper = (root/'src/main/java/dev/freakyfriday/mixin/MobAiStepBodyOwnershipMixin.java').read_text()
assert 'freakyfriday$runIncomingMindAtNativeAiCallSite' in ai_bridge
assert 'Lnet/minecraft/world/entity/LivingEntity;serverAiStep()V' in ai_bridge
assert 'isExecutingPhysicalBodyAiStep(physicalBody)' in ai_bridge
assert 'controllerFor(physicalBody)' in ai_bridge
assert 'freakyfriday$invokeServerAiStep()' in ai_bridge
assert 'Mob-to-Mob controller aiStep invoked outside the receiving body\'s native call site' in mob_ai_wrapper
assert 'freakyfriday$invokeServerAiStep' in mob_ai_wrapper

# Exchanges must discard stale controller commands from the outgoing mind,
# without deleting the body's already-resolved full velocity vector or facing.
host_registry = (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'body.getMoveControl().setWait()' in host_registry
assert 'freakyfriday$setPendingJump(false)' in host_registry
assert 'body.setJumping(false)' in host_registry
assert 'freakyfriday$setLookAtCooldown(0)' in host_registry
assert 'body.setDeltaMovement(0.0, velocity.y, 0.0)' not in host_registry
assert 'complete resolved velocity vector' in host_registry
assert 'Do not change getDeltaMovement()' in host_registry
for accessor in ('JumpControlStateAccessMixin', 'LookControlStateAccessMixin', 'MobGoalSelectorAccessMixin'):
    assert accessor in mixin_config['mixins']
control_probe=(root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'debug-exchange-with-control-probe' in control_probe
assert 'DebugPlayerPossession.watchNativeGoals(mob)' in control_probe
for trace_name in ('nativeAiPipelineState','nativeMoveControlState',
                   'nativeMoveControlFacingState','nativeMoveControlFacingFirstInvalidState',
                   'nativeLookControlState','nativeBodyFacingState',
                   'nativeEntityMoveTranslationState'):
    assert trace_name in control_probe
trace_impl = (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'recentTrace(' in trace_impl
assert 'recentTrace(NATIVE_LOOK_CONTROL.get(controller.getUUID()), 2)' in trace_impl
assert 'recentTrace(NATIVE_MOVE_CONTROL.get(controller.getUUID()), 2)' in trace_impl
assert 'moveControlFacingValid=' in control_probe and 'bodyFacingValid=' in control_probe
assert 'health=' in control_probe and 'alive=' in control_probe and 'removed=' in control_probe
creeper_probe_source=(root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
creeper_probe_block=creeper_probe_source.split('Commands.literal("debug-creeper-progress")',1)[1].split('Commands.literal("debug-tick")',1)[0]
for marker in ('creeperDispatchProbe=0.14.42','controllerDispatches','assignedBodyTicks','lastDispatchResult'):
    assert marker in creeper_probe_block, f'Creeper dispatch diagnostic missing from its live command handler: {marker}'
control_test=(root/'scripts/test-server-mixin.sh').read_text()
assert 'fill -16 80 -16 64 84 32 minecraft:air' in control_test
assert 'summon minecraft:bat 24 80 0 ' in control_test
assert '+ \'{Tags:["ff_bat_possession_test"],NoAI:1b,PersistenceRequired:1b}\'' in control_test
assert 'time.sleep(0.25)' in control_test
assert 'data get entity @e[type=minecraft:bat,tag=ff_bat_possession_test,limit=1] NoAI' in control_test
assert 'data get entity @e[type=minecraft:bat,tag=ff_bat_possession_test,limit=1] PersistenceRequired' in control_test
assert 'if "1b" not in bat_no_ai or "1b" not in bat_persistent:' in control_test
assert 'bat_selector = "@e[type=minecraft:bat,tag=ff_bat_possession_test,limit=1]"' in control_test
assert 'data merge entity {bat_selector} {{NoAI:0b}}' in control_test
assert 'creeperDispatchProbe=0.14.42' in control_test
assert 'data merge entity {creeper_selector} {{Fuse:1200s}}' in control_test
assert 'not explosion timing' in control_test
assert 'progress=([0-9.eE+-]+)' in control_test
assert 'lambda response: "DEBUG creeperDispatchProbe=0.14.42 progress=" in response' in control_test
assert 'debug-exchange-with-control-probe' in control_test
assert '"health"' in control_test and '"alive"' in control_test and '"removed"' in control_test
for marker in ('firstMoveWanted=false','firstJumping=false','firstLookTarget=false',
               'firstVelocityPreserved=true',
               'secondMoveWanted=false','secondJumping=false','secondLookTarget=false',
               'secondVelocityPreserved=true'):
    assert marker in control_test
assert 'min(entity_deltas) >= minimum_ticks' in control_test
assert 'Never retry this command' in control_test
assert 'assert_native_control_facing' in control_test
assert '"moveFacingFirstInvalid"' in control_test
assert '"entityMoveTrace"' in control_test
assert 'native controller Mob.tick count' not in control_test
assert 'NoAI:1b' in control_test
assert 'NoAI:0b' in control_test
assert '"health"' in control_test and '"alive"' in control_test and '"removed"' in control_test
assert '"moveControlFacingValid"' in control_test and '"bodyFacingValid"' in control_test
assert 'exchange_response = command(exchange_command)' in control_test
assert 'reverse_response = command(exchange_command)' in control_test
exchange_impl = (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert exchange_impl.index('clearOutgoingMovementIntent(first)') < exchange_impl.index('MindBodyBindings.exchangeBodies(first.getUUID(), second.getUUID())')
assert exchange_impl.index('clearOutgoingMovementIntent(second)') < exchange_impl.index('MindBodyBindings.exchangeBodies(first.getUUID(), second.getUUID())')
assert 'shouldForwardPossessionPackets' in (root/'src/main/java/dev/freakyfriday/mind/ClientPossessionLookRouter.java').read_text()
packet_sender=(root/'src/main/java/dev/freakyfriday/mixin/LocalPlayerPossessionPacketsMixin.java').read_text()
assert '@WrapOperation' in packet_sender and 'method = "sendPosition"' in packet_sender
assert 'LocalPlayerPossessionPacketsMixin' in mixin_config['client']
assert 'ServerboundPlayerInputPacket' in (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
server_packet_source = (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
assert 'ServerboundMovePlayerPacket' in server_packet_source
debug_possession=(root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'verifyServerboundInputRouting(account, npcBody)' in debug_possession
assert 'ServerboundMovePlayerPacket.PosRot' in debug_possession
assert 'new ServerboundPlayerInputPacket(input)' in debug_possession
assert 'accountPositionDrift > 1.0E-6' in debug_possession
assert 'verifyInputIntent(player' in debug_possession
assert 'PlayerPossessionState.end(p)' in (root/'src/main/java/dev/freakyfriday/mind/MindSwapSessions.java').read_text()
assert 'MindSwapSessions.cancel(ctx.getSource().getPlayerOrException()) ? 1 : 0' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'MindSwapSessions.cancel(session.account())' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'GameType.CREATIVE' in debug_possession and 'GameType.SURVIVAL' in debug_possession
assert 'Possession ended and pending selection cancelled' in (root/'src/main/java/dev/freakyfriday/mind/MindSwapSessions.java').read_text()
# R0.14 replaces the old borrowed-ServerPlayer harness with real 26.2
# entity-lifecycle checks in the dedicated-server test. Keep the source audit
# aligned with that architecture rather than stale 0.13.x camera assertions.
possession_source = (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
packet_source = (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
inventory_guard = (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerSurrogateInventoryMixin.java').read_text()
assert 'level.removePlayerImmediately(account' in possession_source
assert 'level.addNewPlayer(surrogate)' in possession_source
assert 'level.addNewPlayer(account)' in possession_source
assert 'preparePlayerListRemoval' in possession_source
assert 'surrogate.doTick()' in packet_source
assert 'PlayerPossessionState.isActive(player)' in inventory_guard
assert 'method = {"tick", "take", "openItemGui"}' in inventory_guard
assert 'BodyInventoryRegistry after' in inventory_guard
assert 'every routed inventory action' in inventory_guard
assert 'spectator accounts do not route mouse input' in (root/'scripts/test-minecraft-stubs.py').read_text()
assert 'sample_after_world_ticks' in (root/'scripts/test-server-mixin.sh').read_text()
assert 'during_swap_baseline = sample(command(progress_command))' in control_test
assert 'after_reverse_baseline = sample(command(progress_command))' in control_test
assert 'during_swap_baseline, "Creeper mind on Zombie body"' in control_test
assert 'after_reverse_baseline, "Creeper mind after reversal"' in control_test
assert 'def ai_pair_after_ticks(' in control_test
assert 'first_selector=ai_test_villager_selector' in control_test
assert 'second_selector=ai_test_zombie_selector' in control_test
assert 'run_generic_reciprocal_pair' in control_test
assert 'Chicken/Zombie' in control_test
assert 'Skeleton/Zombie' in control_test
assert 'Creeper/Zombie' in control_test
assert 'ff_creeper_probe_zombie' in control_test
assert 'ff_creeper_probe_creeper' in control_test
assert 'command(f"kill {zombie_selector}")' in control_test
assert 'command(f"kill {creeper_selector}")' in control_test
assert 'sock.settimeout(15)' in (root/'scripts/test-server-mixin.sh').read_text()




assert (root/'src/main/java/dev/freakyfriday/mixin/LivingEntityPhysicalAiStepMixin.java').exists()
assert 'LivingEntityPhysicalAiStepMixin' in mixin_config['mixins']
assert 'physicalBodyAiStep' in (root/'src/main/java/dev/freakyfriday/mind/MindBodyContext.java').read_text()
for source in ('PlayerPossessionState.java','PlayerInputBridge.java','MindExchangeRuntime.java'):
    assert (root/'src/main/java/dev/freakyfriday/mind'/source).exists(), f'missing player possession source: {source}'
for mixin in ('PlayerPossessionTickMixin.java','ServerPlayerPossessionCameraMixin.java',
              'ServerPlayerPossessionPacketMixin.java'):
    assert (root/'src/main/java/dev/freakyfriday/mixin'/mixin).exists(), f'missing possession Mixin: {mixin}'
for mixin in ('PlayerPossessionTickMixin','ServerPlayerPossessionCameraMixin',
              'ServerPlayerPossessionPacketMixin'):
    assert mixin in mixin_config['mixins'], f'possession mixin not registered: {mixin}'
assert 'ChunkMapTrackedEntitySelfPairingMixin' in mixin_config['mixins']
surrogate_tracker_source = (root/'src/main/java/dev/freakyfriday/mixin/ChunkMapTrackedEntitySelfPairingMixin.java').read_text()
assert '@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")' in surrogate_tracker_source
assert '@Shadow @Final private Entity entity;' in surrogate_tracker_source
assert '@Shadow @Final private ServerEntity serverEntity;' in surrogate_tracker_source
assert '@Shadow @Final private Set<ServerPlayerConnection> seenBy;' in surrogate_tracker_source
assert 'entity != viewer' in surrogate_tracker_source
assert 'PlayerPossessionState.isSurrogate(viewer)' in surrogate_tracker_source
assert 'seenBy.add(viewer.connection)' in surrogate_tracker_source
assert 'serverEntity.addPairing(viewer)' in surrogate_tracker_source
assert 'callback.cancel()' in surrogate_tracker_source
assert (root/'src/test/java/dev/freakyfriday/mind/MindBodyContextSelfTest.java').exists()
context_source = (root/'src/main/java/dev/freakyfriday/mind/MindBodyContext.java').read_text()
context_test = (root/'src/test/java/dev/freakyfriday/mind/MindBodyContextSelfTest.java').read_text()
core_script = (root/'scripts/test-core.sh').read_text()
assert 'if (frame.physicalBody == controller) return controller;' in context_source
assert 'if (frame.controller == controller) return frame.physicalBody;' in context_source
assert 'if (frame.physicalBody == physicalBody) return frame.controller;' in context_source
assert 'outer A -> B, nested B -> A' in context_test
assert 'MindBodyContextSelfTest' in core_script

assert "version = '0.14.42-alpha'" in (root/'build.gradle').read_text()
packet_probe=(root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'ServerboundMovePlayerPacket.PosRot' in packet_probe
assert 'new ServerboundPlayerInputPacket(input)' in packet_probe
assert 'player.connection.handleMovePlayer' in packet_probe
assert 'player.connection.handlePlayerInput' in packet_probe
assert (root/'src/platform/minecraft-26.2/java/dev/freakyfriday/compat/PlatformHooks.java').exists()
assert 'src/platform/minecraft-26.2/java' in (root/'build.gradle').read_text()
assert '26.3' not in (root/'build.gradle').read_text(), 'later Minecraft versions must remain deferred'
assert 'PlatformHooks::addBookToCreativeTab' in (root/'src/main/java/dev/freakyfriday/FreakyFriday.java').read_text()
assert not (root/'src/main/java/dev/freakyfriday/AttributeSwapper.java').exists()
assert (root/'src/main/java/dev/freakyfriday/api/AbilityCategoryAdapter.java').exists()
assert 'KeyModifier.CONTROL' in (root/'src/platform/minecraft-26.2/java/dev/freakyfriday/compat/ClientKeyFactory.java').read_text()
assert 'ClientKeyFactory.create()' in (root/'src/main/java/dev/freakyfriday/ClientBindings.java').read_text()
assert 'CategoryExchange.exchange(first,second,port)' in (root/'src/main/java/dev/freakyfriday/AttributeCategorySwapper.java').read_text()
assert not (root/'src/main/java/dev/freakyfriday/core/ExchangeEngine.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mind/DynamicObjectGraph.java').exists()
assert (root/'src/main/java/dev/freakyfriday/mind/GoalSelectorState.java').exists()
scheduler_at=(resources/'META-INF/accesstransformer.cfg').read_text()
for scheduler_field in ('GoalSelector lockedFlags','GoalSelector disabledFlags','WrappedGoal isRunning'):
    assert scheduler_field in scheduler_at, f'missing scheduler access transformer: {scheduler_field}'
dynamic_runtime=(root/'src/main/java/dev/freakyfriday/mind/GoalMindRuntime.java').read_text()
assert 'DynamicObjectGraph.capture(roots, Goal[].class' in dynamic_runtime
assert 'body.targetSelector' in dynamic_runtime
assert 'nativeProfile(' not in dynamic_runtime
assert 'enum Profile' not in dynamic_runtime
assert 'net.minecraft.world.entity.animal.pig.Pig' not in dynamic_runtime
assert 'net.minecraft.world.entity.animal.cow.Cow' not in dynamic_runtime
assert (root/'src/main/java/dev/freakyfriday/core/CategorySchema.java').exists()
assert (root/'src/main/java/dev/freakyfriday/PortableAttributes.java').exists()
assert (root/'src/main/java/dev/freakyfriday/BookInteractions.java').exists()
assert 'NeoForge.EVENT_BUS.register(BookInteractions.class)' in (root/'src/main/java/dev/freakyfriday/FreakyFriday.java').read_text()
assert '[FFBOOK] EntityInteract event' in book_event_source
assert '[FFBOOK] item.interactLivingEntity' in book_item_source
assert 'System.out.println' in book_event_source
assert 'System.out.println' in book_item_source
assert 'freakyfriday.ci.bookInteractionTrace' in book_event_source
assert 'freakyfriday.ci.bookInteractionTrace' in book_item_source
assert 'freakyfriday.ci.bookInteractionTrace=true' in (root/'scripts/test-server-mixin.sh').read_text()
assert 'freakyfriday.ci.bookInteractionTrace=true' in (root/'scripts/test-connected-client-possession.sh').read_text()
packet_trace_source = (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
assert 'handleInteract packet player=' in packet_trace_source
assert 'packet.entityId()' in packet_trace_source
assert 'serverLevel.getEntityOrPart(packet.entityId())' in packet_trace_source
assert 'packet.hand()' in packet_trace_source
assert 'distanceToSqr(target)' in packet_trace_source
assert 'modBus.addListener(PortableAttributes::addToEntityTypes)' in (root/'src/main/java/dev/freakyfriday/FreakyFriday.java').read_text()
assert 'EntityAttributeModificationEvent' in (root/'src/main/java/dev/freakyfriday/PortableAttributes.java').read_text()
assert 'sanitizeValue' in (root/'src/main/java/dev/freakyfriday/AttributeCategorySwapper.java').read_text()
assert (root/'src/main/java/dev/freakyfriday/core/PermanentModifier.java').exists()
assert (root/'src/main/java/dev/freakyfriday/AttributeModifierTransfer.java').exists()
assert 'AttributeModifierTransfer.replace(' in (root/'src/main/java/dev/freakyfriday/AttributeCategorySwapper.java').read_text()
assert 'getPermanentModifiers()' in (root/'src/main/java/dev/freakyfriday/AttributeModifierTransfer.java').read_text()
assert 'addPermanentModifier' in (root/'src/main/java/dev/freakyfriday/AttributeModifierTransfer.java').read_text()
assert 'removeModifiers()' not in '\n'.join(line for line in (root/'src/main/java/dev/freakyfriday/AttributeModifierTransfer.java').read_text().splitlines() if not line.strip().startswith('*') and not line.strip().startswith('//'))
assert 'Category replacement was not exact' in (root/'src/main/java/dev/freakyfriday/core/CategoryExchange.java').read_text()
subprocess.run([sys.executable, str(root/'scripts/test-version-profiles.py')], cwd=root, check=True)
print('PASS: resources, metadata, 26.2 mixin registration, and AI host hook source wiring')
print('NOT TESTED HERE: real NeoForge build/integrated/dedicated server runtime. Run scripts/build_doctor.py separately.')

ai_bridge = (root/'src/main/java/dev/freakyfriday/mixin/LivingEntityAiStepBodyBridgeMixin.java').read_text()
assert '@WrapOperation' in ai_bridge
assert 'physicalBody instanceof ServerPlayer' in ai_bridge
assert 'playerMindXxa' in ai_bridge and 'npcMindXxa' in ai_bridge
assert 'freakyfriday$invokeMobAiStep' in ai_bridge
assert 'skipMobTravelForPlayerRecipient' in ai_bridge
assert 'keepNpcAxesOnServerPlayer' in ai_bridge
assert 'player.xxa = (float) (npcMindXxa / npcIntentLength)' in ai_bridge
assert 'player.yya = (float) (npcMindYya / npcIntentLength)' in ai_bridge
assert 'player.zza = (float) (npcMindZza / npcIntentLength)' in ai_bridge
assert 'original.call(physicalBody)' in ai_bridge

assert 'originalNpcNoGravity' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
debug_player_source = (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
debug_stop_source = debug_player_source[debug_player_source.index('public static String stop()'):debug_player_source.index('private static double verifyChickenTemptationDrivesZombie')]
assert 'account.connection.player == account' in debug_stop_source
assert 'player.connection.player' not in debug_stop_source
assert 'account.connection.disconnect' in debug_stop_source
assert 'LAST_CONTROLLER_MOVEMENT_ATTRIBUTE' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'LAST_PLAYER_MOVEMENT_ATTRIBUTE' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()

assert 'npcIntentLength' in ai_bridge
assert 'npcMindXxa / npcIntentLength' in ai_bridge and 'npcMindZza / npcIntentLength' in ai_bridge

assert 'playerBodyRot=' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'new ServerPlayer(' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert (root/'src/main/java/dev/freakyfriday/mind/BodyInventoryRegistry.java').exists()
assert 'surrogate.doTick()' in (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
assert 'level.removePlayerImmediately(account' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'account.getUUID().equals(surrogate.getUUID())' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'connection.player != account' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'BodyInventoryRegistry.syncFromAccount' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'alignBodyFacing(' not in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'clearOutgoingMovementIntent(first)' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'clearOutgoingMovementIntent(second)' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
host_registry_reset = (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'body.getNavigation().stop()' in host_registry_reset
assert 'body.getMoveControl().setWait()' in host_registry_reset
assert 'freakyfriday$setPendingJump(false)' in host_registry_reset
assert 'body.setJumping(false)' in host_registry_reset
assert 'freakyfriday$setLookAtCooldown(0)' in host_registry_reset
assert 'body.setSpeed(0.0F)' in host_registry_reset
assert 'body.setDeltaMovement(0.0, velocity.y, 0.0);' not in host_registry_reset
assert 'Do not change getDeltaMovement()' in host_registry_reset
assert 'chickenVelocityBeforeExchange' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
velocity_fixture = (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'Resolved physical velocity changed across controller exchange' in velocity_fixture
assert 'chickenVelocityAfterExchange.x - chickenVelocityBeforeExchange.x' in velocity_fixture
assert 'chickenVelocityAfterExchange.y - chickenVelocityBeforeExchange.y' in velocity_fixture
assert 'chickenVelocityAfterExchange.z - chickenVelocityBeforeExchange.z' in velocity_fixture
assert 'zombieVelocityAfterExchange.x - zombieVelocityBeforeExchange.x' in velocity_fixture
assert 'zombieVelocityAfterExchange.y - zombieVelocityBeforeExchange.y' in velocity_fixture
assert 'zombieVelocityAfterExchange.z - zombieVelocityBeforeExchange.z' in velocity_fixture
velocity_reset_marker = velocity_fixture.index('// The assertion above proves that exchange preserves each body\'s')
assert velocity_fixture.index('Resolved physical velocity changed across controller exchange') < velocity_reset_marker
velocity_reset = velocity_fixture.index('chickenMind.setDeltaMovement(Vec3.ZERO)', velocity_reset_marker)
assert velocity_reset_marker < velocity_reset
assert velocity_reset < velocity_fixture.index('for (int tick = 0; tick < 100; tick++)', velocity_reset)
assert velocity_fixture.index('zombieBody.setDeltaMovement(Vec3.ZERO)', velocity_reset) > velocity_reset
assert '+ " originalAccountRestored=" + originalRestored' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'exchangeMobControllers(first, second);' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'Outgoing movement axes leaked across exchange' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
inventory_source = (root/'src/main/java/dev/freakyfriday/mind/BodyInventoryRegistry.java').read_text()
debug_possession = (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'accountViewMatchesBody' in inventory_source
assert 'ItemStack.matches(view.getItem(selected)' in inventory_source
assert 'BodyInventoryRegistry.accountViewMatchesBody(npc, session.account())' in debug_possession
assert 'session.account().getInventory().getItem(0).isEmpty()' not in debug_possession

assert 'nativeBodyFacingState(zombieBody)' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert ', moveControlFacing=' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()


server_smoke = (root/'scripts/test-server-mixin.sh').read_text()
assert 'world_delta >= minimum_ticks and min(entity_deltas) >= minimum_ticks' in server_smoke
assert '(0, 1, "Villager mind on Zombie body")' in server_smoke
assert '(1, 0, "Zombie mind on Villager body")' in server_smoke
assert 'controller_delta[controller_index] != entity_delta[body_index]' in server_smoke
ff_commands = (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'Commands.literal("debug-ai-test-pair-status")' in ff_commands
assert 'aiTestPairStatus(first) + " || " + aiTestPairStatus(second)' in ff_commands
assert 'freakyfriday debug-ai-test-pair-status' in server_smoke
assert 'parse_ai_sample(parts[0], include_traces=False)' in server_smoke
assert 'pair[0]["worldTick"] != pair[1]["worldTick"]' in server_smoke
assert 'command("forceload add -16 -16 64 32")' in server_smoke
assert r'rf"\b{name}=(-?[0-9]+)"' in server_smoke
assert r'rf"\b{name}=(-?[0-9]+(?:\.[0-9]+)?)"' in server_smoke
assert r'r"\bmoveFacingFirstInvalid=([^ ]+)"' in server_smoke
assert 'expected_physical = entity_delta[index] if reciprocal_swap else 0' in server_smoke
assert 'reciprocal_swap=True' in server_smoke
assert 'reciprocal_swap=False' in server_smoke
assert 'abs(zombie_body_delta) > 0.15' not in server_smoke
assert 'abs(villager_reverse_delta) > 0.15' not in server_smoke

assert 'recordLookControlState' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'nativeLookControlState' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'recordLookControlState' in (root/'src/main/java/dev/freakyfriday/mixin/LookControlBodyContextMixin.java').read_text()
assert (root/'src/main/java/dev/freakyfriday/mixin/MoveControlBodyContextMixin.java').exists()
assert 'MoveControlBodyContextMixin' in mixin_config['mixins']
synthetic_move_control = (root/'scripts/test-minecraft-stubs.py').read_text()
assert 'shouldObserveMoveControl(Mob owner)' in synthetic_move_control
assert 'recordMoveControlFacing(Mob owner,double wantedX,double wantedZ,boolean waypointWasActive,String operationAtTickStart)' in synthetic_move_control
assert 'recordMoveControlState' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'recordMoveControlFacing' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'shouldObserveMoveControl' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert '"MOVE_TO".equals(operationAtTickStart)' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'freakyfriday$readOperationAtTickStart' in (root/'src/main/java/dev/freakyfriday/mixin/MoveControlBodyContextMixin.java').read_text()
assert '"MOVE_TO".equals(this.freakyfriday$operationAtTickStart)' in (root/'src/main/java/dev/freakyfriday/mixin/MoveControlBodyContextMixin.java').read_text()
assert 'NATIVE_MOVE_CONTROL_FACING_FIRST_INVALID' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'nativeMoveControlFacingFirstInvalidState' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'moveControlFacingFirstInvalid=' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'nativeMoveControlFacingValid' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'freakyfriday$waypointWasActiveAtTickStart' in (root/'src/main/java/dev/freakyfriday/mixin/MoveControlBodyContextMixin.java').read_text()

assert 'nativeMoveControlState' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'recordMovementTranslation' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
mob_server_ai = (root/'src/main/java/dev/freakyfriday/mixin/MobServerAiStepMixin.java').read_text()
assert 'recordControllerMovement(controller)' in mob_server_ai
assert 'physicalBody.yHeadRot = headAfter' in mob_server_ai
assert 'LivingEntity.travel:input' in (root/'src/main/java/dev/freakyfriday/mixin/LivingEntityAiStepBodyBridgeMixin.java').read_text()
assert 'recordEntityMoveTranslation' in (root/'src/main/java/dev/freakyfriday/mixin/EntityBodyContextMixin.java').read_text()
assert 'nativeEntityMoveTranslationState' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert ', entityMove=' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()

assert ', travel=' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()









rotation_accessor = (root/'src/main/java/dev/freakyfriday/mixin/EntityRotationAccessor.java').read_text()
assert '@Accessor("yRot")' in rotation_accessor and 'freakyfriday$setRawYaw' in rotation_accessor
assert 'freakyfriday$setRawPitch(pitchAfter)' in mob_server_ai
assert 'freakyfriday$rotationCaptureActive = false' in mob_server_ai
assert 'originalYaw' in (root/'src/main/java/dev/freakyfriday/mixin/MobAiStepBodyOwnershipMixin.java').read_text()
assert 'baselineChickenPlayerPath' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'baselineZombiePlayerPath' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'recordNativeGoalState' in (root/'src/main/java/dev/freakyfriday/mixin/MobServerAiStepMixin.java').read_text()
assert 'getAvailableGoals()' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'selector.disabledFlags' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'selector.lockedFlags.entrySet()' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
synthetic_harness = (root/'scripts/test-minecraft-stubs.py').read_text()
assert "isNativeGoalWatchEnabled(Mob controller)" in synthetic_harness
assert "recordNativeGoalState(Mob controller,String kind,GoalSelector selector)" in synthetic_harness
assert "'org/spongepowered/asm/mixin/Final.java'" in synthetic_harness
assert "'net/minecraft/world/entity/ai/goal/GoalSelector.java'" in synthetic_harness
assert 'chickenMind.tick();' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'chickenMind.setNoGravity(false)' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'for (int x = 98; x <= 120; x++)' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'chickenMind.setPos(116.5, 64.0, 2.5)' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
packet_possession = (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
assert 'method = "tickPlayer"' in packet_possession
assert 'ServerPlayer;doTick()V' in packet_possession
assert 'surrogate.doTick()' in packet_possession
assert 'PlayerListPossessionMixin' in mixin_config['mixins']
assert 'EntityRemovalInvoker' in mixin_config['mixins']
assert 'ServerPlayerSurrogateInventoryMixin' in mixin_config['mixins']
assert (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerSurrogateInventoryMixin.java').exists()
assert 'InventoryScreenPossessionPreviewMixin' in mixin_config['client']
for probe_mixin in ('ClientGameLoadProbeMixin','QuickPlayConnectProbeMixin','QuickPlayConnectScreenProbeMixin'):
    assert probe_mixin in mixin_config['client'], f'CI Quick Play probe not registered: {probe_mixin}'
    assert (root/f'src/main/java/dev/freakyfriday/mixin/{probe_mixin}.java').exists()
probe_sources = '\\n'.join((root/f'src/main/java/dev/freakyfriday/mixin/{name}.java').read_text()
                            for name in ('ClientGameLoadProbeMixin','QuickPlayConnectProbeMixin','QuickPlayConnectScreenProbeMixin'))
stub_harness = (root/'scripts/test-minecraft-stubs.py').read_text()
for client_probe in ('ClientGameLoadProbeMixin.java','QuickPlayConnectProbeMixin.java',
                     'QuickPlayConnectScreenProbeMixin.java'):
    assert client_probe in stub_harness and 'real_api_only' in stub_harness

for marker in ('onGameLoadFinished','QuickPlay.connect','ConnectScreen.startConnecting',
               'freakyfriday.ci.connectedClientTest','[FreakyFriday CI]'):
    assert marker in probe_sources, f'Quick Play probe missing diagnostic marker: {marker}'
assert 'MeleeAttackGoalProbeMixin' in mixin_config['mixins']
assert 'BrainBehaviorRegistryAccessMixin' in mixin_config['mixins']
assert 'MoveToTargetSinkStateAccessMixin' in mixin_config['mixins']
assert 'PathNavigationOwnerAccessMixin' in mixin_config['mixins']
assert 'MoveToTargetSinkPathProbeMixin' in mixin_config['mixins']
path_owner_source = (root/'src/main/java/dev/freakyfriday/mixin/PathNavigationOwnerAccessMixin.java').read_text()
path_probe_source = (root/'src/main/java/dev/freakyfriday/mixin/MoveToTargetSinkPathProbeMixin.java').read_text()
assert '@Accessor("mob")' in path_owner_source
assert 'navigationOwnerIsPhysicalBody=' in path_probe_source
assert 'navigationIsPhysicalBodyNavigation=' in path_probe_source
assert 'path.canReach()' in path_probe_source
assert 'freakyfriday.ci.brainNavigationTrace' in path_probe_source
brain_behavior_accessor = (root/'src/main/java/dev/freakyfriday/mixin/BrainBehaviorRegistryAccessMixin.java').read_text()
move_sink_accessor = (root/'src/main/java/dev/freakyfriday/mixin/MoveToTargetSinkStateAccessMixin.java').read_text()
assert '@Accessor("availableBehaviorsByPriority")' in brain_behavior_accessor
assert '@Accessor("remainingCooldown")' in move_sink_accessor
assert '@Accessor("path")' in move_sink_accessor
assert '@Accessor("lastTargetPos")' in move_sink_accessor
registry_source = (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert '((Brain) brain).stopAll((ServerLevel) controller.level(), controller);' in registry_source
assert 'sink.freakyfriday$setRemainingCooldown(0)' in registry_source
assert 'sink.freakyfriday$setPath(null)' in registry_source
assert 'sink.freakyfriday$setLastTargetPos(null)' in registry_source
assert 'brainMoveTargetSinkCooldowns=' in (root/'src/main/java/dev/freakyfriday/FFCommands.java').read_text()
assert 'assert_move_target_sink_cooldowns_zero' in server_test
packet_source = (root/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
assert 'PacketUtils.ensureRunningOnSameThread(packet' in packet_source
assert 'this.player.getItemInHand(packet.hand())' in packet_source
assert 'target instanceof net.minecraft.world.entity.LivingEntity living' in packet_source
assert 'serverLevel.getWorldBorder().isWithinBounds(target.blockPosition())' in packet_source
assert 'this.player.isWithinEntityInteractionRange(target.getBoundingBox(), 3.0D)' in packet_source
assert 'MindSwapSessions.selectFromInteraction(this.player, living)' in packet_source
assert '[FFBOOK] handleInteract selected target=' in packet_source
context_source = (root/'src/main/java/dev/freakyfriday/mind/MindBodyContext.java').read_text()
assert 'currentPhysicalBody()' in context_source
assert 'currentController()' in context_source
context_test = (root/'src/test/java/dev/freakyfriday/mind/MindBodyContextSelfTest.java').read_text()
assert 'top-level current body is B' in context_test
assert 'nested context exposes body A' in context_test
assert 'closing nested scope restores outer physical body' in context_test
body_query_mixin = (root/'src/main/java/dev/freakyfriday/mixin/LevelEntityQueryBodyIdentityMixin.java').read_text()
assert 'LevelEntityQueryBodyIdentityMixin' in mixin_config['mixins']
assert 'MindBodyContext.currentPhysicalBody()' in body_query_mixin
assert 'entity == currentBody' in body_query_mixin
assert 'getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;' in body_query_mixin
assert 'getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;' in body_query_mixin
assert '@Mixin(Level.class)' in body_query_mixin
assert 'EntityTypeTest<Entity, T>' in body_query_mixin
assert 'getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;' in body_query_mixin
assert 'getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;' in body_query_mixin
assert 'net.minecraft.world.level.Level' in bytecode_audit
assert 'net.minecraft.world.level.entity.EntityTypeTest' in bytecode_audit
for query_class in (
    'net.minecraft.world.level.LevelAccessor',
    'net.minecraft.world.level.EntityGetter',
    'net.minecraft.world.entity.ai.sensing.Sensor',
    'net.minecraft.world.entity.ai.sensing.VillagerHostilesSensor',
    'net.minecraft.world.entity.ai.behavior.VillagerPanicTrigger',
    'net.minecraft.world.entity.ai.behavior.SetWalkTargetAwayFrom'
):
    assert query_class in bytecode_audit
assert 'physicalBody.position().subtract(positionBeforeControllerTick)' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'recordBodyFacing' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'recordBodyFacing(\n                physicalBody, physicalBody, physicalBody.position().subtract(positionBeforeTick))' in (root/'src/main/java/dev/freakyfriday/mind/MindHostRegistry.java').read_text()
assert 'nativeBodyFacingState' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'nativeBodyFacingValid' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
body_facing = (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'NATIVE_BODY_FACING_LATEST_DOT.put(controllerId, facingDot)' in body_facing
assert 'NATIVE_BODY_FACING_LATEST_DOT.remove(id)' in body_facing
assert 'latestDot != null && latestDot >= 0.90' in body_facing
assert 'NATIVE_BODY_FACING_INVALID' not in body_facing
assert 'lastEndReason' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'PlayerList.remove(account)' in (root/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()

assert 'zombieControllerFacingValid' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()



assert 'lastCanUseCheck' in (root/'src/main/java/dev/freakyfriday/mixin/MeleeAttackGoalProbeMixin.java').read_text()
assert 'recordMeleeGoalProbe' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()
assert 'levelData.setGameTime(originalGameTime + tick + 1)' in (root/'src/main/java/dev/freakyfriday/mind/DebugPlayerPossession.java').read_text()

