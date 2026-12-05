package dev.freakyfriday.mind;

import dev.freakyfriday.mixin.EntityRemovalInvoker;
import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.slf4j.Logger;

/**
 * Owns the account-endpoint / physical-body exchange.
 *
 * The authenticated ServerPlayer remains in PlayerList and remains the packet
 * listener's player, but is removed from ServerLevel. A second ServerPlayer
 * with its own UUID and entity ID is spawned as the NPC mind's physical body.
 * The selected Mob is controlled by the real account's captured input.
 */
public final class PlayerPossessionState {
    private static final Logger LOGGER = LogUtils.getLogger();

    private record Session(
            ServerPlayer account,
            ServerPlayer surrogate,
            Mob npcBody,
            UUID accountId,
            UUID surrogateId,
            UUID npcBodyId,
            ServerLevel level,
            ServerGamePacketListenerImpl connection) {}

    private static final Map<UUID, Session> BY_PLAYER = new HashMap<>();
    private static final Map<UUID, Session> BY_SURROGATE = new HashMap<>();
    private static final Map<UUID, UUID> PLAYER_BY_NPC_BODY = new HashMap<>();
    private static final Map<UUID, String> LAST_END_REASON = new HashMap<>();

    private PlayerPossessionState() {}

    /**
     * A detached pairing tracker used only to send the displaced Player body
     * to its authenticated viewer. The viewer is intentionally off-world, so
     * ChunkMap will not include its connection in the surrogate's seenBy set.
     */
    private static ServerEntity pairingTracker(ServerLevel level, Entity entity) {
        return new ServerEntity(level, entity, 1, true, new ServerEntity.Synchronizer() {
            @Override
            public void sendToTrackingPlayers(Packet<? super ClientGamePacketListener> packet) {}

            @Override
            public void sendToTrackingPlayersAndSelf(Packet<? super ClientGamePacketListener> packet) {}

            @Override
            public void sendToTrackingPlayersFiltered(
                    Packet<? super ClientGamePacketListener> packet,
                    Predicate<ServerPlayer> filter) {}
        });
    }

    public static void begin(ServerPlayer account, Mob npcBody) {
        if (account == null || npcBody == null)
            throw new IllegalArgumentException("A connected player and a Mob body are required.");
        if (!(account.level() instanceof ServerLevel level)
                || !(npcBody.level() instanceof ServerLevel)
                || account.level() != npcBody.level()) {
            throw new IllegalArgumentException("Both bodies must be in the same server dimension.");
        }
        if (!account.isAlive() || account.isRemoved() || !npcBody.isAlive() || npcBody.isRemoved())
            throw new IllegalArgumentException("Both physical bodies must be alive and present.");
        if (account.connection == null)
            throw new IllegalStateException("The authenticated player has no active packet connection.");
        if (BY_PLAYER.containsKey(account.getUUID()))
            throw new IllegalStateException("This account already has an active body exchange.");

        ServerGamePacketListenerImpl connection = account.connection;
        if (connection.player != account)
            throw new IllegalStateException("The authenticated connection is not bound to its account player.");
        if (level.getServer().getPlayerList().getPlayer(account.getUUID()) != account)
            throw new IllegalStateException("PlayerList does not currently own the authenticated player entity.");

        MindHostRegistry.registerNativeHost(npcBody);

        UUID surrogateId = UUID.randomUUID();
        com.mojang.authlib.GameProfile bodyProfile =
            new com.mojang.authlib.GameProfile(surrogateId, account.getGameProfile().name());
        ServerPlayer surrogate = new ServerPlayer(
            level.getServer(), level, bodyProfile, account.clientInformation());

        // The displaced Player body gets a new entity object, UUID and entity
        // ID. restoreFrom copies physical state and its own original inventory.
        surrogate.restoreFrom(account, true);
        surrogate.snapTo(account.getX(), account.getY(), account.getZ(),
            account.getYRot(), account.getXRot());
        surrogate.setDeltaMovement(account.getDeltaMovement());
        surrogate.setOnGround(account.onGround());
        surrogate.setNoGravity(account.isNoGravity());
        surrogate.gameMode.changeGameModeForPlayer(account.gameMode.getGameModeForPlayer());
        // The surrogate shares the connection's outbound packet channel for
        // entity/chunk replication, but it is NOT the connection's packet actor.
        surrogate.connection = connection;

        Session session = new Session(account, surrogate, npcBody,
            account.getUUID(), surrogateId, npcBody.getUUID(), level, connection);

        boolean ledgerExchanged = false;
        boolean accountRemoved = false;
        boolean surrogateAdded = false;
        boolean surrogateInfoSent = false;
        boolean surrogatePaired = false;
        boolean inputStarted = false;

        try {
            MindBodyBindings.ensureOriginalBinding(surrogateId);
            MindBodyBindings.ensureOriginalBinding(session.npcBodyId());
            // This maps the displaced NPC mind to the surrogate body and the
            // player-input mind token to the selected Mob body. The account
            // shell itself is not a physical body and never enters this ledger.
            MindBodyBindings.exchangeBodies(surrogateId, session.npcBodyId());
            ledgerExchanged = true;

            // The Mob's Brain may have perceived the authenticated account
            // before the surrogate transaction. The account entity is about
            // to be removed; the surrogate is its replacement physical body.
            // Clear direct aliases and stale sensor caches before the first
            // controller tick can reuse those old references.
            MindHostRegistry.prepareControllerForBody(npcBody, account);
            MindHostRegistry.prepareControllerForBody(npcBody, surrogate);

            BY_PLAYER.put(session.accountId(), session);
            BY_SURROGATE.put(session.surrogateId(), session);
            PLAYER_BY_NPC_BODY.put(session.npcBodyId(), session.accountId());

            // Remove the authenticated player entity from the active world.
            // PlayerList and connection.player remain bound to the account.
            level.removePlayerImmediately(account, Entity.RemovalReason.UNLOADED_WITH_PLAYER);
            accountRemoved = true;

            // Add an independent player-shaped physical body with a fresh
            // identity. Other entities and clients can target it as a normal
            // world entity; it is not the client's LocalPlayer entity.
            level.addNewPlayer(surrogate);
            surrogateAdded = true;

            // The account removal tears down its old client entity-tracking
            // registration. The surrogate is now the connection's physical
            // player body, so immediately move its chunk-tracking center to
            // the possessed Mob before sending SetCamera. Otherwise the client
            // can receive SetCamera(targetId) while targetId is temporarily
            // absent from ClientLevel, then re-add the Mob on the next tracker
            // pass and ignore the already-processed camera packet.
            refreshCameraChunkTracking(surrogate);

            // The authenticated account is no longer a ChunkMap viewer after
            // removePlayerImmediately, so normal tracking never sends it the
            // surrogate's player-info or AddPlayer packets. PlayerInfo must
            // arrive first: ClientPacketListener drops a PLAYER AddEntityPacket
            // when the profile UUID is not already in its playerInfo map.
            connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(surrogate)));
            surrogateInfoSent = true;
            pairingTracker(level, surrogate).addPairing(account);
            surrogatePaired = true;

            PlayerInputBridge.begin(account, npcBody);
            inputStarted = true;
            BodyInventoryRegistry.initialize(npcBody);
            BodyInventoryRegistry.syncToAccount(npcBody, account);
            LOGGER.info("Freaky Friday camera assignment begin: account={} connectionPlayer={} priorCamera={} target={} targetEntityId={}",
                account.getUUID(), connection.player == account,
                account.getCamera() == null ? "null" : account.getCamera().getType() + "/" + account.getCamera().getId(),
                npcBody.getType(), npcBody.getId());
            account.setCamera(npcBody);
            LOGGER.info("Freaky Friday camera assignment end: account={} active={} cameraIsTarget={} camera={} target={}",
                account.getUUID(), isActive(account), account.getCamera() == npcBody,
                account.getCamera() == null ? "null" : account.getCamera().getType() + "/" + account.getCamera().getId(),
                npcBody.getType() + "/" + npcBody.getId());

            account.inventoryMenu.broadcastFullState();
            connection.resetPosition();

            if (!account.isRemoved()
                    || level.getEntity(session.accountId()) == account
                    || level.getEntity(session.surrogateId()) != surrogate
                    || !surrogate.isAddedToLevel()
                    || account.getId() == surrogate.getId()
                    || account.getUUID().equals(surrogate.getUUID())
                    || connection.player != account
                    || level.getServer().getPlayerList().getPlayer(session.accountId()) != account
                    || account.getCamera() != npcBody) {
                throw new IllegalStateException(
                    "Independent surrogate activation invariant failed: account body was not removed or the surrogate/connection identities were conflated.");
            }

            LOGGER.info(
                "Freaky Friday 0.14 independent surrogate active: account={} surrogate={} surrogateEntityId={} npcBody={}",
                session.accountId(), session.surrogateId(), surrogate.getId(), npcBody.getUUID());
        } catch (RuntimeException failure) {
            if (inputStarted) PlayerInputBridge.clear(session.accountId());
            BY_PLAYER.remove(session.accountId());
            BY_SURROGATE.remove(session.surrogateId());
            PLAYER_BY_NPC_BODY.remove(session.npcBodyId());

            try {
                if (surrogatePaired)
                    pairingTracker(level, surrogate).removePairing(account);
                if (surrogateInfoSent)
                    connection.send(new ClientboundPlayerInfoRemovePacket(List.of(session.surrogateId())));
                if (surrogateAdded && surrogate.isAddedToLevel())
                    level.removePlayerImmediately(surrogate, Entity.RemovalReason.UNLOADED_WITH_PLAYER);

                account.restoreFrom(surrogate, true);
                if (accountRemoved || account.isRemoved()) {
                    ((EntityRemovalInvoker) (Object) account).freakyfriday$unsetRemoved();
                    level.addNewPlayer(account);
                }
                if (ledgerExchanged)
                    MindBodyBindings.exchangeBodies(session.surrogateId(), session.npcBodyId());
                account.setCamera(account);
                account.inventoryMenu.broadcastFullState();
                connection.resetPosition();
            } catch (RuntimeException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
                LOGGER.error("Freaky Friday independent surrogate rollback failed for {}", session.accountId(),
                    rollbackFailure);
            }
            throw failure;
        }
    }

    public static boolean isActive(ServerPlayer player) {
        if (player == null) return false;
        Session accountSession = BY_PLAYER.get(player.getUUID());
        if (accountSession != null && accountSession.account() == player) return true;
        Session surrogateSession = BY_SURROGATE.get(player.getUUID());
        return surrogateSession != null && surrogateSession.surrogate() == player;
    }

    public static boolean isSurrogate(ServerPlayer player) {
        if (player == null) return false;
        Session session = BY_SURROGATE.get(player.getUUID());
        return session != null && session.surrogate() == player;
    }

    public static ServerPlayer bodyForPlayer(UUID accountId) {
        Session session = BY_PLAYER.get(accountId);
        return session == null ? null : session.surrogate();
    }

    public static Mob npcBodyForPlayer(ServerPlayer player) {
        if (player == null) return null;
        Session session = BY_PLAYER.get(player.getUUID());
        if (session != null && session.account() == player) return session.npcBody();
        session = BY_SURROGATE.get(player.getUUID());
        return session != null && session.surrogate() == player ? session.npcBody() : null;
    }

    public static Mob npcBodyForPlayer(UUID accountId) {
        Session session = BY_PLAYER.get(accountId);
        return session == null ? null : session.npcBody();
    }

    /** Returns the authenticated input endpoint, never the surrogate body. */
    public static ServerPlayer playerForNpcBody(Mob npcBody) {
        if (npcBody == null) return null;
        UUID accountId = PLAYER_BY_NPC_BODY.get(npcBody.getUUID());
        Session session = accountId == null ? null : BY_PLAYER.get(accountId);
        return session == null || session.npcBody() != npcBody ? null : session.account();
    }

    /** Resolves the NPC controller that physically inhabits a surrogate body. */
    public static Mob controllerForPlayerBody(ServerPlayer physicalPlayerBody) {
        if (physicalPlayerBody == null || !isSurrogate(physicalPlayerBody)) return null;
        UUID controllerId = MindBodyBindings.controllerForBody(physicalPlayerBody.getUUID());
        return MindHostRegistry.resolve(controllerId);
    }

    public static boolean isPlayerControlledBody(Mob body) {
        ServerPlayer account = playerForNpcBody(body);
        return account != null && account.getCamera() == body;
    }

    /**
     * Keep chunk tracking centered on the camera Mob while the surrogate body
     * remains at the displaced Player body's independent physical position.
     */
    public static void refreshCameraChunkTracking(ServerPlayer surrogate) {
        if (surrogate == null || !isSurrogate(surrogate)) return;
        Session session = BY_SURROGATE.get(surrogate.getUUID());
        if (session == null || session.npcBody().level() != surrogate.level()) return;
        try (MindBodyContext.Scope ignored = MindBodyContext.bind(surrogate, session.npcBody())) {
            session.level().getChunkSource().move(surrogate);
        }
    }

    public static void validateOrEnd(ServerPlayer physicalPlayerBody) {
        if (physicalPlayerBody == null || !isSurrogate(physicalPlayerBody)) return;
        Session session = BY_SURROGATE.get(physicalPlayerBody.getUUID());
        if (session == null) return;

        ServerPlayer account = session.account();
        boolean valid = session.surrogate().isAlive()
            && !session.surrogate().isRemoved()
            && session.npcBody().isAlive()
            && !session.npcBody().isRemoved()
            && account.isRemoved()
            && account.connection == session.connection()
            && session.connection().player == account
            && session.level().getServer().getPlayerList().getPlayer(session.accountId()) == account
            && session.surrogate().level() == session.level()
            && session.npcBody().level() == session.level();

        if (!valid) {
            String reason = "validation failed"
                + ";surrogateAlive=" + session.surrogate().isAlive()
                + ";surrogateRemoved=" + session.surrogate().isRemoved()
                + ";npcAlive=" + session.npcBody().isAlive()
                + ";npcRemoved=" + session.npcBody().isRemoved()
                + ";accountRemoved=" + account.isRemoved()
                + ";accountConnectionMatches=" + (account.connection == session.connection())
                + ";listenerPlayerMatches=" + (session.connection().player == account)
                + ";playerListAccountMatches="
                    + (session.level().getServer().getPlayerList().getPlayer(session.accountId()) == account)
                + ";surrogateLevelMatches=" + (session.surrogate().level() == session.level())
                + ";npcLevelMatches=" + (session.npcBody().level() == session.level());
            endSession(session, true, reason);
            return;
        }

        // The authenticated player may change gamemode while controlling the
        // Mob body (for example Creative -> Survival). The displaced Player
        // body is still a real ServerPlayer and must inherit those live rules:
        // otherwise Mob.canAttack correctly treats a Creative surrogate as
        // invulnerable and cancellation would restore the stale old mode.
        net.minecraft.world.level.GameType accountMode = account.gameMode.getGameModeForPlayer();
        if (session.surrogate().gameMode.getGameModeForPlayer() != accountMode) {
            session.surrogate().gameMode.changeGameModeForPlayer(accountMode);
        }

        if (account.getCamera() != session.npcBody())
            account.setCamera(session.npcBody());
    }

    public static boolean end(ServerPlayer player) {
        if (player == null) return false;
        Session session = BY_PLAYER.get(player.getUUID());
        if (session == null || session.account() != player) {
            session = BY_SURROGATE.get(player.getUUID());
            if (session == null || session.surrogate() != player) return false;
        }
        endSession(session, true, "explicit end() request");
        return true;
    }

    public static void endOnLogout(UUID accountId) {
        Session session = BY_PLAYER.get(accountId);
        if (session != null) endSession(session, false, "endOnLogout invoked");
    }

    /**
     * PlayerList removal/respawn is always performed against the authenticated
     * account. If vanilla reaches this hook with the surrogate, translate it
     * back after reversing the physical exchange.
     */
    public static ServerPlayer preparePlayerListRemoval(ServerPlayer player) {
        if (player == null) return null;
        Session session = BY_PLAYER.get(player.getUUID());
        if (session != null && session.account() == player) {
            String stack = java.util.Arrays.stream(Thread.currentThread().getStackTrace())
                .skip(2).limit(10).map(StackTraceElement::toString)
                .collect(java.util.stream.Collectors.joining(" <- "));
            endSession(session, false, "PlayerList.remove(account);stack=" + stack);
            return session.account();
        }
        session = BY_SURROGATE.get(player.getUUID());
        if (session != null && session.surrogate() == player) {
            String stack = java.util.Arrays.stream(Thread.currentThread().getStackTrace())
                .skip(2).limit(10).map(StackTraceElement::toString)
                .collect(java.util.stream.Collectors.joining(" <- "));
            endSession(session, false, "PlayerList.remove(surrogate);stack=" + stack);
            return session.account();
        }
        return player;
    }

    /** Body inventory is projected into the connected account's inventory menu. */
    public static void syncInventoryFromAccount(ServerPlayer player) {
        Session session = sessionFor(player);
        if (session != null) BodyInventoryRegistry.syncFromAccount(session.npcBody(), session.account());
    }

    public static void syncInventoryToAccount(ServerPlayer player) {
        Session session = sessionFor(player);
        if (session != null) BodyInventoryRegistry.syncToAccount(session.npcBody(), session.account());
    }

    private static Session sessionFor(ServerPlayer player) {
        if (player == null) return null;
        Session session = BY_PLAYER.get(player.getUUID());
        if (session != null && session.account() == player) return session;
        session = BY_SURROGATE.get(player.getUUID());
        return session != null && session.surrogate() == player ? session : null;
    }

    public static String lastEndReason(UUID accountId) {
        return accountId == null ? "none" : LAST_END_REASON.getOrDefault(accountId, "none");
    }

    private static void endSession(Session session, boolean restoreCamera, String reason) {
        if (BY_PLAYER.get(session.accountId()) != session) return;
        LAST_END_REASON.put(session.accountId(), reason);
        LOGGER.warn("Freaky Friday possession ending: account={} reason={}", session.accountId(), reason);

        ServerPlayer account = session.account();
        ServerPlayer surrogate = session.surrogate();
        // Commit any inventory edits made through the Mob-facing inventory menu.
        BodyInventoryRegistry.syncFromAccount(session.npcBody(), account);

        // The surrogate carries the displaced Player body's original items and
        // physical state. Copy them back to the authenticated account entity.
        account.restoreFrom(surrogate, true);
        account.snapTo(surrogate.getX(), surrogate.getY(), surrogate.getZ(),
            surrogate.getYRot(), surrogate.getXRot());
        account.setDeltaMovement(surrogate.getDeltaMovement());
        account.setOnGround(surrogate.onGround());
        account.setNoGravity(surrogate.isNoGravity());
        account.gameMode.changeGameModeForPlayer(surrogate.gameMode.getGameModeForPlayer());

        // Surrogate death must not strand the authenticated connection. The
        // account endpoint is restored alive; the dead Mob body remains dead.
        if (!account.isAlive() || account.getHealth() <= 0.0F)
            account.setHealth(Math.max(1.0F, Math.min(account.getMaxHealth(), 1.0F)));

        PlayerInputBridge.clear(session.accountId());
        BY_PLAYER.remove(session.accountId());
        BY_SURROGATE.remove(session.surrogateId());
        PLAYER_BY_NPC_BODY.remove(session.npcBodyId());
        MindHostRegistry.prepareControllerForBody(session.npcBody(), session.npcBody());
        MindBodyBindings.exchangeBodies(session.surrogateId(), session.npcBodyId());

        if (surrogate.isAddedToLevel()) {
            // Reverse the explicit account-to-surrogate pairing and its
            // temporary player-info entry before the account resumes.
            pairingTracker(session.level(), surrogate).removePairing(account);
            session.connection().send(
                new ClientboundPlayerInfoRemovePacket(List.of(session.surrogateId())));
            session.level().removePlayerImmediately(surrogate, Entity.RemovalReason.UNLOADED_WITH_PLAYER);
        }

        if (account.isRemoved())
            ((EntityRemovalInvoker) (Object) account).freakyfriday$unsetRemoved();
        session.level().addNewPlayer(account);

        if (restoreCamera) {
            account.setCamera(account);
            account.inventoryMenu.broadcastFullState();
        }
        session.connection().resetPosition();

        LOGGER.info("Freaky Friday independent surrogate exchange ended: account={} restoredAccountEntityId={} removedSurrogate={} removedSurrogateEntityId={}",
            session.accountId(), account.getId(), session.surrogateId(), surrogate.getId());
    }
}
