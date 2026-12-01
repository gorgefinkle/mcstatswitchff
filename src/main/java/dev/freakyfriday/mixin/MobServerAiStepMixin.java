package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.MindHostRegistry;
import dev.freakyfriday.mind.PlayerInputBridge;
import dev.freakyfriday.mind.PlayerPossessionState;
import dev.freakyfriday.mind.DebugPlayerPossession;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.sensing.Sensing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keep controller-native AI running against its assigned body. For a
 * player-driven physical Mob, preserve custom species server AI and the normal
 * jump/physics phases while bypassing autonomous goals/navigation/controls.
 */
@Mixin(Mob.class)
abstract class MobServerAiStepMixin {
    @Shadow @Final private GoalSelector targetSelector;
    @Shadow @Final private GoalSelector goalSelector;
    @Unique private float freakyfriday$headYawBefore;
    @Unique private float freakyfriday$bodyYawBefore;
    @Unique private float freakyfriday$pitchBefore;
    @Unique private boolean freakyfriday$rotationCaptureActive;

    private boolean freakyfriday$isPlayerDrivenBody(Mob mob) {
        return MindBodyContext.bodyFor(mob) == mob
            && PlayerPossessionState.isPlayerControlledBody(mob);
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$observeOrSuppressPhysicalBodyAi(CallbackInfo callback) {
        Mob mob = (Mob) (Object) this;
        // The physical recipient's separate subclass phase must not run its
        // autonomous server AI a second time. A player-driven body is handled
        // more selectively below so customServerAiStep and jump physics live.
        if (MindBodyContext.isExecutingPhysicalBodyAiStep(mob)) {
            this.freakyfriday$rotationCaptureActive = false;
            callback.cancel();
            return;
        }

        // ServerPlayer has no Mob LookControl of its own. The controller's
        // LookControl therefore writes to the controller object; snapshot its
        // fields so the resulting look can be transferred to the borrowed
        // Player body at RETURN and the hidden host restored.
        Object assignedBody = MindBodyContext.bodyFor(mob);
        this.freakyfriday$rotationCaptureActive =
            MindBodyContext.isExecutingController(mob)
                && assignedBody instanceof LivingEntity physicalBody
                && !(physicalBody instanceof Mob);
        if (this.freakyfriday$rotationCaptureActive) {
            this.freakyfriday$headYawBefore = mob.yHeadRot;
            this.freakyfriday$bodyYawBefore = mob.yBodyRot;
            this.freakyfriday$pitchBefore = ((EntityRotationAccessor) (Object) mob).freakyfriday$getRawPitch();
        }

        MindHostRegistry.observeServerAiPhase(mob);
    }

    /**
     * MoveControl/navigation may write axes to the physical Mob while the
     * controller's LivingEntity.aiStep performs travel. Copy the freshly
     * computed body axes before travel, or reapply authenticated player input
     * after native/custom AI has had its turn.
     */
    @Inject(method = "serverAiStep", at = @At("RETURN"))
    private void freakyfriday$syncPhysicalMoveAxesBeforeTravel(CallbackInfo callback) {
        Mob controller = (Mob) (Object) this;
        DebugPlayerPossession.recordNativeAiPipeline(controller, "serverAiStep:return");

        if (this.freakyfriday$rotationCaptureActive) {
            Object assignedBody = MindBodyContext.bodyFor(controller);
            if (assignedBody instanceof LivingEntity physicalBody && !(physicalBody instanceof Mob)) {
                float headAfter = controller.yHeadRot;
                float bodyAfter = controller.yBodyRot;
                EntityRotationAccessor controllerRotation = (EntityRotationAccessor) (Object) controller;
                float pitchAfter = controllerRotation.freakyfriday$getRawPitch();

                // If a lower-level field redirect already wrote the body, the
                // controller values remain unchanged and must not overwrite it.
                if (headAfter != this.freakyfriday$headYawBefore)
                    physicalBody.yHeadRot = headAfter;
                if (bodyAfter != this.freakyfriday$bodyYawBefore)
                    physicalBody.yBodyRot = bodyAfter;
                if (pitchAfter != this.freakyfriday$pitchBefore)
                    ((EntityRotationAccessor) (Object) physicalBody).freakyfriday$setRawPitch(pitchAfter);

                // Keep the hidden controller's rotation state isolated.
                controller.yHeadRot = this.freakyfriday$headYawBefore;
                controller.yBodyRot = this.freakyfriday$bodyYawBefore;
                controllerRotation.freakyfriday$setRawPitch(this.freakyfriday$pitchBefore);
            }
            this.freakyfriday$rotationCaptureActive = false;
        }

        if (freakyfriday$isPlayerDrivenBody(controller)) {
            PlayerInputBridge.applyMovementInput(controller);
            return;
        }
        if (!MindBodyContext.isExecutingController(controller)) return;
        DebugPlayerPossession.recordControllerMovement(controller);
        Object assignedBody = MindBodyContext.bodyFor(controller);
        if (assignedBody instanceof Mob physicalBody && physicalBody != controller) {
            controller.xxa = physicalBody.xxa;
            controller.yya = physicalBody.yya;
            controller.zza = physicalBody.zza;

            // LivingEntity.travel may read Entity's raw yRot field directly,
            // bypassing Entity.getYRot(). The controller must use the physical
            // recipient's freshly resolved heading for this one travel phase;
            // MobAiStepBodyOwnershipMixin restores the controller's own hidden
            // rotation immediately after its shared AI step returns.
            EntityRotationAccessor controllerRotation = (EntityRotationAccessor) (Object) controller;
            EntityRotationAccessor bodyRotation = (EntityRotationAccessor) (Object) physicalBody;
            controllerRotation.freakyfriday$setRawYaw(bodyRotation.freakyfriday$getRawYaw());
            controllerRotation.freakyfriday$setRawPitch(bodyRotation.freakyfriday$getRawPitch());
            controller.yBodyRot = physicalBody.yBodyRot;
            controller.yHeadRot = physicalBody.yHeadRot;
            DebugPlayerPossession.recordMovementTranslation(
                controller, physicalBody, "serverAiStep:after-copy", null);
        }
    }

    private Mob freakyfriday$serviceOwner(Mob controller) {
        Object physicalBody = MindBodyContext.bodyFor(controller);
        // ServerPlayer has no Mob navigation/sensing/control services. Keep
        // the original controller's owner-bound services; common Entity
        // accessors and move() are redirected to the Player body.
        return physicalBody instanceof Mob bodyMob ? bodyMob : controller;
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;tick()V"))
    private void freakyfriday$suppressPlayerGoalSelectors(GoalSelector selector) {
        Mob controller = (Mob) (Object) this;
        if (!freakyfriday$isPlayerDrivenBody(controller)) {
            selector.tick();
            if (MindBodyContext.isExecutingController(controller)
                    && DebugPlayerPossession.isNativeGoalWatchEnabled(controller)) {
                String kind = selector == this.targetSelector ? "target"
                    : selector == this.goalSelector ? "goal" : "unknown";
                DebugPlayerPossession.recordNativeGoalState(controller, kind, selector);
                DebugPlayerPossession.recordNativeAiPipeline(controller, "goalSelector:" + kind);
            }
        }
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;tickRunningGoals(Z)V"))
    private void freakyfriday$suppressPlayerRunningGoals(GoalSelector selector, boolean tickAll) {
        if (!freakyfriday$isPlayerDrivenBody((Mob) (Object) this))
            selector.tickRunningGoals(tickAll);
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;tick()V"))
    private void freakyfriday$suppressPlayerNavigation(PathNavigation navigation) {
        Mob controller = (Mob) (Object) this;
        if (!freakyfriday$isPlayerDrivenBody(controller)) {
            DebugPlayerPossession.recordNativeAiPipeline(controller, "navigation:before");
            navigation.tick();
            DebugPlayerPossession.recordNativeAiPipeline(controller, "navigation:after");
            // The test probe is issued after PathNavigation.tick() so its
            // MoveControl request survives until the following MoveControl.tick().
            // Normal gameplay is unaffected unless the operator-only fixture
            // has explicitly installed a movement probe.
            if (MindBodyContext.isExecutingController(controller))
                DebugPlayerPossession.refreshControllerMovementProbe(controller);
        }
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/control/MoveControl;tick()V"))
    private void freakyfriday$suppressPlayerMoveControl(MoveControl control) {
        Mob body = (Mob) (Object) this;
        // Keep specialized MoveControl subclasses alive. PlayerInputBridge
        // feeds them a look-relative wanted position so bats and other
        // flight/hover locomotion can use their native movement implementation.
        if (!freakyfriday$isPlayerDrivenBody(body) || PlayerInputBridge.shouldTickMoveControl(body)) {
            DebugPlayerPossession.recordNativeAiPipeline(body, "moveControl:before");
            control.tick();
            DebugPlayerPossession.recordNativeAiPipeline(body, "moveControl:after");
        }
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/control/LookControl;tick()V"))
    private void freakyfriday$suppressPlayerLookControl(LookControl control) {
        if (!freakyfriday$isPlayerDrivenBody((Mob) (Object) this)) control.tick();
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;sensing:Lnet/minecraft/world/entity/ai/sensing/Sensing;"))
    private Sensing freakyfriday$physicalSensing(Mob controller) {
        return freakyfriday$serviceOwner(controller).getSensing();
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;navigation:Lnet/minecraft/world/entity/ai/navigation/PathNavigation;"))
    private PathNavigation freakyfriday$physicalNavigation(Mob controller) {
        return freakyfriday$serviceOwner(controller).getNavigation();
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;moveControl:Lnet/minecraft/world/entity/ai/control/MoveControl;"))
    private MoveControl freakyfriday$physicalMoveControl(Mob controller) {
        return freakyfriday$serviceOwner(controller).getMoveControl();
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;lookControl:Lnet/minecraft/world/entity/ai/control/LookControl;"))
    private LookControl freakyfriday$physicalLookControl(Mob controller) {
        return freakyfriday$serviceOwner(controller).getLookControl();
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;jumpControl:Lnet/minecraft/world/entity/ai/control/JumpControl;"))
    private JumpControl freakyfriday$physicalJumpControl(Mob controller) {
        return freakyfriday$serviceOwner(controller).getJumpControl();
    }
}
