package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.ClientPossessionLookRouter;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The authenticated LocalPlayer is retained as the connection endpoint but
 * is not a second physical body during Mob possession. Never render that
 * off-camera account entity alongside the real possessed Mob camera.
 */
@Mixin(EntityRenderDispatcher.class)
abstract class PossessedLocalPlayerRenderMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void freakyfriday$hideOffCameraAccountBody(
            E entity, Frustum frustum, double cameraX, double cameraY, double cameraZ,
            CallbackInfoReturnable<Boolean> callback) {
        if (ClientPossessionLookRouter.shouldHideLocalPlayerBody(entity)) {
            callback.setReturnValue(false);
        }
    }
}
