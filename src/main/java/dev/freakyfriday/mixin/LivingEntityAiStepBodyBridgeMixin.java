package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.DebugPlayerPossession;
import dev.freakyfriday.mind.MobAiStepInvoker;
import dev.freakyfriday.mind.MobServerAiStepInvoker;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;


/**
 * Separates controller decision-making from recipient physics:
 * - Mob-to-Mob runs the controller's native serverAiStep against recipient-owned controls;
 * - the recipient then runs its complete own LivingEntity/Mob aiStep and travel;
 * - ServerPlayer possession retains its legacy route pending connected-client validation.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityAiStepBodyBridgeMixin {
    /**
     * The Mob controller's AI phase must not move its Player recipient using
     * Mob travel. The resulting axes are transferred to the ServerPlayer,
     * whose own Player.aiStep/travel resolves movement and collision.
     */
    @WrapOperation(
        method = "aiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;travel(Lnet/minecraft/world/phys/Vec3;)V")
    )
    private void freakyfriday$skipMobTravelForPlayerRecipient(
            LivingEntity controller, net.minecraft.world.phys.Vec3 input, Operation<Void> original) {
        if (controller instanceof Mob mob && MindBodyContext.isExecutingController(mob)
                && MindBodyContext.bodyFor(mob) instanceof Mob bodyMob) {
            DebugPlayerPossession.recordMovementTranslation(
                mob, bodyMob, "LivingEntity.travel:input", input);
        }
        if (controller instanceof Mob mob
                && MindBodyContext.isExecutingController(mob)
                && MindBodyContext.bodyFor(mob) instanceof ServerPlayer) {
            return;
        }
        original.call(controller, input);
    }

    /**
     * Keep the original vanilla call position inside the receiving body's
     * LivingEntity.aiStep, but execute the incoming controller's native
     * Mob.serverAiStep. This preserves the exact 26.2 order: body preparation
     * and applyInput, controller goals/navigation/controls, then body jump,
     * travel and collision integration.
     */
    @WrapOperation(
        method = "aiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;serverAiStep()V")
    )
    private void freakyfriday$runIncomingMindAtNativeAiCallSite(
            LivingEntity physicalBody, Operation<Void> original) {
        if (MindBodyContext.isExecutingPhysicalBodyAiStep(physicalBody)
                && physicalBody instanceof Mob
                && MindBodyContext.controllerFor(physicalBody) instanceof Mob controller
                && controller != physicalBody) {
            ((MobServerAiStepInvoker) (Object) controller).freakyfriday$invokeServerAiStep();
            return;
        }
        original.call(physicalBody);
    }

    /** Preserve controller-generated axes while the Player body runs its own aiStep. */
    @WrapOperation(
        method = "aiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;applyInput()V")
    )
    private void freakyfriday$keepNpcAxesOnServerPlayer(
            LivingEntity physicalBody, Operation<Void> original) {
        if (physicalBody instanceof ServerPlayer
                && MindBodyContext.controllerFor(physicalBody) instanceof Mob) {
            return;
        }
        original.call(physicalBody);
    }
    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;aiStep()V")
    )
    private void freakyfriday$runControllerAndBodyAiSteps(LivingEntity physicalBody, Operation<Void> original) {
        LivingEntity controller = (LivingEntity) MindBodyContext.controllerFor(physicalBody);
        if (controller == physicalBody) {
            controller.aiStep();
            return;
        }

        if (physicalBody instanceof ServerPlayer player && controller instanceof Mob mobController) {
            // This Mob host is also the player's physical Mob body. Its axes
            // may still contain the player's previous WASD input. Isolate those
            // axes while the NPC mind runs its native goal/navigation phase.
            // PlayerInputBridge keeps the player-mind controls separately and
            // reapplies them when the Mob physical body receives its own tick.
            float playerMindXxa = mobController.xxa;
            float playerMindYya = mobController.yya;
            float playerMindZza = mobController.zza;
            float npcMindXxa;
            float npcMindYya;
            float npcMindZza;
            mobController.xxa = 0.0F;
            mobController.yya = 0.0F;
            mobController.zza = 0.0F;
            try {
                // Run the donor Mob's real base AI phase: goals, sensing,
                // navigation, MoveControl, LookControl and custom AI.
                // A separate travel wrapper below suppresses only Mob travel
                // when this controller is inhabiting a ServerPlayer.
                ((MobAiStepInvoker) (Object) mobController).freakyfriday$invokeMobAiStep();
            } finally {
                npcMindXxa = mobController.xxa;
                npcMindYya = mobController.yya;
                npcMindZza = mobController.zza;
                // Restore the axes reserved for the player's mind controlling
                // the physical Mob. Never let the NPC mind overwrite them.
                mobController.xxa = playerMindXxa;
                mobController.yya = playerMindYya;
                mobController.zza = playerMindZza;
            }

            // Transfer the NPC mind's movement output to the original Player
            // body, then let Player.aiStep/travel apply the correct Player
            // yaw, gravity, acceleration and collision handling.
            // Mob MoveControl encodes its scalar movement speed into the
            // controller's travel vector (for example 0.1 forward). Player
            // travel applies the Player's own movement-speed attribute again,
            // so forwarding that scalar unchanged applies speed twice and
            // makes the borrowed Player appear frozen. Preserve the native AI
            // direction, normalize only its magnitude, and let the physical
            // Player's own attributes/physics set the actual body speed.
            double npcIntentLength = Math.sqrt(
                npcMindXxa * npcMindXxa + npcMindYya * npcMindYya + npcMindZza * npcMindZza);
            if (npcIntentLength > 1.0E-6) {
                player.xxa = (float) (npcMindXxa / npcIntentLength);
                player.yya = (float) (npcMindYya / npcIntentLength);
                player.zza = (float) (npcMindZza / npcIntentLength);
            } else {
                player.xxa = 0.0F;
                player.yya = 0.0F;
                player.zza = 0.0F;
            }
            original.call(physicalBody);
            return;
        }
        if (physicalBody instanceof Mob && controller instanceof Mob) {
            // Run the receiving Mob's own full subclass and shared aiStep.
            // Only the native serverAiStep call *inside* LivingEntity.aiStep
            // is redirected to the donor, at vanilla's original call site.
            try (MindBodyContext.BodyAiStepScope ignored =
                    MindBodyContext.physicalBodyAiStep(physicalBody)) {
                original.call(physicalBody);
            }
            return;
        }

        // Fallback for any future LivingEntity pairing that is not a Mob/Mob
        // or Mob/ServerPlayer pair. Do not silently invent a partial transfer.
        boolean recipientOwnsMobControls = physicalBody instanceof Mob;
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

        // The legacy Player route already ran controller-side shared physics;
        // a second Player.aiStep would consume the same physical velocity again.
        if (physicalBody instanceof ServerPlayer) return;

        try (MindBodyContext.BodyAiStepScope ignored =
                MindBodyContext.physicalBodyAiStep(physicalBody)) {
            physicalBody.aiStep();
        }
    }
}
