package dev.freakyfriday.mind;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/**
 * Operator-only 26.2 live-server fixture. Uses a real ServerPlayer registered
 * through PlayerList with an embedded connection; the player's normal entity
 * tick is then driven by the server rather than being called by this fixture.
 */
public final class DebugPlayerPossession {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static volatile float LAST_CONTROLLER_XXA;
    private static volatile float LAST_CONTROLLER_YYA;
    private static volatile float LAST_CONTROLLER_ZZA;
    private static volatile boolean LAST_MOVE_HAS_WANTED;
    private static volatile double LAST_MOVE_WANTED_X;
    private static volatile double LAST_MOVE_WANTED_Y;
    private static volatile double LAST_MOVE_WANTED_Z;
    private static volatile Vec3 LAST_PHYSICAL_PLAYER_VELOCITY = Vec3.ZERO;
    private static volatile float LAST_CONTROLLER_SPEED;
    private static volatile double LAST_CONTROLLER_MOVEMENT_ATTRIBUTE;
    private static volatile double LAST_MOVE_SPEED_MODIFIER;
    private static volatile float LAST_PLAYER_SPEED;
    private static volatile double LAST_PLAYER_MOVEMENT_ATTRIBUTE;

    private DebugPlayerPossession() {}

    private record Session(ServerPlayer player, Mob npcBody, boolean originalNpcNoGravity,
            Vec3 originalPlayerPosition, Vec3 originalNpcPosition) {}

    public static String start(MinecraftServer server, ServerLevel level, Mob npcBody) {
        if (server == null || level == null || npcBody == null)
            return "A server, level and NPC body are required.";
        if (npcBody.level() != level || !npcBody.isAlive())
            return "The NPC body must be alive and in the command source's dimension.";
        if (!SESSIONS.isEmpty())
            return "A debug ServerPlayer possession fixture is already active; end it first.";

        boolean aiCounterStarted = false;
        boolean originalNpcNoGravity = npcBody.isNoGravity();
        UUID profileId = UUID.randomUUID();
        String profileName = "FFPossess" + profileId.toString().substring(0, 8);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
            new GameProfile(profileId, profileName), false);
        ServerPlayer player = new ServerPlayer(
            server, level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void tick() {
                super.tick();
                player.resetLastActionTime();
            }

            @Override
            public boolean isMemoryConnection() {
                return true;
            }

            @Override
            public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
                super.send(packet, listener, flush);
                if (packet instanceof ClientboundKeepAlivePacket keepAlive) {
                    player.connection.handleKeepAlive(
                        new ServerboundKeepAlivePacket(keepAlive.getId()));
                }
            }
        };

        try {
            // Match NeoForge 26.2's ExtendedGameTestHelper ticking mock-player
            // connection so keep-alive and chunk-batch state stay valid.
            new EmbeddedChannel(connection);
            net.neoforged.neoforge.network.registration.NetworkRegistry
                .configureMockConnection(connection);
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            server.getConnection().getConnections().add(connection);
            // Start this live fixture in Creative, matching the reported
            // possession scenario where changing back to Survival exposed
            // camera/input ownership leaks.
            player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);

            // Keep the account body spatially separate and stationary. The
            // NPC physical body is the one driven by captured digital input.
            player.setNoGravity(true);
            // Make the movement regression deterministic: yaw zero faces +Z,
            // so a forward input must move the physical Mob toward +Z, not -Z.
            npcBody.setYRot(0.0F);
            npcBody.setYHeadRot(0.0F);
            npcBody.setYBodyRot(0.0F);
            player.snapTo(npcBody.getX() + 8.0, npcBody.getY(), npcBody.getZ() + 8.0,
                0.0F, 0.0F);
            player.connection.chunkSender.sendNextChunks(player);
            player.connection.chunkSender.onChunkBatchReceivedByClient(64.0f);
            player.connection.markClientLoaded();
            // Keep the fixture Mob inside the ticking test area while the two
            npcBody.setNoGravity(true);
            npcBody.setDeltaMovement(0.0, 0.0, 0.0);
            npcBody.setOnGround(true);

            Vec3 accountStart = player.position();
            Vec3 npcStart = npcBody.position();
            // Give the Bat a deterministic original resting state so the
            // possession cleanup assertion can prove it restores both flags.
            if (npcBody instanceof Bat bat) bat.setResting(true);

            // Exercise the same transaction entry point called by the
            // two-click book workflow, not a test-only possession shortcut.
            String exchangeFailure = MindExchangeRuntime.exchange(player, npcBody);
            if (exchangeFailure != null) {
                throw new IllegalStateException(exchangeFailure);
            }

            // Reproduce the user's Creative -> Survival transition while the
            // account is actually possessing the NPC. Ownership must remain a
            // single bijection and the camera must stay attached to the NPC.
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            PlayerPossessionState.validateOrEnd(player);
            if (!PlayerPossessionState.isActive(player)
                    || player.getCamera() != npcBody
                    || !MindBodyBindings.controllerForBody(player.getUUID()).equals(npcBody.getUUID())
                    || !MindBodyBindings.controllerForBody(npcBody.getUUID()).equals(player.getUUID())) {
                throw new IllegalStateException(
                    "Creative-to-Survival transition broke possession camera or controller ownership");
            }

            // Simulate vanilla resetting the camera during a game-mode change.
            // Input must stop targeting the NPC while the account camera is
            // elsewhere, then possession validation must restore the NPC view.
            player.setCamera(player);
            if (PlayerPossessionState.isPlayerControlledBody(npcBody)) {
                throw new IllegalStateException("NPC continued accepting player input after camera returned to account body");
            }
            PlayerPossessionState.validateOrEnd(player);
            if (player.getCamera() != npcBody
                    || !PlayerPossessionState.isPlayerControlledBody(npcBody)) {
                throw new IllegalStateException("Active possession did not restore its NPC camera after a vanilla camera reset");
            }

            // Live-server assertions for the two regressions reported by the
            // user: the controller's LookControl must
            // rotate the recipient ServerPlayer body, and the controller must
            // never attack itself through its borrowed physical body.
            float playerHeadBefore = player.yHeadRot;
            float controllerHeadBefore = npcBody.yHeadRot;
            float desiredHeadYaw = playerHeadBefore + 70.0F;
            double radians = desiredHeadYaw * (Math.PI / 180.0);
            double lookX = player.getX() - Math.sin(radians) * 10.0;
            double lookZ = player.getZ() + Math.cos(radians) * 10.0;
            try (MindBodyContext.Scope ignored = MindBodyContext.bind(npcBody, player)) {
                npcBody.getLookControl().setLookAt(
                    lookX, player.getEyeY(), lookZ, 180.0F, 180.0F);
                // Execute the controller's native AI phase while its body
                // context is active. serverAiStep RETURN runs LookControl and
                // the explicit native tickHeadTurn phase before asserting yaw.
                for (int headTick = 0; headTick < 5; headTick++) {
                    npcBody.aiStep();
                }
                npcBody.setTarget(player);
                if (npcBody.getTargetUnchecked() != null || npcBody.canAttack(player)) {
                    throw new IllegalStateException(
                        "NPC controller still considers its own borrowed Player body an attack target");
                }
                // Exercise the actual attack helper too, not only target
                // selection. A stale/retained target must never be able to
                // damage the authenticated account body directly.
                if (PlayerBodyActions.attack(npcBody, player)) {
                    throw new IllegalStateException(
                        "NPC controller physically attacked its own borrowed ServerPlayer body");
                }
                if (PlayerBodyActions.attack(npcBody, npcBody)) {
                    throw new IllegalStateException(
                        "NPC controller physically attacked its own native Mob host");
                }
            }
            float headDelta = Math.abs(net.minecraft.util.Mth.wrapDegrees(
                player.yHeadRot - playerHeadBefore));
            if (headDelta < 1.0F) {
                throw new IllegalStateException(
                    "Native head-turn phase did not rotate the physical Player body's head; delta=" + headDelta +
                    ", playerHead=" + playerHeadBefore + "->" + player.yHeadRot +
                    ", playerBodyYaw=" + player.getYRot() +
                    ", playerBodyRot=" + player.yBodyRot +
                    ", controllerHead=" + controllerHeadBefore + "->" + npcBody.yHeadRot +
                    ", controllerYaw=" + npcBody.getYRot() +
                    ", target=" + vector(new Vec3(lookX, player.getEyeY(), lookZ)));
            }
            float controllerHeadDelta = net.minecraft.util.Mth.wrapDegrees(
                npcBody.yHeadRot - controllerHeadBefore);
            if (Math.abs(controllerHeadDelta) > 1.0F) {
                throw new IllegalStateException(
                    "Native head-turn phase changed controller-host head rotation instead of the physical body's head; " +
                    "physicalHead=" + playerHeadBefore + "->" + player.yHeadRot +
                    ", controllerHead=" + controllerHeadBefore + "->" + npcBody.yHeadRot +
                    ", headDelta=" + headDelta + ", controllerDelta=" + controllerHeadDelta);
            }

            // Player mind must still be able to attack its original physical body.
            if (npcBody.getType() == EntityTypes.ZOMBIE) {
                verifyPlayerCanAttackOriginalBody(npcBody, player);
            }

            // Exercise the real 26.2 packet handlers, not just the input bridge.
            verifyServerboundInputRouting(player, npcBody);

            double mobMindForwardProgress = verifyChickenTemptationDrivesZombie(level, player);

            // Player mind -> NPC body and NPC mind -> Player body must both move.
            // Give the NPC controller a native MoveControl target for the
            // ServerPlayer body; natural ticks must move the Player body.
            if (!(npcBody instanceof Bat)) {
                npcBody.getNavigation().stop();
                npcBody.getMoveControl().setWantedPosition(
                    player.getX() + 6.0, player.getY(), player.getZ(), 1.0);
            }

            MindHostRegistry.startDebugAiPhaseCounter(npcBody);
            aiCounterStarted = true;
            boolean batFlightProbe = npcBody.getType() == EntityTypes.BAT;
            PlayerInputBridge.capture(player, batFlightProbe
                ? new Input(true, false, false, false, true, false, false)
                : new Input(true, false, false, false, false, false, false));
            SESSIONS.put(player.getUUID(),
                new Session(player, npcBody, originalNpcNoGravity, accountStart, npcStart));
            return "DEBUG ServerPlayer possession started: player=" + player.getUUID()
                + " npc=" + npcBody.getUUID()
                + " camera=" + player.getCamera().getUUID()
                + " mobMindForwardProgress=" + String.format(java.util.Locale.ROOT, "%.3f", mobMindForwardProgress)
                + ". Natural server ticks will now drive both bodies.";
        } catch (RuntimeException failure) {
            if (aiCounterStarted) MindHostRegistry.stopDebugAiPhaseCounter(npcBody);
            PlayerPossessionState.end(player);
            npcBody.setNoGravity(originalNpcNoGravity);
            if (player.connection != null) {
                player.connection.disconnect(Component.literal("Freaky Friday debug fixture setup failed"));
            } else {
                connection.disconnect(Component.literal("Freaky Friday debug fixture setup failed"));
            }
            return "DEBUG ServerPlayer fixture failed: " + safeMessage(failure);
        }
    }

    /**
     * Exercises the actual 26.2 ServerGamePacketListenerImpl handlers through
     * the embedded ServerPlayer connection. A forged client position must be
     * ignored; only the rotation and seven digital input values are routed to
     * the possessed NPC body.
     */
    private static void verifyPlayerCanAttackOriginalBody(Mob playerDrivenBody, ServerPlayer originalBody) {
        Vec3 originalPosition = originalBody.position();
        float originalYaw = originalBody.getYRot();
        float originalPitch = originalBody.getXRot();
        float originalHealth = originalBody.getHealth();
        originalBody.snapTo(playerDrivenBody.getX() + 1.0, playerDrivenBody.getY(),
            playerDrivenBody.getZ(), playerDrivenBody.getYRot(), 0.0F);
        boolean targetAlive = originalBody.isAlive();
        boolean allowed = playerDrivenBody.canAttack(originalBody);
        boolean inRange = playerDrivenBody.isWithinMeleeAttackRange(originalBody);
        boolean visible = playerDrivenBody.hasLineOfSight(originalBody);
        double distance = playerDrivenBody.distanceTo(originalBody);
        boolean hit = PlayerBodyActions.attack(playerDrivenBody, originalBody);
        originalBody.setHealth(originalHealth);
        originalBody.setDeltaMovement(Vec3.ZERO);
        originalBody.snapTo(originalPosition.x, originalPosition.y, originalPosition.z,
            originalYaw, originalPitch);
        if (!hit) {
            throw new IllegalStateException(
                "Player-controlled Mob could not attack the original ServerPlayer body; " +
                "targetAlive=" + targetAlive + ", canAttack=" + allowed +
                ", inRange=" + inRange + ", lineOfSight=" + visible +
                ", distance=" + distance + ", mobPos=" + playerDrivenBody.position() +
                ", playerPos=" + originalPosition);
        }
    }
    private static void verifyServerboundInputRouting(ServerPlayer player, Mob npcBody) {
        Vec3 accountPositionBefore = player.position();
        float accountYawBefore = player.getYRot();
        float accountPitchBefore = player.getXRot();

        float expectedYaw = 123.0F;
        float expectedPitch = -17.0F;
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(
            player.getX() + 128.0,
            player.getY() + 64.0,
            player.getZ() - 128.0,
            expectedYaw,
            expectedPitch,
            true,
            false
        ));
        PlayerInputBridge.applyMovementInput(npcBody);

        float npcYawError = Math.abs(net.minecraft.util.Mth.wrapDegrees(
            npcBody.getYRot() - expectedYaw));
        float npcHeadError = Math.abs(net.minecraft.util.Mth.wrapDegrees(
            npcBody.yHeadRot - expectedYaw));
        float npcBodyYawError = Math.abs(net.minecraft.util.Mth.wrapDegrees(
            npcBody.yBodyRot - expectedYaw));
        float npcPitchError = Math.abs(npcBody.getXRot() - expectedPitch);
        double accountPositionDrift = player.position().distanceTo(accountPositionBefore);
        float accountYawDrift = Math.abs(net.minecraft.util.Mth.wrapDegrees(
            player.getYRot() - accountYawBefore));
        float accountPitchDrift = Math.abs(player.getXRot() - accountPitchBefore);
        if (npcYawError > 1.0F || npcHeadError > 1.0F
                || npcBodyYawError > 1.0F || npcPitchError > 1.0F
                || accountPositionDrift > 1.0E-6
                || accountYawDrift > 1.0F || accountPitchDrift > 1.0F) {
            throw new IllegalStateException(
                "Serverbound movement packet did not route look exclusively to the NPC body; " +
                "npcYaw=" + npcBody.getYRot() +
                ", npcHead=" + npcBody.yHeadRot +
                ", npcBodyYaw=" + npcBody.yBodyRot +
                ", npcPitch=" + npcBody.getXRot() +
                ", playerPositionDrift=" + accountPositionDrift +
                ", playerYawDrift=" + accountYawDrift +
                ", playerPitchDrift=" + accountPitchDrift);
        }

        verifyInputIntent(player,
            new Input(true, false, false, false, false, false, false),
            new Vec3(0.0, 0.0, 1.0), "forward");
        verifyInputIntent(player,
            new Input(false, true, false, false, false, false, false),
            new Vec3(0.0, 0.0, -1.0), "backward");
        verifyInputIntent(player,
            new Input(false, false, true, false, false, false, false),
            new Vec3(1.0, 0.0, 0.0), "left");
        verifyInputIntent(player,
            new Input(false, false, false, true, false, false, false),
            new Vec3(-1.0, 0.0, 0.0), "right");
        verifyInputIntent(player,
            new Input(true, false, true, false, false, false, false),
            new Vec3(Math.sqrt(0.5), 0.0, Math.sqrt(0.5)), "forward-left diagonal");

        // Leave the fixture in its deterministic +Z forward-drive state.
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(
            player.getX(), player.getY(), player.getZ(), 0.0F, 0.0F, true, false));
        player.connection.handlePlayerInput(new ServerboundPlayerInputPacket(
            new Input(true, false, false, false, false, false, false)));
        PlayerInputBridge.applyMovementInput(npcBody);
    }

    private static void verifyInputIntent(ServerPlayer player, Input input,
            Vec3 expected, String label) {
        player.connection.handlePlayerInput(new ServerboundPlayerInputPacket(input));
        Vec3 actual = PlayerInputBridge.movementIntent(player);
        if (actual.distanceTo(expected) > 1.0E-3) {
            throw new IllegalStateException(
                "Serverbound player input was routed with reversed or incorrect " + label +
                " direction; expected=" + expected + ", actual=" + actual);
        }
    }

    /** Reissues the synthetic MoveControl target to model a navigation goal over time. */
    public static void refreshControllerMovementProbe(Mob controller) {
        Session session = SESSIONS.values().stream().findFirst().orElse(null);
        if (session == null || controller != session.npcBody() || controller instanceof Bat) return;
        ServerPlayer player = session.player();
        controller.getMoveControl().setWantedPosition(
            player.getX() + 6.0, player.getY(), player.getZ(), 1.0);
    }
    /** Debug-only snapshot taken after the NPC controller's native serverAiStep. */
    public static void recordControllerMovement(Mob controller) {
        Session session = SESSIONS.values().stream().findFirst().orElse(null);
        if (session == null || controller != session.npcBody()) return;
        LAST_CONTROLLER_XXA = controller.xxa;
        LAST_CONTROLLER_YYA = controller.yya;
        LAST_CONTROLLER_ZZA = controller.zza;
        var moveControl = controller.getMoveControl();
        LAST_MOVE_HAS_WANTED = moveControl.hasWanted();
        LAST_MOVE_WANTED_X = moveControl.getWantedX();
        LAST_MOVE_WANTED_Y = moveControl.getWantedY();
        LAST_MOVE_WANTED_Z = moveControl.getWantedZ();
        LAST_PHYSICAL_PLAYER_VELOCITY = session.player().getDeltaMovement();
        LAST_CONTROLLER_SPEED = controller.getSpeed();
        LAST_CONTROLLER_MOVEMENT_ATTRIBUTE = controller.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        LAST_MOVE_SPEED_MODIFIER = moveControl.getSpeedModifier();
        LAST_PLAYER_SPEED = session.player().getSpeed();
        LAST_PLAYER_MOVEMENT_ATTRIBUTE = session.player().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
    }
    public static String status() {
        Session session = SESSIONS.values().stream().findFirst().orElse(null);
        if (session == null) return "DEBUG no ServerPlayer possession fixture is active.";
        ServerPlayer player = session.player();
        Mob npc = session.npcBody();
        Vec3 playerNow = player.position();
        Vec3 npcNow = npc.position();
        UUID cameraId = player.getCamera().getUUID();
        double npcForwardDelta = npcNow.z - session.originalNpcPosition().z;
        return "DEBUG ServerPlayer possession active=" + PlayerPossessionState.isActive(player)
            + " player=" + player.getUUID()
            + " npc=" + npc.getUUID()
            + " camera=" + cameraId
            + " cameraMatchesNpc=" + cameraId.equals(npc.getUUID())
            + " playerDelta=" + distance(session.originalPlayerPosition(), playerNow)
            + " playerTakeoverProgress=" + (playerNow.x - session.originalPlayerPosition().x)
            + " npcDelta=" + distance(session.originalNpcPosition(), npcNow)
            + " npcForwardDelta=" + npcForwardDelta
            + " npcYDelta=" + (npcNow.y - session.originalNpcPosition().y)
            + " npcNoGravity=" + npc.isNoGravity()
            + " npcResting=" + (npc instanceof Bat bat ? bat.isResting() : "n/a")
            + " playerPos=" + vector(playerNow)
            + " npcPos=" + vector(npcNow)
            + " playerTicks=" + player.tickCount
            + " npcTicks=" + npc.tickCount
            + " npcAiPhases=" + MindHostRegistry.debugAiPhaseCount(npc)
            + " playerHeadYaw=" + String.format(java.util.Locale.ROOT, "%.2f", player.yHeadRot)
            + " npcHeadYaw=" + String.format(java.util.Locale.ROOT, "%.2f", npc.yHeadRot)
            + " controllerAxes=" + String.format(java.util.Locale.ROOT, "%.3f,%.3f,%.3f",
                LAST_CONTROLLER_XXA, LAST_CONTROLLER_YYA, LAST_CONTROLLER_ZZA)
            + " moveHasWanted=" + LAST_MOVE_HAS_WANTED
            + " moveWanted=" + vector(new Vec3(LAST_MOVE_WANTED_X, LAST_MOVE_WANTED_Y, LAST_MOVE_WANTED_Z))
            + " playerVelocity=" + vector(LAST_PHYSICAL_PLAYER_VELOCITY)
            + " controllerSpeed=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_CONTROLLER_SPEED)
            + " controllerMovementAttr=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_CONTROLLER_MOVEMENT_ATTRIBUTE)
            + " moveSpeedModifier=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_MOVE_SPEED_MODIFIER)
            + " playerSpeed=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_PLAYER_SPEED)
            + " playerMovementAttr=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_PLAYER_MOVEMENT_ATTRIBUTE)
            + " playerMindOnNpc=" + MindBodyBindings.controllerForBody(npc.getUUID()).equals(player.getUUID())
            + " npcMindOnPlayer=" + MindBodyBindings.controllerForBody(player.getUUID()).equals(npc.getUUID());
    }

    public static String stop() {
        Session session = SESSIONS.values().stream().findFirst().orElse(null);
        if (session == null) return "DEBUG no ServerPlayer possession fixture is active.";
        ServerPlayer player = session.player();
        boolean cancelled = MindSwapSessions.cancel(player);
        MindHostRegistry.stopDebugAiPhaseCounter(session.npcBody());
        session.npcBody().setNoGravity(session.originalNpcNoGravity());
        if (!cancelled || PlayerPossessionState.isActive(player) || player.getCamera() != player) {
            SESSIONS.remove(player.getUUID());
            if (player.connection != null)
                player.connection.disconnect(Component.literal("Freaky Friday debug cancellation assertion failed"));
            return "DEBUG cancellation failed: active=" + PlayerPossessionState.isActive(player)
                + " cameraRestored=" + (player.getCamera() == player);
        }
        if (session.npcBody() instanceof Bat bat && (bat.isNoGravity() || !bat.isResting())) {
            SESSIONS.remove(player.getUUID());
            if (player.connection != null)
                player.connection.disconnect(Component.literal("Freaky Friday debug Bat cleanup assertion failed"));
            return "DEBUG Bat cleanup failed: expected original gravity and resting state; "
                + "noGravity=" + bat.isNoGravity() + " resting=" + bat.isResting();
        }
        SESSIONS.remove(player.getUUID());
        if (player.connection != null)
            player.connection.disconnect(Component.literal("Freaky Friday debug possession fixture ended"));
        return "DEBUG ServerPlayer possession ended and controller bindings reversed for player="
            + player.getUUID() + " npc=" + session.npcBody().getUUID();
    }

    private static double verifyChickenTemptationDrivesZombie(ServerLevel level, ServerPlayer player) {
        Mob bat = EntityTypes.BAT.create(level, EntitySpawnReason.COMMAND);
        if (bat == null) {
            throw new IllegalStateException("Could not create Bat flight-capability probe");
        }
        boolean batFlightControlDetected = PlayerInputBridge.shouldTickMoveControl(bat);
        bat.discard();
        if (!batFlightControlDetected) {
            throw new IllegalStateException(
                "Bat native flight capability was not detected by the generic movement bridge");
        }

        Mob chickenMind = EntityTypes.CHICKEN.create(level, EntitySpawnReason.COMMAND);
        Mob zombieBody = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        if (chickenMind == null || zombieBody == null) {
            if (chickenMind != null) chickenMind.discard();
            if (zombieBody != null) zombieBody.discard();
            throw new IllegalStateException("Could not create Chicken/Zombie movement regression pair");
        }

        Vec3 playerPosition = player.position();
        float playerYaw = player.getYRot();
        float playerPitch = player.getXRot();
        ItemStack heldItem = player.getItemInHand(InteractionHand.MAIN_HAND).copy();
        try {
            chickenMind.setPos(200.0, 64.0, 0.0);
            zombieBody.setPos(100.0, 64.0, 0.0);
            chickenMind.setNoGravity(true);
            zombieBody.setNoGravity(true);
            zombieBody.setOnGround(true);
            zombieBody.setYRot(0.0F);
            zombieBody.getNavigation().stop();
            level.addFreshEntity(chickenMind);
            level.addFreshEntity(zombieBody);

            // Reproduce the user's exact stimulus: a Chicken mind, Zombie
            // physical body, and a nearby Player visibly holding wheat seeds.
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS));
            player.snapTo(106.0, 64.0, 6.0, 0.0F, 0.0F);
            Vec3 bodyPositionBefore = zombieBody.position();
            double targetX = player.getX() - bodyPositionBefore.x;
            double targetZ = player.getZ() - bodyPositionBefore.z;
            double targetLength = Math.sqrt(targetX * targetX + targetZ * targetZ);
            if (targetLength < 1.0E-6) {
                throw new IllegalStateException("Seed-follow fixture Player is too close to the Zombie body");
            }
            targetX /= targetLength;
            targetZ /= targetLength;
            double distanceBefore = zombieBody.distanceTo(player);

            try (MindBodyContext.Scope ignored = MindBodyContext.bind(chickenMind, zombieBody)) {
                for (int tick = 0; tick < 60; tick++) {
                    chickenMind.aiStep();
                }
            }

            double distanceAfter = zombieBody.distanceTo(player);
            double progress = distanceBefore - distanceAfter;
            Vec3 bodyDisplacement = zombieBody.position().subtract(bodyPositionBefore);
            double towardProgress = bodyDisplacement.x * targetX + bodyDisplacement.z * targetZ;
            if (towardProgress < 0.25) {
                throw new IllegalStateException(
                    "Chicken mind moved the Zombie body away from the seed-holding Player; " +
                    "towardProgress=" + towardProgress +
                    ", displacement=" + bodyDisplacement);
            }
            if (progress < 0.25) {
                throw new IllegalStateException(
                    "Chicken mind did not drive Zombie body toward the seed-holding Player; " +
                    "distance=" + distanceBefore + "->" + distanceAfter +
                    ", progress=" + progress);
            }
            return progress;
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, heldItem);
            player.snapTo(playerPosition.x, playerPosition.y, playerPosition.z, playerYaw, playerPitch);
            chickenMind.discard();
            zombieBody.discard();
        }
    }

    private static double distance(Vec3 first, Vec3 second) {
        return first.distanceTo(second);
    }

    private static String vector(Vec3 value) {
        return String.format(java.util.Locale.ROOT, "%.3f,%.3f,%.3f",
            value.x, value.y, value.z);
    }

    private static String safeMessage(Throwable failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank()
            ? failure.getClass().getSimpleName()
            : message;
    }
}
