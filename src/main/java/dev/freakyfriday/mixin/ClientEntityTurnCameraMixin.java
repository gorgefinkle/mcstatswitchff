package dev.freakyfriday.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft's mouse handler turns the LocalPlayer even when the camera is a
 * different entity. During Freaky Friday possession that leaves the rendered
 * Mob camera looking in its old direction while only the hidden account body
 * receives mouse rotation. Route the same vanilla mouse delta to the Mob
 * camera, then mirror its yaw/pitch onto LocalPlayer so the existing movement
 * packet carries that camera orientation to the server-side input bridge.
 *
 * Client-only registration keeps all client classes out of dedicated servers.
 */
@Mixin(Entity.class)
abstract class ClientEntityTurnCameraMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$turnPossessedCamera(double xo, double yo, CallbackInfo callback) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer account = minecraft.player;
        if (account == null || (Object) this != account || account.isSpectator()) return;

        Entity camera = minecraft.getCameraEntity();
        if (!(camera instanceof Mob possessedBody) || camera == account) return;

        // Let the possessed physical entity consume the vanilla mouse delta.
        // The nested Entity.turn call sees a Mob, not LocalPlayer, and therefore
        // falls through to vanilla without recursion.
        possessedBody.turn(xo, yo);
        possessedBody.setYHeadRot(possessedBody.getYRot());
        possessedBody.setYBodyRot(possessedBody.getYRot());

        // The server's existing ServerboundMovePlayerPacket hook reads these
        // angles from LocalPlayer. Keep them aligned with the camera entity so
        // movement is also interpreted relative to the direction the user sees.
        account.setYRot(possessedBody.getYRot());
        account.setXRot(possessedBody.getXRot());
        callback.cancel();
    }
}
