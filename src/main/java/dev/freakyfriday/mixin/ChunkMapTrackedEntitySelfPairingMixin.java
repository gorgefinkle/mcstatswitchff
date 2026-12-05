package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.PlayerPossessionState;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A possessed account's client LocalPlayer remains the authenticated account
 * shell, while the corresponding physical player entity is a distinct
 * ServerPlayer surrogate sharing that connection. Vanilla's normal tracker
 * suppresses self-pairing when viewer == tracked entity. That identity check
 * is no longer valid for this one surrogate: the client does not already have
 * this physical entity as its LocalPlayer.
 *
 * Pair only that exact surrogate to its own connection using the normal
 * ServerEntity pairing sequence, and add the connection to seenBy so ordinary
 * position, metadata, equipment and removal packets keep flowing afterwards.
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class ChunkMapTrackedEntitySelfPairingMixin {
    @Shadow @Final private Entity entity;
    @Shadow @Final private ServerEntity serverEntity;
    @Shadow @Final private Set<ServerPlayerConnection> seenBy;

    @Inject(method = "updatePlayer", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$pairSurrogateToItsOwnClient(
            ServerPlayer viewer, CallbackInfo callback) {
        if (entity != viewer || !PlayerPossessionState.isSurrogate(viewer)
                || viewer.connection == null) {
            return;
        }

        if (seenBy.add(viewer.connection)) {
            // ClientPacketListener.createEntityFromPacket requires PlayerInfo
            // to exist before it accepts a PLAYER AddEntity packet. Send the
            // surrogate profile first, then use the real tracked ServerEntity
            // for the full spawn/metadata/equipment pairing sequence.
            viewer.connection.send(
                ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(viewer)));
            serverEntity.addPairing(viewer);

            ServerLevel level = (ServerLevel) entity.level();
            if (seenBy.size() == 1) {
                level.debugSynchronizers().registerEntity(entity);
            }
            level.debugSynchronizers().startTrackingEntity(viewer, entity);
        }

        // Do not fall through to vanilla's viewer == entity early return.
        // The connection has already been paired and must remain in seenBy
        // for the normal ServerEntity update/removal stream.
        callback.cancel();
    }
}
