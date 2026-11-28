package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.sensing.Sensing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes public Mob body services resolve against the current physical body. */
@Mixin(Mob.class)
abstract class MobBodyServicesMixin {
    @Shadow @Nullable private LivingEntity target;

    /**
     * A controller can retain an Entity reference to the player object that is
     * now its own physical body. Treating that reference as an external target
     * makes an exchanged NPC attack its own borrowed body. Reject both aliases.
     */
    @Inject(method = "getTargetUnchecked", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$hideSelfAsTarget(CallbackInfoReturnable<LivingEntity> callback) {
        Mob controller = (Mob) (Object) this;
        Object body = MindBodyContext.bodyFor(controller);
        if (target == controller || target == body) callback.setReturnValue(null);
    }

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$rejectSelfTarget(@Nullable LivingEntity newTarget, CallbackInfo callback) {
        Mob controller = (Mob) (Object) this;
        Object body = MindBodyContext.bodyFor(controller);
        if (newTarget == controller || newTarget == body) {
            target = null;
            callback.cancel();
        }
    }

    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$cannotAttackOwnPhysicalBody(LivingEntity candidate,
            CallbackInfoReturnable<Boolean> callback) {
        Mob controller = (Mob) (Object) this;
        Object body = MindBodyContext.bodyFor(controller);
        if (candidate == controller || candidate == body) callback.setReturnValue(false);
    }
    @Inject(method = "getNavigation", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$physicalNavigation(CallbackInfoReturnable<PathNavigation> callback) {
        Mob controller = (Mob) (Object) this;
        Object body = MindBodyContext.bodyFor(controller);
        if (body instanceof Mob bodyMob && bodyMob != controller)
            callback.setReturnValue(bodyMob.getNavigation());
    }

    @Inject(method = "getMoveControl", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$physicalMoveControl(CallbackInfoReturnable<MoveControl> callback) {
        Mob controller = (Mob) (Object) this;
        Object body = MindBodyContext.bodyFor(controller);
        if (body instanceof Mob bodyMob && bodyMob != controller)
            callback.setReturnValue(bodyMob.getMoveControl());
    }

    @Inject(method = "getLookControl", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$physicalLookControl(CallbackInfoReturnable<LookControl> callback) {
        Mob controller = (Mob) (Object) this;
        Object body = MindBodyContext.bodyFor(controller);
        if (body instanceof Mob bodyMob && bodyMob != controller)
            callback.setReturnValue(bodyMob.getLookControl());
    }

    @Inject(method = "getJumpControl", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$physicalJumpControl(CallbackInfoReturnable<JumpControl> callback) {
        Mob controller = (Mob) (Object) this;
        Object body = MindBodyContext.bodyFor(controller);
        if (body instanceof Mob bodyMob && bodyMob != controller)
            callback.setReturnValue(bodyMob.getJumpControl());
    }

    @Inject(method = "getSensing", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$physicalSensing(CallbackInfoReturnable<Sensing> callback) {
        Mob controller = (Mob) (Object) this;
        Object body = MindBodyContext.bodyFor(controller);
        if (body instanceof Mob bodyMob && bodyMob != controller)
            callback.setReturnValue(bodyMob.getSensing());
    }
}
