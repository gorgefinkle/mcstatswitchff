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
    @org.spongepowered.asm.mixin.gen.Accessor("cameraId")
    public abstract int freakyfriday$getCameraId(ClientboundSetCameraPacket packet);
    @Inject(method = "handleSetCamera", at = @At("TAIL"))
    private void freakyfriday$logCameraPacketResult(
            ClientboundSetCameraPacket packet, CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;
        Minecraft minecraft = Minecraft.getInstance();
        int cameraId = freakyfriday$getCameraId(packet);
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
