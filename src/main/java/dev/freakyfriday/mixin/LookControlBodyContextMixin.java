package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.DebugPlayerPossession;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * LookControl writes rotation fields directly in 26.2. Those writes bypass
 * Entity/LivingEntity setters, so route its direct field access to the body.
 */
@Mixin(targets = "net.minecraft.world.entity.ai.control.LookControl")
abstract class LookControlBodyContextMixin {
    @Shadow @Final protected Mob mob;
    @Shadow protected double wantedX;
    @Shadow protected double wantedY;
    @Shadow protected double wantedZ;
    @Shadow public abstract boolean isLookingAtTarget();

    @Inject(method = "setLookAt(Lnet/minecraft/world/entity/Entity;FF)V", at = @At("TAIL"), require = 0)
    private void freakyfriday$traceEntityLookRequest(
            Entity target, float yawSpeed, float pitchSpeed, CallbackInfo callback) {
        DebugPlayerPossession.recordLookControlState(
            this.mob, "setLookAt(entity)", target, this.wantedX, this.wantedY, this.wantedZ, true);
    }

    @Inject(method = "setLookAt(DDDFF)V", at = @At("TAIL"), require = 0)
    private void freakyfriday$traceCoordinateLookRequest(
            double x, double y, double z, float yawSpeed, float pitchSpeed, CallbackInfo callback) {
        DebugPlayerPossession.recordLookControlState(
            this.mob, "setLookAt(coords)", null, this.wantedX, this.wantedY, this.wantedZ, true);
    }

    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void freakyfriday$traceLookControlTick(CallbackInfo callback) {
        DebugPlayerPossession.recordLookControlState(
            this.mob, "tick:return", null, this.wantedX, this.wantedY, this.wantedZ,
            this.isLookingAtTarget());
    }

    private LivingEntity freakyfriday$body(Entity controller) {
        return (LivingEntity) MindBodyContext.bodyFor(controller);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getMobHead(Mob controller) {
        return freakyfriday$body(controller).getYHeadRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setMobHead(Mob controller, float yaw) {
        freakyfriday$body(controller).setYHeadRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getMobBody(Mob controller) {
        return freakyfriday$body(controller).yBodyRot;
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setMobBody(Mob controller, float yaw) {
        freakyfriday$body(controller).setYBodyRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;xRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getMobPitch(Mob controller) {
        return freakyfriday$body(controller).getXRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;xRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setMobPitch(Mob controller, float yaw) {
        freakyfriday$body(controller).setXRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;yRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getMobYaw(Mob controller) {
        return freakyfriday$body(controller).getYRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;yRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setMobYaw(Mob controller, float yaw) {
        freakyfriday$body(controller).setYRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getLivingEntityHead(LivingEntity controller) {
        return freakyfriday$body(controller).getYHeadRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setLivingEntityHead(LivingEntity controller, float yaw) {
        freakyfriday$body(controller).setYHeadRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getLivingEntityBody(LivingEntity controller) {
        return freakyfriday$body(controller).yBodyRot;
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setLivingEntityBody(LivingEntity controller, float yaw) {
        freakyfriday$body(controller).setYBodyRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;xRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getLivingEntityPitch(LivingEntity controller) {
        return freakyfriday$body(controller).getXRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;xRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setLivingEntityPitch(LivingEntity controller, float yaw) {
        freakyfriday$body(controller).setXRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getLivingEntityYaw(LivingEntity controller) {
        return freakyfriday$body(controller).getYRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;yRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setLivingEntityYaw(LivingEntity controller, float yaw) {
        freakyfriday$body(controller).setYRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getEntityHead(Entity controller) {
        return freakyfriday$body(controller).getYHeadRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;yHeadRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setEntityHead(Entity controller, float yaw) {
        freakyfriday$body(controller).setYHeadRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getEntityBody(Entity controller) {
        return freakyfriday$body(controller).yBodyRot;
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;yBodyRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setEntityBody(Entity controller, float yaw) {
        freakyfriday$body(controller).setYBodyRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;xRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getEntityPitch(Entity controller) {
        return freakyfriday$body(controller).getXRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;xRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setEntityPitch(Entity controller, float yaw) {
        freakyfriday$body(controller).setXRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;yRot:F",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private float freakyfriday$getEntityYaw(Entity controller) {
        return freakyfriday$body(controller).getYRot();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;yRot:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void freakyfriday$setEntityYaw(Entity controller, float yaw) {
        freakyfriday$body(controller).setYRot(yaw);
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;x:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getMobX(Mob controller) {
        return freakyfriday$body(controller).getX();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;y:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getMobY(Mob controller) {
        return freakyfriday$body(controller).getY();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Mob;z:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getMobZ(Mob controller) {
        return freakyfriday$body(controller).getZ();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;x:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getLivingEntityX(LivingEntity controller) {
        return freakyfriday$body(controller).getX();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;y:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getLivingEntityY(LivingEntity controller) {
        return freakyfriday$body(controller).getY();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;z:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getLivingEntityZ(LivingEntity controller) {
        return freakyfriday$body(controller).getZ();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;x:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getEntityX(Entity controller) {
        return freakyfriday$body(controller).getX();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;y:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getEntityY(Entity controller) {
        return freakyfriday$body(controller).getY();
    }

    @Redirect(method = "tick",
        at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;z:D",
            opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private double freakyfriday$getEntityZ(Entity controller) {
        return freakyfriday$body(controller).getZ();
    }

    @Redirect(method = "tick",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getHeadHeight()F"), require = 0)
    private float freakyfriday$getMobPhysicalHeadHeight(Mob controller) {
        return freakyfriday$body(controller).getEyeHeight();
    }

    @Redirect(method = "tick",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getHeadHeight()F"), require = 0)
    private float freakyfriday$getLivingEntityPhysicalHeadHeight(LivingEntity controller) {
        return freakyfriday$body(controller).getEyeHeight();
    }

    @Redirect(method = "tick",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getHeadHeight()F"), require = 0)
    private float freakyfriday$getEntityPhysicalHeadHeight(Entity controller) {
        return freakyfriday$body(controller).getEyeHeight();
    }

}
