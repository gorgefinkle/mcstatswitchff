package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.DebugPlayerPossession;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Diagnostic-only observer for the preserved native melee goal.
 *
 * It records the actual canUse return without replacing the goal, changing
 * scheduler state, altering its owner, or supplying replacement movement.
 */
@Mixin(MeleeAttackGoal.class)
abstract class MeleeAttackGoalProbeMixin {
    @Shadow @Final protected PathfinderMob mob;
    @Shadow private long lastCanUseCheck;

    @Inject(method = "canUse", at = @At("RETURN"))
    private void freakyfriday$observeNativeMeleeEligibility(CallbackInfoReturnable<Boolean> callback) {
        if (this.mob instanceof Mob controller) {
            DebugPlayerPossession.recordMeleeGoalProbe(
                controller, ((Object) this).getClass().getSimpleName(), callback.getReturnValue(), this.lastCanUseCheck);
        }
    }
}
