package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * LookControl writes head/body yaw directly to public LivingEntity fields.
 * Those field accesses bypass Entity/LivingEntity accessor mixins, so route
 * them explicitly to the currently assigned physical body.
 */
@Mixin(targets = "net.minecraft.world.entity.ai.control.LookControl")
abstract class LookControlBodyContextMixin {
    private LivingEntity freakyfriday$physicalBody(LivingEntity controller) {
        return (LivingEntity) MindBodyContext.bodyFor(controller);
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yHeadRot:F",
            opcode = Opcodes.GETFIELD), require = 1)
    private float freakyfriday$getPhysicalHeadYaw(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).yHeadRot;
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yHeadRot:F",
            opcode = Opcodes.PUTFIELD), require = 1)
    private void freakyfriday$setPhysicalHeadYaw(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).yHeadRot = yaw;
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F",
            opcode = Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getPhysicalBodyYaw(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).yBodyRot;
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F",
            opcode = Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setPhysicalBodyYaw(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).yBodyRot = yaw;
    }
}
