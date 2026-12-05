package dev.freakyfriday.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CI-only observation of the actual server camera packet after vanilla has
 * applied its main-thread entity lookup. Inert during ordinary client play.
 */
@Mixin(ClientPacketListener.class)
abstract class ClientSetCameraPacketProbeMixin {

    @Inject(method = "handleRemoveEntities", at = @At("TAIL"))
    private void freakyfriday$logRemovedEntityIds(
            net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket packet,
            CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;
        System.out.println("[FreakyFriday ConnectedClientTest] removeEntities ids="
            + packet.getEntityIds());
    }

    @Inject(method = "handleAddEntity", at = @At("TAIL"))
    private void freakyfriday$logAddedEntity(
            net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet,
            CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;
        Minecraft minecraft = Minecraft.getInstance();
        Entity added = minecraft.level == null ? null : minecraft.level.getEntity(packet.getId());
        System.out.println("[FreakyFriday ConnectedClientTest] addEntity id=" + packet.getId()
            + " uuid=" + packet.getUUID() + " type=" + packet.getType()
            + " resolved=" + describe(added));
    }

    @Inject(method = "handleSetCamera", at = @At("TAIL"))
    private void freakyfriday$logCameraPacketResult(
            ClientboundSetCameraPacket packet, CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;
        Minecraft minecraft = Minecraft.getInstance();
        int cameraId = ((ClientboundSetCameraPacketAccessor) (Object) packet).freakyfriday$getCameraId();
        Entity byId = minecraft.level == null ? null : minecraft.level.getEntity(cameraId);
        Entity packetResolved = minecraft.level == null ? null : packet.getEntity(minecraft.level);
        Entity camera = minecraft.getCameraEntity();
        System.out.println("[FreakyFriday ConnectedClientTest] cameraPacketHandled"
            + " packetCameraId=" + cameraId
            + " levelEntityById=" + describe(byId)
            + " packetResolved=" + describe(packetResolved)
            + " cameraAfter=" + describe(camera)
            + " player=" + describe(minecraft.player));
    }

    private static String describe(Entity entity) {
        return entity == null ? "null"
            : entity.getType() + "#" + entity.getId() + "/" + entity.getUUID();
    }
}
