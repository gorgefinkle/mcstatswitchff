package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.MindHostRegistry;
import dev.freakyfriday.mind.PlayerInputBridge;
import dev.freakyfriday.mind.PlayerPossessionState;
import dev.freakyfriday.mixin.MobHeadRotationInvoker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.sensing.Sensing;
import org.spongepowered.asm.mixin.Mixin;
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
            callback.cancel();
            return;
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
        if (freakyfriday$isPlayerDrivenBody(controller)) {
            PlayerInputBridge.applyMovementInput(controller);
            return;
        }
        if (!MindBodyContext.isExecutingController(controller)) return;
        // Mob.tick's LivingEntity super phase is bridged to the physical body,
        // so the controller's normal tickHeadTurn would otherwise be skipped.
        // Run that native final rotation phase here, after LookControl and
        // before LivingEntity.travel, with field accesses routed to the body.
        ((MobHeadRotationInvoker) (Object) controller)
            .freakyfriday$invokeTickHeadTurn(controller.getYRot(), 0.0F);

        Object assignedBody = MindBodyContext.bodyFor(controller);
        if (assignedBody instanceof Mob physicalBody && physicalBody != controller) {
            controller.xxa = physicalBody.xxa;
            controller.yya = physicalBody.yya;
            controller.zza = physicalBody.zza;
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
        if (!freakyfriday$isPlayerDrivenBody((Mob) (Object) this)) selector.tick();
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
        if (!freakyfriday$isPlayerDrivenBody((Mob) (Object) this)) navigation.tick();
    }

    @Redirect(method = "serverAiStep",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/control/MoveControl;tick()V"))
    private void freakyfriday$suppressPlayerMoveControl(MoveControl control) {
        Mob body = (Mob) (Object) this;
        // Keep specialized MoveControl subclasses alive. PlayerInputBridge
        // feeds them a look-relative wanted position so bats and other
        // flight/hover locomotion can use their native movement implementation.
        if (!freakyfriday$isPlayerDrivenBody(body) || control.getClass() != MoveControl.class)
            control.tick();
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
