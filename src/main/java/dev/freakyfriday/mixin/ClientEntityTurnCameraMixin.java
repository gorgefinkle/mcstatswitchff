package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.ClientPossessionLookRouter;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Route vanilla mouse turn() to the possessed Mob camera on the client. */
@Mixin(Entity.class)
abstract class ClientEntityTurnCameraMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$turnPossessedCamera(double mouseX, double mouseY, CallbackInfo callback) {
        if (ClientPossessionLookRouter.route((Entity) (Object) this, mouseX, mouseY)) {
            callback.cancel();
        }
    }
}
