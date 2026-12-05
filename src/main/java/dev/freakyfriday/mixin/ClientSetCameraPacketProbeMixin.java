package dev.freakyfriday.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CI-only observation of the actual server camera packet after vanilla has
 * applied its main-thread entity lookup. Inert during ordinary client play.
 */
@Mixin(ClientPacketListener.class)
abstract class ClientSetCameraPacketProbeMixin {

    // ClientboundSetCameraPacket resolves an entity immediately. If the server
    // sends it before the entity's AddEntity packet, vanilla silently leaves
    // the old camera active. Retain just that unresolved ID and retry when
    // handleAddEntity has inserted the matching entity into ClientLevel.
    @Unique
    private static int freakyfriday$pendingCameraEntityId = -1;

    @Inject(method = "handleRemoveEntities", at = @At("TAIL"))
    private void freakyfriday$logRemovedEntityIds(
            net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket packet,
            CallbackInfo callback) {
        if (freakyfriday$pendingCameraEntityId >= 0
                && packet.getEntityIds().contains(freakyfriday$pendingCameraEntityId)) {
            freakyfriday$pendingCameraEntityId = -1;
        }
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;
        System.out.println("[FreakyFriday ConnectedClientTest] removeEntities ids="
            + packet.getEntityIds());
    }

    @Inject(method = "handleAddEntity", at = @At("TAIL"))
    private void freakyfriday$logAddedEntity(
            net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet,
            CallbackInfo callback) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity added = minecraft.level == null ? null : minecraft.level.getEntity(packet.getId());

        if (packet.getId() == freakyfriday$pendingCameraEntityId && added != null) {
            minecraft.setCameraEntity(added);
            freakyfriday$pendingCameraEntityId = -1;
            if (Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) {
                System.out.println("[FreakyFriday ConnectedClientTest] cameraDeferredResolved"
                    + " entityId=" + packet.getId()
                    + " camera=" + describe(minecraft.getCameraEntity()));
            }
        }

        if (Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) {
            System.out.println("[FreakyFriday ConnectedClientTest] addEntity id=" + packet.getId()
                + " uuid=" + packet.getUUID() + " type=" + packet.getType()
                + " resolved=" + describe(added));
        }
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void freakyfriday$traceInventoryContent(
            net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket packet,
            CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest") || packet.containerId() != 0) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        net.minecraft.world.entity.player.Inventory inventory = minecraft.player.getInventory();
        net.minecraft.world.item.ItemStack packetSlot0 = packet.items().isEmpty()
            ? net.minecraft.world.item.ItemStack.EMPTY : packet.items().get(0);
        System.out.println("[FreakyFriday ConnectedClientTest] inventoryContent"
            + " stateId=" + packet.stateId()
            + " packetSlot0=" + packetSlot0
            + " localSlot0=" + inventory.getItem(0)
            + " localMainHand=" + minecraft.player.getMainHandItem()
            + " localOffHand=" + minecraft.player.getOffhandItem()
            + " selected=" + inventory.getSelectedSlot());
    }

    @Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
    private void freakyfriday$traceInventorySlot(
            net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket packet,
            CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        System.out.println("[FreakyFriday ConnectedClientTest] inventorySlot"
            + " containerId=" + packet.getContainerId()
            + " slot=" + packet.getSlot()
            + " item=" + packet.getItem()
            + " localMainHand=" + minecraft.player.getMainHandItem()
            + " localOffHand=" + minecraft.player.getOffhandItem()
            + " selected=" + minecraft.player.getInventory().getSelectedSlot());
    }

    @Inject(method = "handleSetPlayerInventory", at = @At("TAIL"))
    private void freakyfriday$tracePlayerInventory(
            net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket packet,
            CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        System.out.println("[FreakyFriday ConnectedClientTest] playerInventorySlot"
            + " slot=" + packet.slot()
            + " item=" + packet.contents()
            + " localMainHand=" + minecraft.player.getMainHandItem()
            + " localOffHand=" + minecraft.player.getOffhandItem()
            + " selected=" + minecraft.player.getInventory().getSelectedSlot());
    }

    @Inject(method = "handleSetCamera", at = @At("TAIL"))
    private void freakyfriday$logCameraPacketResult(
            ClientboundSetCameraPacket packet, CallbackInfo callback) {
        Minecraft minecraft = Minecraft.getInstance();
        int cameraId = ((ClientboundSetCameraPacketAccessor) (Object) packet).freakyfriday$getCameraId();
        Entity byId = minecraft.level == null ? null : minecraft.level.getEntity(cameraId);
        Entity packetResolved = minecraft.level == null ? null : packet.getEntity(minecraft.level);

        if (byId == null) {
            freakyfriday$pendingCameraEntityId = cameraId;
        } else {
            freakyfriday$pendingCameraEntityId = -1;
        }

        if (Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) {
            Entity camera = minecraft.getCameraEntity();
            System.out.println("[FreakyFriday ConnectedClientTest] cameraPacketHandled"
                + " packetCameraId=" + cameraId
                + " levelEntityById=" + describe(byId)
                + " packetResolved=" + describe(packetResolved)
                + " cameraAfter=" + describe(camera)
                + " pendingCameraEntityId=" + freakyfriday$pendingCameraEntityId
                + " player=" + describe(minecraft.player));
        }
    }

    private static String describe(Entity entity) {
        return entity == null ? "null"
            : entity.getType() + "#" + entity.getId() + "/" + entity.getUUID();
    }
}
