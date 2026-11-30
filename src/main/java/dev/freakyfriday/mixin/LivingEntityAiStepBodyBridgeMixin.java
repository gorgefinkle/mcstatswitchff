package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.MobAiStepInvoker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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

        // Invoke Mob.aiStep directly rather than a concrete subclass override.
        // The base Mob pipeline still runs controller AI, while subclass-local
        // effects remain attached to the physical body's separate body phase.
        if (controller instanceof Mob mobController) {
            // The controller's axes are the native AI movement intent for the
            // ServerPlayer body. Do not zero them: doing so freezes the borrowed
            // Player even though navigation has produced a valid MoveControl
            // request. Player-driven controls are stored separately in
            // PlayerInputBridge and are reapplied on the Mob body's own tick.
            ((MobAiStepInvoker) (Object) mobController).freakyfriday$invokeMobAiStep();
        } else {
            controller.aiStep();
        }

        // The controller's redirected travel/move calls have already moved
        // the ServerPlayer body. A second Player.aiStep would consume the same
        // physical velocity again and cause damping/rubber-banding.
        if (physicalBody instanceof ServerPlayer) return;

        try (MindBodyContext.BodyAiStepScope ignored =
                MindBodyContext.physicalBodyAiStep(physicalBody)) {
            physicalBody.aiStep();
        }
    }
}
