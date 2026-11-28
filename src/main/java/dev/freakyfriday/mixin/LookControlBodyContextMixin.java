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
    private LivingEntity freakyfriday$physicalBody(Mob controller) {
        return (LivingEntity) MindBodyContext.bodyFor(controller);
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;yHeadRot:F",
            opcode = Opcodes.GETFIELD))
    private float freakyfriday$getPhysicalHeadYaw(Mob controller) {
        return freakyfriday$physicalBody(controller).yHeadRot;
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;yHeadRot:F",
            opcode = Opcodes.PUTFIELD))
    private void freakyfriday$setPhysicalHeadYaw(Mob controller, float yaw) {
        freakyfriday$physicalBody(controller).yHeadRot = yaw;
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;yBodyRot:F",
            opcode = Opcodes.GETFIELD))
    private float freakyfriday$getPhysicalBodyYaw(Mob controller) {
        return freakyfriday$physicalBody(controller).yBodyRot;
    }

    @Redirect(method = {"tick", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;yBodyRot:F",
            opcode = Opcodes.PUTFIELD))
    private void freakyfriday$setPhysicalBodyYaw(Mob controller, float yaw) {
        freakyfriday$physicalBody(controller).yBodyRot = yaw;
    }
}
