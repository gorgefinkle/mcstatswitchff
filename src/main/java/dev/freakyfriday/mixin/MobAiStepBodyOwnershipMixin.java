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
 * The Mob-to-Mob path does not invoke the donor's full aiStep. It redirects
 * the serverAiStep call from the receiving body's native LivingEntity.aiStep
 * to the donor at vanilla's original call site. The controller-side wrapper
 * remains only for the separate ServerPlayer possession path.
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
                // Mob-to-Mob must be routed from the receiving body's native
                // LivingEntity.aiStep serverAiStep call site. Calling the
                // donor's full or partial aiStep here would change vanilla's
                // execution order and reintroduce split physical state.
                throw new IllegalStateException(
                    "Mob-to-Mob controller aiStep invoked outside the receiving body's native call site");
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

        // Physical body invocation runs its complete native Mob.aiStep. The
        // serverAiStep call inside LivingEntity.aiStep is redirected by
        // LivingEntityAiStepBodyBridgeMixin at the exact vanilla call site.
        original.call();
    }
}
