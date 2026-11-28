package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Mob.tickHeadTurn performs the final head/body yaw update after LookControl.
 * Route that final update to the physical recipient; redirecting LookControl
 * alone is too early because tickHeadTurn can overwrite the controller yaw.
 */
@Mixin(Mob.class)
abstract class MobHeadRotationBodyMixin {
    private LivingEntity freakyfriday$physicalBody(Entity controller) {
        return (LivingEntity) MindBodyContext.bodyFor(controller);
    }

    @Redirect(method = {"tickHeadTurn", "clampHeadRotationToBody"},
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD),
        require = 0)
    private float freakyfriday$getPhysicalHeadYaw(Mob controller) {
        return freakyfriday$physicalBody(controller).yHeadRot;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD),
        require = 0)
    private void freakyfriday$setPhysicalHeadYaw(Mob controller, float yaw) {
        freakyfriday$physicalBody(controller).yHeadRot = yaw;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD),
        require = 0)
    private float freakyfriday$getPhysicalBodyYaw(Mob controller) {
        return freakyfriday$physicalBody(controller).yBodyRot;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD),
        require = 0)
    private void freakyfriday$setPhysicalBodyYaw(Mob controller, float yaw) {
        freakyfriday$physicalBody(controller).yBodyRot = yaw;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD),
        require = 0)
    private float freakyfriday$getLivingPhysicalHeadField(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).yHeadRot;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD),
        require = 0)
    private void freakyfriday$setLivingPhysicalHeadField(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).yHeadRot = yaw;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD),
        require = 0)
    private float freakyfriday$getLivingPhysicalBodyField(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).yBodyRot;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD),
        require = 0)
    private void freakyfriday$setLivingPhysicalBodyField(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).yBodyRot = yaw;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Entity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD),
        require = 0)
    private float freakyfriday$getEntityPhysicalHeadField(Entity controller) {
        return freakyfriday$physicalBody(controller).yHeadRot;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Entity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD),
        require = 0)
    private void freakyfriday$setEntityPhysicalHeadField(Entity controller, float yaw) {
        freakyfriday$physicalBody(controller).yHeadRot = yaw;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Entity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD),
        require = 0)
    private float freakyfriday$getEntityPhysicalBodyField(Entity controller) {
        return freakyfriday$physicalBody(controller).yBodyRot;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Entity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD),
        require = 0)
    private void freakyfriday$setEntityPhysicalBodyField(Entity controller, float yaw) {
        freakyfriday$physicalBody(controller).yBodyRot = yaw;
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getYHeadRot()F"),
        require = 0)
    private float freakyfriday$getMobHeadYaw(Mob controller) {
        return freakyfriday$physicalBody(controller).getYHeadRot();
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;setYHeadRot(F)V"),
        require = 0)
    private void freakyfriday$setMobHeadYaw(Mob controller, float yaw) {
        freakyfriday$physicalBody(controller).setYHeadRot(yaw);
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;setYBodyRot(F)V"),
        require = 0)
    private void freakyfriday$setMobBodyYaw(Mob controller, float yaw) {
        freakyfriday$physicalBody(controller).setYBodyRot(yaw);
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getYHeadRot()F"),
        require = 0)
    private float freakyfriday$getLivingHeadYaw(LivingEntity controller) {
        return freakyfriday$physicalBody(controller).getYHeadRot();
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setYHeadRot(F)V"),
        require = 0)
    private void freakyfriday$setLivingHeadYaw(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).setYHeadRot(yaw);
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setYBodyRot(F)V"),
        require = 0)
    private void freakyfriday$setLivingBodyYaw(LivingEntity controller, float yaw) {
        freakyfriday$physicalBody(controller).setYBodyRot(yaw);
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getYHeadRot()F"),
        require = 0)
    private float freakyfriday$getEntityHeadYaw(Entity controller) {
        return freakyfriday$physicalBody(controller).getYHeadRot();
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;setYHeadRot(F)V"),
        require = 0)
    private void freakyfriday$setEntityHeadYaw(Entity controller, float yaw) {
        freakyfriday$physicalBody(controller).setYHeadRot(yaw);
    }

    @Redirect(method = "tickHeadTurn",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;setYBodyRot(F)V"),
        require = 0)
    private void freakyfriday$setEntityBodyYaw(Entity controller, float yaw) {
        freakyfriday$physicalBody(controller).setYBodyRot(yaw);
    }
}
