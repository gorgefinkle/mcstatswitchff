package dev.freakyfriday.mixin;

import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the exact entity ID serialized by the vanilla SetCamera packet. */
@Mixin(ClientboundSetCameraPacket.class)
public interface ClientboundSetCameraPacketAccessor {
    @Accessor("cameraId")
    int freakyfriday$getCameraId();
}
