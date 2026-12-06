package dev.freakyfriday.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.freakyfriday.mind.ClientPossessionLookRouter;
import net.minecraft.client.player.LocalPlayer;
import dev.freakyfriday.mixin.LivingEntityJumpingAccessor;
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
    /**
     * While the Mob is the camera, LocalPlayer.applyInput() intentionally
     * returns early. Vanilla therefore leaves the previous tick's xxa/zza
     * axes (and jumping flag) untouched; LivingEntity.aiStep then consumes
     * those stale values and simulates movement on the hidden account.
     *
     * Keep the keyPresses object intact: LocalPlayer.tick sends it separately
     * in ServerboundPlayerInputPacket for the server-side surrogate. Only
     * clear the off-camera account's local physical state after vanilla's
     * camera-gated input routine has run.
     */
    @WrapMethod(method = "applyInput")
    private void freakyfriday$clearOffCameraAccountPhysics(Operation<Void> original) {
        LocalPlayer account = (LocalPlayer) (Object) this;
        original.call();
        if (!ClientPossessionLookRouter.shouldForwardPossessionPackets(account)) return;

        account.xxa = 0.0F;
        account.yya = 0.0F;
        account.zza = 0.0F;
        ((LivingEntityJumpingAccessor) account).freakyfriday$setJumping(false);
        account.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
    }

    @WrapMethod(method = "sendPosition")
    private void freakyfriday$sendCameraLookWithoutRotatingAccount(Operation<Void> original) {
        LocalPlayer account = (LocalPlayer) (Object) this;
        net.minecraft.world.entity.Entity camera = net.minecraft.client.Minecraft.getInstance().getCameraEntity();
        if (!(camera instanceof net.minecraft.world.entity.Mob) || camera == account
                || !ClientPossessionLookRouter.shouldForwardPossessionPackets(account)) {
            original.call();
            return;
        }

        float accountYaw = account.getYRot();
        float accountPitch = account.getXRot();
        account.setYRot(camera.getYRot());
        account.setXRot(camera.getXRot());
        try {
            original.call();
        } finally {
            account.setYRot(accountYaw);
            account.setXRot(accountPitch);
        }
    }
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
