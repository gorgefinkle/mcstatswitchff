package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Runs controller AI and recipient-specific AI in separate phases:
 * - controller.aiStep() keeps the donor's full native decision behavior;
 * - physicalBody.aiStep() keeps species-specific recipient behavior;
 * - shared LivingEntity movement/physics executes only in the controller phase.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityAiStepBodyBridgeMixin {
    @Redirect(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;aiStep()V")
    )
    private void freakyfriday$runControllerAndBodyAiSteps(LivingEntity physicalBody) {
        LivingEntity controller = (LivingEntity) MindBodyContext.controllerFor(physicalBody);
        if (controller == physicalBody) {
            controller.aiStep();
            return;
        }

        // Mob MoveControl writes movement axes onto the recipient Mob,
        // while the donor's LivingEntity.aiStep reads its own xxa/yya/zza
        // fields directly. Feed those recipient axes into the controller for
        // this one physical travel phase, then copy the decayed values back.
        // When the body is a ServerPlayer, its Mob controller owns its own
        // MoveControl and must keep the axes it generated itself.
        boolean recipientOwnsMobControls = physicalBody instanceof net.minecraft.world.entity.Mob;
        if (recipientOwnsMobControls) {
            controller.xxa = physicalBody.xxa;
            controller.yya = physicalBody.yya;
            controller.zza = physicalBody.zza;
        }

        controller.aiStep();

        // Do not copy the controller's post-travel axes back over the
        // physical body's freshly queued MoveControl intent. The controller
        // axes were refreshed from the body at serverAiStep RETURN above.

        try (MindBodyContext.BodyAiStepScope ignored =
                MindBodyContext.physicalBodyAiStep(physicalBody)) {
            physicalBody.aiStep();
        }
    }
}
