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
import dev.freakyfriday.mind.MobServerAiStepInvoker;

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
abstract class MobAiStepBodyOwnershipMixin extends LivingEntity implements MobAiStepInvoker, MobServerAiStepInvoker {
    protected MobAiStepBodyOwnershipMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @Invoker("aiStep")
    @Override
    public abstract void freakyfriday$invokeMobAiStep();

    @Invoker("serverAiStep")
    @Override
    public abstract void freakyfriday$invokeServerAiStep();
    @WrapMethod(method = "aiStep")
    private void freakyfriday$separateMindDecisionFromBodyPhysics(Operation<Void> original) {
        Mob controller = (Mob) (Object) this;
        if (MindBodyContext.isExecutingController(controller)) {
            Object physicalBody = MindBodyContext.bodyFor(controller);
            if (physicalBody instanceof Mob) {
                // Mob-to-Mob: run only the incoming mind's native AI decision
                // phase on its original host. The receiving Mob will execute
                // the complete LivingEntity/Mob aiStep, including jump,
                // gravity, travel and collision, on its own physical object.
                // MobServerAiStepMixin redirects navigation and controls to
                // this receiving Mob and suppresses its autonomous AI phase.
                ((MobServerAiStepInvoker) (Object) controller).freakyfriday$invokeServerAiStep();
                return;
            }

            // Player recipients retain the existing, separately engineered
            // possession route until its connected-client acceptance gate is
            // independently satisfied.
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

        // The physical body must run its own complete Mob.aiStep. Its own
        // serverAiStep is independently suppressed by MobServerAiStepMixin
        // while this physical-body scope is active.
        original.call();
    }
}
}
