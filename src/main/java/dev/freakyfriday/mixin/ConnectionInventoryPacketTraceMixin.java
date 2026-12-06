package dev.freakyfriday.mixin;

import dev.freakyfriday.FreakyFriday;
import java.util.Arrays;
import java.util.stream.Collectors;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CI-only packet provenance trace for the possessed account's vanilla
 * inventory menu. It records the exact server call stack that emits hotbar
 * slot-zero packets, allowing an unexpected surrogate inventory broadcast to
 * be attributed to its real vanilla caller instead of guessed from symptoms.
 */
@Mixin(Connection.class)
abstract class ConnectionInventoryPacketTraceMixin {
    @Inject(
        method = "send(Lnet/minecraft/network/protocol/Packet;)V",
        at = @At("HEAD")
    )
    private void freakyfriday$tracePossessionInventoryPackets(Packet<?> packet, CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.bookInteractionTrace")) return;

        if (packet instanceof ClientboundContainerSetSlotPacket slotPacket
                && slotPacket.getContainerId() == 0
                && slotPacket.getSlot() == 36) {
            System.out.println("[FFINV-SEND] slot"
                + " containerId=" + slotPacket.getContainerId()
                + " slot=" + slotPacket.getSlot()
                + " item=" + slotPacket.getItem()
                + " book=" + slotPacket.getItem().is(FreakyFriday.BOOK.get())
                + " stack=" + callerStack());
            return;
        }

        if (packet instanceof ClientboundContainerSetContentPacket contentPacket
                && contentPacket.containerId() == 0) {
            String slot0 = contentPacket.items().isEmpty()
                ? "empty-list" : String.valueOf(contentPacket.items().get(0));
            System.out.println("[FFINV-SEND] content"
                + " containerId=" + contentPacket.containerId()
                + " stateId=" + contentPacket.stateId()
                + " slot0=" + slot0
                + " stack=" + callerStack());
        }
    }

    private static String callerStack() {
        return Arrays.stream(Thread.currentThread().getStackTrace())
            .skip(3)
            .limit(14)
            .map(StackTraceElement::toString)
            .collect(Collectors.joining(" <- "));
    }
}
