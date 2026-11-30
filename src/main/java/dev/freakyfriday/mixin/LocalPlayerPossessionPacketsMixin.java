package dev.freakyfriday.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.freakyfriday.mind.ClientPossessionLookRouter;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Allows the LocalPlayer look/position packet to be emitted while the rendered
 * camera is the possessed Mob. Vanilla tick() already sends the digital input
 * packet independently; applyInput() stays camera-gated so the off-camera
 * account body is not locally moved. Server handlers discard account-body
 * coordinates and route only controls to the Mob.
 */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerPossessionPacketsMixin {
    @WrapOperation(
        method = "sendPosition",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isControlledCamera()Z"
        )
    )
    private boolean freakyfriday$allowPossessedMobPacketStream(
            LocalPlayer account, Operation<Boolean> original) {
        return original.call(account)
            || ClientPossessionLookRouter.shouldForwardPossessionPackets(account);
    }
}
