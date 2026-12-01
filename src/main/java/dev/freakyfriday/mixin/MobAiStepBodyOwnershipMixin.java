package dev.freakyfriday.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import dev.freakyfriday.mind.MobAiStepInvoker;

/**
 * During a mind-controller aiStep, retain the base LivingEntity AI/physics
 * phase but do not execute Mob's recipient-specific upkeep against a different
 * body's physical state (for example, Zombie daylight burning on a Creeper).
 *
 * Concrete subclass overrides still run before/after their call to
 * super.aiStep(). The physical recipient runs its own full Mob.aiStep upkeep
 * in the separate body phase.
 */
@Mixin(Mob.class)
abstract class MobAiStepBodyOwnershipMixin extends LivingEntity implements MobAiStepInvoker {
    protected MobAiStepBodyOwnershipMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @Invoker("aiStep")
    @Override
    public abstract void freakyfriday$invokeMobAiStep();
    @WrapMethod(method = "aiStep")
    private void freakyfriday$controllerRunsSharedAiButNotMobBodyUpkeep(Operation<Void> original) {
        Mob controller = (Mob) (Object) this;
        if (MindBodyContext.isExecutingPhysicalBodyAiStep(controller)) {
            // Shared movement/physics already ran through the controller.
            // Concrete subclass code around super.aiStep() still executes.
            return;
        }
        if (MindBodyContext.isExecutingController(controller)) {
            // Travel uses Entity's raw rotation fields on some paths, so mirror
            // the physical body's current orientation for the shared controller
            // AI/physics phase. Do not leave this copy on the hidden controller:
            // that same Mob object can be another body's physical recipient.
            EntityRotationAccessor rotation = (EntityRotationAccessor) (Object) controller;
            float originalYaw = rotation.freakyfriday$getRawYaw();
            float originalPitch = rotation.freakyfriday$getRawPitch();
            float originalHeadYaw = this.yHeadRot;
            float originalBodyYaw = this.yBodyRot;
            try {
                super.aiStep();
            } finally {
                rotation.freakyfriday$setRawYaw(originalYaw);
                rotation.freakyfriday$setRawPitch(originalPitch);
                this.yHeadRot = originalHeadYaw;
                this.yBodyRot = originalBodyYaw;
            }
            return;
        }
        original.call();
    }
}
