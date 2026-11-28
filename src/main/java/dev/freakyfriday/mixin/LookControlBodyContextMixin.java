package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 26.2 LookControl uses the Mob/LivingEntity head-yaw accessors rather than
 * direct field writes. Redirect those method calls so the controller's
 * LookControl reads and writes the physical recipient's head rotation.
 */
@Mixin(targets = "net.minecraft.world.entity.ai.control.LookControl")
abstract class LookControlBodyContextMixin {
    private LivingEntity freakyfriday$physicalBody(Entity controller) {
        return (LivingEntity) MindBodyContext.bodyFor(controller);
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getYHeadRot()F"),
        require = 0)
    private float freakyfriday$getMobPhysicalHeadYaw(Mob controller) {
        return freakyfriday$physicalBody(controller).getYHeadRot();
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getYHeadRot()F"),
        require = 0)
    private float freakyfriday$getLivingPhysicalHeadYaw(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).getYHeadRot();
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getYHeadRot()F"),
        require = 0)
    private float freakyfriday$getEntityPhysicalHeadYaw(Entity controller) {
        return freakyfriday$physicalBody(controller).getYHeadRot();
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;setYHeadRot(F)V"),
        require = 0)
    private void freakyfriday$setMobPhysicalHeadYaw(Mob controller, float yaw) {
        freakyfriday$physicalBody(controller).setYHeadRot(yaw);
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setYHeadRot(F)V"),
        require = 0)
    private void freakyfriday$setLivingPhysicalHeadYaw(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).setYHeadRot(yaw);
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;setYHeadRot(F)V"),
        require = 0)
    private void freakyfriday$setEntityPhysicalHeadYaw(Entity controller, float yaw) {
        freakyfriday$physicalBody(controller).setYHeadRot(yaw);
    }
}
