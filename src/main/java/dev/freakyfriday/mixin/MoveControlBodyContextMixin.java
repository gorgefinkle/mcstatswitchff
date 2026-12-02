package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.DebugPlayerPossession;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Passive observer for the native MoveControl boundary.
 * It does not change wanted positions, axes, rotation, speed, or operation.
 */
@Mixin(targets = "net.minecraft.world.entity.ai.control.MoveControl")
abstract class MoveControlBodyContextMixin {
    @org.spongepowered.asm.mixin.Unique private boolean freakyfriday$waypointWasActiveAtTickStart;
    @org.spongepowered.asm.mixin.Unique private String freakyfriday$operationAtTickStart = "UNKNOWN";
    @org.spongepowered.asm.mixin.Unique private static final java.lang.reflect.Field FREAKYFRIDAY_OPERATION_FIELD =
        freakyfriday$findOperationField();

    @org.spongepowered.asm.mixin.Unique
    private static java.lang.reflect.Field freakyfriday$findOperationField() {
        try {
            java.lang.reflect.Field field = MoveControl.class.getDeclaredField("operation");
            field.trySetAccessible();
            return field;
        } catch (ReflectiveOperationException | SecurityException ignored) {
            return null;
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private String freakyfriday$readOperationAtTickStart() {
        java.lang.reflect.Field field = FREAKYFRIDAY_OPERATION_FIELD;
        if (field == null || !DebugPlayerPossession.shouldObserveMoveControl(this.mob)) return "UNKNOWN";
        try {
            Object value = field.get(this);
            return value instanceof Enum<?> state ? state.name() : "UNKNOWN";
        } catch (IllegalAccessException | SecurityException ignored) {
            return "UNKNOWN";
        }
    }
    @Shadow @Final protected Mob mob;
    @Shadow protected double wantedX;
    @Shadow protected double wantedY;
    @Shadow protected double wantedZ;
    @Shadow protected double speedModifier;
    @Shadow protected float strafeForwards;
    @Shadow protected float strafeRight;

    private void freakyfriday$record(String stage) {
        DebugPlayerPossession.recordMoveControlState(
            this.mob, stage,
            this.wantedX, this.wantedY, this.wantedZ, this.speedModifier,
            this.strafeForwards, this.strafeRight,
            this.freakyfriday$operationAtTickStart,
            ((MoveControl) (Object) this).hasWanted());
    }

    @Inject(method = "setWantedPosition(DDDD)V", at = @At("TAIL"), require = 0)
    private void freakyfriday$traceWantedPosition(
            double x, double y, double z, double speed, CallbackInfo callback) {
        this.freakyfriday$record("setWantedPosition");
    }

    @Inject(method = "strafe(FF)V", at = @At("TAIL"), require = 0)
    private void freakyfriday$traceStrafe(
            float forwards, float right, CallbackInfo callback) {
        this.freakyfriday$record("strafe");
    }

    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void freakyfriday$traceTickHead(CallbackInfo callback) {
        this.freakyfriday$operationAtTickStart = this.freakyfriday$readOperationAtTickStart();
        this.freakyfriday$waypointWasActiveAtTickStart =
            "MOVE_TO".equals(this.freakyfriday$operationAtTickStart);
        this.freakyfriday$record("tick:head");
    }

    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void freakyfriday$traceTickTail(CallbackInfo callback) {
        this.freakyfriday$record("tick:return");
        DebugPlayerPossession.recordMoveControlFacing(
            this.mob, this.wantedX, this.wantedZ,
            this.freakyfriday$waypointWasActiveAtTickStart,
            this.freakyfriday$operationAtTickStart);
        this.freakyfriday$waypointWasActiveAtTickStart = false;
        this.freakyfriday$operationAtTickStart = "UNKNOWN";
    }
}
