package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Routes the superclass tickHeadTurn implementation to the active body. */
@Mixin(LivingEntity.class)
abstract class LivingEntityHeadRotationBodyMixin {
    private LivingEntity freakyfriday$physicalBody(LivingEntity controller) {
        return (LivingEntity) MindBodyContext.bodyFor(controller);
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD),
        require = 0)
    private float freakyfriday$getPhysicalHeadYaw(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).yHeadRot;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD),
        require = 0)
    private void freakyfriday$setPhysicalHeadYaw(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).yHeadRot = yaw;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD),
        require = 0)
    private float freakyfriday$getPhysicalBodyYaw(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).yBodyRot;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD),
        require = 0)
    private void freakyfriday$setPhysicalBodyYaw(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).yBodyRot = yaw;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getYHeadRot()F"),
        require = 0)
    private float freakyfriday$getPhysicalHeadAccessor(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).getYHeadRot();
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setYHeadRot(F)V"),
        require = 0)
    private void freakyfriday$setPhysicalHeadAccessor(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).setYHeadRot(yaw);
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setYBodyRot(F)V"),
        require = 0)
    private void freakyfriday$setPhysicalBodyAccessor(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).setYBodyRot(yaw);
    }
}
