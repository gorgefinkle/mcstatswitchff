package dev.freakyfriday.mind;

import com.mojang.authlib.GameProfile;
import dev.freakyfriday.mixin.EntityRotationAccessor;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/**
 * Operator-only 26.2 live-server fixture. Uses a real ServerPlayer registered
 * through PlayerList with an embedded connection; the player's normal entity
 * tick is then driven by the server rather than being called by this fixture.
 */
public final class DebugPlayerPossession {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, String> NATIVE_TARGET_GOALS = new HashMap<>();
    private static final Map<UUID, String> NATIVE_GOALS = new HashMap<>();
    private static final Map<UUID, java.util.ArrayDeque<String>> NATIVE_AI_PIPELINE = new HashMap<>();
    private static final Map<UUID, java.util.ArrayDeque<String>> NATIVE_MELEE_GOAL_PROBES = new HashMap<>();
    private static final Map<UUID, java.util.ArrayDeque<String>> NATIVE_BODY_FACING = new HashMap<>();
    private static final Map<UUID, java.util.ArrayDeque<String>> NATIVE_LOOK_CONTROL = new HashMap<>();
    private static final Map<UUID, java.util.ArrayDeque<String>> NATIVE_MOVE_CONTROL = new HashMap<>();
    private static final Map<UUID, Integer> NATIVE_MOVE_CONTROL_FACING_TICKS = new HashMap<>();
    private static final Map<UUID, Double> NATIVE_MOVE_CONTROL_FACING_LATEST_DOT = new HashMap<>();
    private static final java.util.Set<UUID> NATIVE_MOVE_CONTROL_FACING_INVALID = new java.util.HashSet<>();
    private static final Map<UUID, java.util.ArrayDeque<String>> NATIVE_MOVE_CONTROL_FACING = new HashMap<>();
    // Preserve the first violating sample separately from the rolling tail.
    // Otherwise the transient event that set the failure flag can age out
    // before the diagnostic prints the trace.
    private static final Map<UUID, String> NATIVE_MOVE_CONTROL_FACING_FIRST_INVALID = new HashMap<>();
    private static final Map<UUID, java.util.ArrayDeque<String>> NATIVE_MOVEMENT_TRANSLATION = new HashMap<>();
    private static final Map<UUID, java.util.ArrayDeque<String>> NATIVE_ENTITY_MOVE = new HashMap<>();
    private static final Map<UUID, Integer> NATIVE_BODY_FACING_MOVING_TICKS = new HashMap<>();
    private static final Map<UUID, Double> NATIVE_BODY_FACING_LATEST_DOT = new HashMap<>();
    private static final java.util.Set<UUID> NATIVE_GOAL_WATCH = new java.util.HashSet<>();
    private static volatile float LAST_CONTROLLER_XXA;
    private static volatile float LAST_CONTROLLER_YYA;
    private static volatile float LAST_CONTROLLER_ZZA;
    private static volatile boolean LAST_MOVE_HAS_WANTED;
    private static volatile double LAST_MOVE_WANTED_X;
    private static volatile double LAST_MOVE_WANTED_Y;
    private static volatile double LAST_MOVE_WANTED_Z;
    private static volatile Vec3 LAST_PHYSICAL_PLAYER_VELOCITY = Vec3.ZERO;
    private static volatile float LAST_CONTROLLER_SPEED;
    private static volatile double LAST_CONTROLLER_MOVEMENT_ATTRIBUTE;
    private static volatile double LAST_MOVE_SPEED_MODIFIER;
    private static volatile float LAST_PLAYER_SPEED;
    private static volatile double LAST_PLAYER_MOVEMENT_ATTRIBUTE;

    private DebugPlayerPossession() {}

    /** Return only the newest few samples for compact RCON-safe diagnostics. */
    private static String recentTrace(java.util.ArrayDeque<String> trace, int maxSamples) {
        if (trace == null || trace.isEmpty()) return "none";
        java.util.ArrayList<String> recent = new java.util.ArrayList<>(trace);
        int start = Math.max(0, recent.size() - Math.max(1, maxSamples));
        return String.join(" | ", recent.subList(start, recent.size()));
    }

    /** Diagnostic-only watch of native target/goal selector state for a chosen controller. */
    public static void watchNativeGoals(Mob controller) {
        if (controller == null) return;
        UUID id = controller.getUUID();
        NATIVE_GOAL_WATCH.add(id);
        NATIVE_TARGET_GOALS.remove(id);
        NATIVE_GOALS.remove(id);
        NATIVE_AI_PIPELINE.remove(id);
        NATIVE_MELEE_GOAL_PROBES.remove(id);
        NATIVE_BODY_FACING.remove(id);
        NATIVE_LOOK_CONTROL.remove(id);
        NATIVE_MOVE_CONTROL.remove(id);
        NATIVE_MOVE_CONTROL_FACING_TICKS.put(id, 0);
        NATIVE_MOVE_CONTROL_FACING_LATEST_DOT.remove(id);
        NATIVE_MOVE_CONTROL_FACING_INVALID.remove(id);
        NATIVE_MOVE_CONTROL_FACING.remove(id);
        NATIVE_MOVE_CONTROL_FACING_FIRST_INVALID.remove(id);
        NATIVE_MOVEMENT_TRANSLATION.remove(id);
        NATIVE_ENTITY_MOVE.remove(id);
        NATIVE_BODY_FACING_MOVING_TICKS.put(id, 0);
        NATIVE_BODY_FACING_LATEST_DOT.remove(id);
    }

    public static boolean isNativeGoalWatchEnabled(Mob controller) {
        return controller != null && NATIVE_GOAL_WATCH.contains(controller.getUUID());
    }

    public static void recordNativeGoalState(Mob controller, String kind, GoalSelector selector) {
        UUID id = controller.getUUID();
        String goals = selector.getAvailableGoals().stream()
            .map(goal -> goal.getPriority() + ":" + goal.getGoal().getClass().getSimpleName()
                + ":flags=" + goal.getFlags() + ":running=" + goal.isRunning())
            .sorted()
            .collect(java.util.stream.Collectors.joining(","));
        String locks = selector.lockedFlags.entrySet().stream()
            .map(lock -> lock.getKey() + ":" + lock.getValue().getGoal().getClass().getSimpleName())
            .sorted()
            .collect(java.util.stream.Collectors.joining(","));
        String active = "disabled=" + selector.disabledFlags
            + ";locks=" + locks + ";goals=" + goals;
        if ("target".equals(kind)) NATIVE_TARGET_GOALS.put(id, active);
        else if ("goal".equals(kind)) NATIVE_GOALS.put(id, active);
    }


    /**
     * Captures the live body-service state at a native AI pipeline boundary.
     * This trace is strictly opt-in and bounded; normal gameplay allocates
     * nothing and performs no extra path/control inspection.
     */
    public static void recordNativeAiPipeline(Mob controller, String stage) {
        if (!isNativeGoalWatchEnabled(controller)) return;
        Object assignedBody = MindBodyContext.bodyFor(controller);
        if (!(assignedBody instanceof Mob body) || body == controller) return;

        var navigation = body.getNavigation();
        var moveControl = body.getMoveControl();
        String sample = stage
            + "{pos=" + vector(body.position())
            + ",yaw=" + String.format(java.util.Locale.ROOT, "%.1f", body.getYRot())
            + ",axes=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f",
                body.xxa, body.yya, body.zza)
            + ",navDone=" + navigation.isDone()
            + ",move=" + moveControl.hasWanted()
            + ",wanted=" + String.format(java.util.Locale.ROOT, "%.1f,%.1f,%.1f",
                moveControl.getWantedX(), moveControl.getWantedY(), moveControl.getWantedZ())
            + "}";
        java.util.ArrayDeque<String> trace =
            NATIVE_AI_PIPELINE.computeIfAbsent(controller.getUUID(), ignored -> new java.util.ArrayDeque<>());
        if (trace.size() >= 32) trace.removeFirst();
        trace.addLast(sample);
    }

    public static String nativeAiPipelineState(Mob controller) {
        return controller == null ? "no-controller"
            : recentTrace(NATIVE_AI_PIPELINE.get(controller.getUUID()), 2);
    }

    /** Records the real MeleeAttackGoal.canUse result and its recipient-side prerequisites. */
    public static void recordMeleeGoalProbe(Mob controller, String goalName, boolean canUse, long lastCanUseCheck) {
        if (!isNativeGoalWatchEnabled(controller)) return;
        Object assignedBody = MindBodyContext.bodyFor(controller);
        if (!(assignedBody instanceof Mob body) || body == controller) return;

        net.minecraft.world.entity.LivingEntity target = controller.getTargetUnchecked();
        var navigation = body.getNavigation();
        boolean targetAlive = target != null && target.isAlive();
        boolean canAttack = target != null && controller.canAttack(target);
        boolean visible = target != null && body.getSensing().hasLineOfSight(target);
        boolean pathAvailable = target != null && navigation.createPath(target, 0) != null;
        double distance = target == null ? -1.0 : body.distanceTo(target);
        long currentGameTime = body.level().getGameTime();
        long canUseCheckAge = currentGameTime - lastCanUseCheck;
        String sample = goalName + "{canUse=" + canUse
            + ",worldTime=" + currentGameTime
            + ",lastCanUseCheck=" + lastCanUseCheck
            + ",checkAge=" + canUseCheckAge
            + ",target=" + (target == null ? "none" : target.getType())
            + ",alive=" + targetAlive
            + ",canAttack=" + canAttack
            + ",visible=" + visible
            + ",pathAvailable=" + pathAvailable
            + ",navDone=" + navigation.isDone()
            + ",distance=" + String.format(java.util.Locale.ROOT, "%.2f", distance)
            + ",body=" + body.getType()
            + ",bodyPos=" + vector(body.position()) + "}";
        java.util.ArrayDeque<String> trace =
            NATIVE_MELEE_GOAL_PROBES.computeIfAbsent(controller.getUUID(), ignored -> new java.util.ArrayDeque<>());
        if (trace.size() >= 12) trace.removeFirst();
        trace.addLast(sample);
    }

    public static String nativeMeleeGoalProbe(Mob controller) {
        if (controller == null) return "no-controller";
        var trace = NATIVE_MELEE_GOAL_PROBES.get(controller.getUUID());
        if (trace == null || trace.isEmpty()) return "none";
        return String.join(" | ", trace);
    }

    /**
     * Bounded trace and acceptance tally for the heading applied at the end of
     * each physical-body tick. Only actual horizontal movement samples count:
     * the body must face the direction it resolved during that tick. Idle head
     * tracking is not incorrectly compared with the body's net journey vector.
     */
    public static void recordBodyFacing(Mob controller, Mob body, Vec3 displacement) {
        if (controller == null || body == null || !isNativeGoalWatchEnabled(controller)) return;
        float actualYaw = body.getYRot();
        float actualHeadYaw = body.getYHeadRot();
        float actualBodyYaw = body.yBodyRot;
        double lengthSquared = displacement.x * displacement.x + displacement.z * displacement.z;
        boolean moved = lengthSquared >= 1.0E-6;
        float expectedYaw = !moved
            ? actualYaw
            : (float) (Math.toDegrees(Math.atan2(displacement.z, displacement.x)) - 90.0);
        double facingDot = 1.0;
        if (moved) {
            double yawRadians = Math.toRadians(actualYaw);
            double forwardX = -Math.sin(yawRadians);
            double forwardZ = Math.cos(yawRadians);
            double horizontalLength = Math.sqrt(lengthSquared);
            facingDot = (forwardX * displacement.x + forwardZ * displacement.z) / horizontalLength;
            UUID controllerId = controller.getUUID();
            NATIVE_BODY_FACING_MOVING_TICKS.merge(controllerId, 1, Integer::sum);
            NATIVE_BODY_FACING_LATEST_DOT.put(controllerId, facingDot);
            // Keep any transient misalignment in the historical trace, but let
            // current acceptance reflect the latest movement after the body
            // has had a chance to turn from its previous orientation.
        }

        // Retain only the actual misaligned movement ticks. These samples let
        // the fixture pinpoint whether native LookControl/MoveControl heading
        // is overwritten before or after the body's travel/collision phase.
        if (!moved || facingDot >= 0.90) return;
        float rawYaw = ((EntityRotationAccessor) (Object) body).freakyfriday$getRawYaw();
        String sample = "t=" + body.level().getGameTime()
            + ",d=" + String.format(java.util.Locale.ROOT, "%.3f,%.3f", displacement.x, displacement.z)
            + ",yaw=" + String.format(java.util.Locale.ROOT, "%.1f/%.1f/%.1f",
                rawYaw, actualYaw, actualHeadYaw)
            + ",body=" + String.format(java.util.Locale.ROOT, "%.1f", actualBodyYaw)
            + ",want=" + String.format(java.util.Locale.ROOT, "%.1f", expectedYaw)
            + ",dot=" + String.format(java.util.Locale.ROOT, "%.2f", facingDot);
        java.util.ArrayDeque<String> trace =
            NATIVE_BODY_FACING.computeIfAbsent(controller.getUUID(), ignored -> new java.util.ArrayDeque<>());
        if (trace.size() >= 4) trace.removeFirst();
        trace.addLast(sample);
    }

    /**
     * Validate the newest actual movement sample, not a transient first step
     * while the body is rotating from its previous heading. Earlier violations
     * remain available in nativeBodyFacingState for audit diagnostics.
     */
    public static boolean nativeBodyFacingValid(Mob controller) {
        if (controller == null) return false;
        UUID id = controller.getUUID();
        Double latestDot = NATIVE_BODY_FACING_LATEST_DOT.get(id);
        return NATIVE_BODY_FACING_MOVING_TICKS.getOrDefault(id, 0) > 0
            && latestDot != null && latestDot >= 0.90;
    }

    public static String nativeBodyFacingState(Mob controller) {
        return controller == null ? "no-controller"
            : recentTrace(NATIVE_BODY_FACING.get(controller.getUUID()), 2);
    }

    /**
     * Observe the native LookControl request and tick output. The owner of a
     * LookControl is a separate object from the native goal controller, so
     * both identities are recorded to detect an incorrectly translated service.
     */
    public static void recordLookControlState(
            Mob serviceOwner, String stage, net.minecraft.world.entity.Entity target,
            double wantedX, double wantedY, double wantedZ, boolean lookingAtTarget) {
        if (serviceOwner == null || !MindBodyContext.isBound()) return;
        Object activeController = MindBodyContext.controllerFor(serviceOwner);
        if (!(activeController instanceof Mob controller)
                || controller == serviceOwner
                || !isNativeGoalWatchEnabled(controller)) return;

        Object assignedBody = MindBodyContext.bodyFor(controller);
        Vec3 ownerPosition = serviceOwner.position();
        double dx = wantedX - ownerPosition.x;
        double dz = wantedZ - ownerPosition.z;
        double requestedYaw = dx * dx + dz * dz < 1.0E-8
            ? Double.NaN : Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
        String sample = stage
            + "{controller=" + controller.getType()
            + ",serviceOwner=" + serviceOwner.getType()
            + ",ownerIsAssignedBody=" + (assignedBody == serviceOwner)
            + ",ownerPos=" + vector(ownerPosition)
            + ",target=" + (target == null ? "coordinates" : target.getType())
            + ",targetPos=" + (target == null ? "n/a" : vector(target.position()))
            + ",wanted=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f",
                wantedX, wantedY, wantedZ)
            + ",requestedYaw=" + String.format(java.util.Locale.ROOT, "%.1f", requestedYaw)
            + ",rawYaw=" + String.format(java.util.Locale.ROOT, "%.1f",
                ((EntityRotationAccessor) (Object) serviceOwner).freakyfriday$getRawYaw())
            + ",looking=" + lookingAtTarget
            + ",yaw=" + String.format(java.util.Locale.ROOT, "%.1f", serviceOwner.getYRot())
            + ",head=" + String.format(java.util.Locale.ROOT, "%.1f", serviceOwner.getYHeadRot())
            + ",bodyYaw=" + String.format(java.util.Locale.ROOT, "%.1f", serviceOwner.yBodyRot)
            + "}";
        java.util.ArrayDeque<String> trace =
            NATIVE_LOOK_CONTROL.computeIfAbsent(controller.getUUID(), ignored -> new java.util.ArrayDeque<>());
        if (trace.size() >= 32) trace.removeFirst();
        trace.addLast(sample);
    }

    public static String nativeLookControlState(Mob controller) {
        return controller == null ? "no-controller"
            : recentTrace(NATIVE_LOOK_CONTROL.get(controller.getUUID()), 2);
    }

    /**
     * Observe MoveControl's world-space request and its local-axis output.
     * This identifies whether navigation coordinates are mistranslated before
     * travel, or whether the physical body's local axes are interpreted using
     * a different owner/yaw than the native MoveControl intended.
     */
    public static boolean shouldObserveMoveControl(Mob serviceOwner) {
        if (serviceOwner == null || !MindBodyContext.isBound()) return false;
        Object activeController = MindBodyContext.controllerFor(serviceOwner);
        return activeController instanceof Mob controller
            && controller != serviceOwner
            && isNativeGoalWatchEnabled(controller);
    }

    public static void recordMoveControlState(
            Mob serviceOwner, String stage,
            double wantedX, double wantedY, double wantedZ, double speedModifier,
            float strafeForwards, float strafeRight, String operation, boolean hasWanted) {
        if (serviceOwner == null || !MindBodyContext.isBound()) return;
        Object activeController = MindBodyContext.controllerFor(serviceOwner);
        if (!(activeController instanceof Mob controller)
                || controller == serviceOwner
                || !isNativeGoalWatchEnabled(controller)) return;

        Object assignedBody = MindBodyContext.bodyFor(controller);
        Vec3 ownerPosition = serviceOwner.position();
        double dx = wantedX - ownerPosition.x;
        double dz = wantedZ - ownerPosition.z;
        double requestedYaw = dx * dx + dz * dz < 1.0E-8
            ? Double.NaN : Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
        String sample = stage
            + "{t=" + serviceOwner.level().getGameTime()
            + ",body=" + serviceOwner.getType()
            + ",p=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f",
                ownerPosition.x, ownerPosition.z)
            + ",w=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f", wantedX, wantedZ)
            + ",wantYaw=" + String.format(java.util.Locale.ROOT, "%.0f", requestedYaw)
            + ",bodyYaw=" + String.format(java.util.Locale.ROOT, "%.0f", serviceOwner.getYRot())
            + ",rawCtrlYaw=" + String.format(java.util.Locale.ROOT, "%.0f",
                ((EntityRotationAccessor) (Object) controller).freakyfriday$getRawYaw())
            + ",rawBodyYaw=" + String.format(java.util.Locale.ROOT, "%.0f",
                ((EntityRotationAccessor) (Object) serviceOwner).freakyfriday$getRawYaw())
            + ",ctrlAxes=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f",
                controller.xxa, controller.zza)
            + ",bodyAxes=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f",
                serviceOwner.xxa, serviceOwner.zza)
            + ",strafe=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f",
                strafeForwards, strafeRight)
            + ",speed=" + String.format(java.util.Locale.ROOT, "%.2f", speedModifier)
            + ",wanted=" + hasWanted + ",op=" + operation
            + "}";
        boolean actionable = stage.equals("setWantedPosition")
            || stage.equals("strafe")
            || hasWanted
            || Math.abs(strafeForwards) > 1.0E-4F
            || Math.abs(strafeRight) > 1.0E-4F
            || Math.abs(serviceOwner.xxa) > 1.0E-4F
            || Math.abs(serviceOwner.yya) > 1.0E-4F
            || Math.abs(serviceOwner.zza) > 1.0E-4F;
        if (!actionable) return;
        java.util.ArrayDeque<String> trace =
            NATIVE_MOVE_CONTROL.computeIfAbsent(controller.getUUID(), ignored -> new java.util.ArrayDeque<>());
        if (trace.size() >= 4) trace.removeFirst();
        trace.addLast(sample);
    }

    public static String nativeMoveControlState(Mob controller) {
        return controller == null ? "no-controller"
            : recentTrace(NATIVE_MOVE_CONTROL.get(controller.getUUID()), 2);
    }

    /**
     * Validates the body heading against the native MoveControl waypoint,
     * not against its net displacement. Physical collision pushes may move a
     * body opposite to its AI intent, so displacement is not a facing target.
     */
    public static void recordMoveControlFacing(
            Mob serviceOwner, double wantedX, double wantedZ,
            boolean waypointWasActive, String operationAtTickStart) {
        // Only MOVE_TO interprets wantedX/Z as a world-space facing waypoint.
        // STRAFE and JUMPING can also make hasWanted() true, but their stored
        // destination coordinates are not the current movement direction.
        if (serviceOwner == null || !waypointWasActive
                || !"MOVE_TO".equals(operationAtTickStart)
                || !MindBodyContext.isBound()) return;
        Object activeController = MindBodyContext.controllerFor(serviceOwner);
        if (!(activeController instanceof Mob controller)
                || controller == serviceOwner
                || !isNativeGoalWatchEnabled(controller)) return;

        Vec3 position = serviceOwner.position();
        double dx = wantedX - position.x;
        double dz = wantedZ - position.z;
        double lengthSquared = dx * dx + dz * dz;
        if (lengthSquared < 1.0E-6) return;

        float yaw = serviceOwner.getYRot();
        double yawRadians = Math.toRadians(yaw);
        double forwardX = -Math.sin(yawRadians);
        double forwardZ = Math.cos(yawRadians);
        double length = Math.sqrt(lengthSquared);
        double dot = (forwardX * dx + forwardZ * dz) / length;
        UUID id = controller.getUUID();
        String sample = "t=" + serviceOwner.level().getGameTime()
            + ",body=" + serviceOwner.getType()
            + ",to=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f", wantedX, wantedZ)
            + ",pos=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f", position.x, position.z)
            + ",yaw=" + String.format(java.util.Locale.ROOT, "%.1f", yaw)
            + ",operation=" + operationAtTickStart
            + ",dot=" + String.format(java.util.Locale.ROOT, "%.2f", dot);
        NATIVE_MOVE_CONTROL_FACING_TICKS.merge(id, 1, Integer::sum);
        NATIVE_MOVE_CONTROL_FACING_LATEST_DOT.put(id, dot);
        if (dot < 0.90) {
            NATIVE_MOVE_CONTROL_FACING_INVALID.add(id);
            NATIVE_MOVE_CONTROL_FACING_FIRST_INVALID.putIfAbsent(id, sample);
        }
        java.util.ArrayDeque<String> trace =
            NATIVE_MOVE_CONTROL_FACING.computeIfAbsent(id, ignored -> new java.util.ArrayDeque<>());
        if (trace.size() >= 6) trace.removeFirst();
        trace.addLast(sample);
    }

    /**
     * Current facing validity is based on the newest MOVE_TO sample. A body's
     * first tick after exchange may still be turning from its previous physical
     * orientation; that historical transition is retained separately in
     * nativeMoveControlFacingFirstInvalidState for diagnosis, but must not
     * permanently poison a body that now correctly faces its waypoint.
     */
    public static boolean nativeMoveControlFacingValid(Mob controller) {
        if (controller == null) return false;
        UUID id = controller.getUUID();
        Double latestDot = NATIVE_MOVE_CONTROL_FACING_LATEST_DOT.get(id);
        return NATIVE_MOVE_CONTROL_FACING_TICKS.getOrDefault(id, 0) > 0
            && latestDot != null && latestDot >= 0.90;
    }

    public static String nativeMoveControlFacingFirstInvalidState(Mob controller) {
        if (controller == null) return "no-controller";
        return NATIVE_MOVE_CONTROL_FACING_FIRST_INVALID.getOrDefault(controller.getUUID(), "none");
    }

    public static String nativeMoveControlFacingState(Mob controller) {
        return controller == null ? "no-controller"
            : recentTrace(NATIVE_MOVE_CONTROL_FACING.get(controller.getUUID()), 2);
    }


    /**
     * Captures the direction-bearing data at the controller/body translation
     * boundary and immediately before travel. This is observational only.
     */
    /**
     * Records the world-space displacement requested at Entity.move() and the
     * physical body's actual resolved position change. This is the final
     * controller-to-body movement boundary after travel has rotated its input.
     */
    public static void recordEntityMoveTranslation(
            Mob controller, Mob body, String moverType, Vec3 requested,
            Vec3 bodyPositionBefore, Vec3 bodyPositionAfter) {
        if (controller == null || body == null || !isNativeGoalWatchEnabled(controller)) return;
        Vec3 resolved = bodyPositionAfter.subtract(bodyPositionBefore);
        if (requested.lengthSqr() < 1.0E-8 && resolved.lengthSqr() < 1.0E-8) return;
        float controllerRawYaw =
            ((EntityRotationAccessor) (Object) controller).freakyfriday$getRawYaw();
        float bodyRawYaw =
            ((EntityRotationAccessor) (Object) body).freakyfriday$getRawYaw();
        String sample = "t=" + body.level().getGameTime()
            + "," + moverType
            + ",p=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f",
                bodyPositionBefore.x, bodyPositionBefore.z)
            + ",req=" + String.format(java.util.Locale.ROOT, "%.3f,%.3f",
                requested.x, requested.z)
            + ",got=" + String.format(java.util.Locale.ROOT, "%.3f,%.3f",
                resolved.x, resolved.z)
            + ",raw=" + String.format(java.util.Locale.ROOT, "%.0f/%.0f",
                controllerRawYaw, bodyRawYaw)
            + ",yaw=" + String.format(java.util.Locale.ROOT, "%.0f", body.getYRot()); 
        java.util.ArrayDeque<String> trace =
            NATIVE_ENTITY_MOVE.computeIfAbsent(controller.getUUID(), ignored -> new java.util.ArrayDeque<>());
        if (trace.size() >= 4) trace.removeFirst();
        trace.addLast(sample);
    }

    public static String nativeEntityMoveTranslationState(Mob controller) {
        return controller == null ? "no-controller"
            : recentTrace(NATIVE_ENTITY_MOVE.get(controller.getUUID()), 2);
    }

    public static void recordMovementTranslation(
            Mob controller, Mob body, String stage, Vec3 travelInput) {
        if (controller == null || body == null || !isNativeGoalWatchEnabled(controller)) return;
        float controllerRawYaw =
            ((EntityRotationAccessor) (Object) controller).freakyfriday$getRawYaw();
        float bodyRawYaw =
            ((EntityRotationAccessor) (Object) body).freakyfriday$getRawYaw();
        String sample = "t=" + body.level().getGameTime()
            + "," + (stage.startsWith("LivingEntity.travel") ? "travel" : "copy")
            + ",yaw=" + String.format(java.util.Locale.ROOT, "%.0f/%.0f",
                controllerRawYaw, bodyRawYaw)
            + ",axes=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f/%.2f,%.2f",
                controller.xxa, controller.zza, body.xxa, body.zza)
            + ",in=" + (travelInput == null ? "n/a"
                : String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f",
                    travelInput.x, travelInput.y, travelInput.z));
        boolean actionable = travelInput != null
            ? travelInput.lengthSqr() > 1.0E-8
                || Math.abs(controller.xxa) > 1.0E-4F
                || Math.abs(controller.yya) > 1.0E-4F
                || Math.abs(controller.zza) > 1.0E-4F
            : Math.abs(controller.xxa) > 1.0E-4F
                || Math.abs(controller.yya) > 1.0E-4F
                || Math.abs(controller.zza) > 1.0E-4F
                || Math.abs(body.xxa) > 1.0E-4F
                || Math.abs(body.yya) > 1.0E-4F
                || Math.abs(body.zza) > 1.0E-4F;
        if (!actionable) return;
        java.util.ArrayDeque<String> trace =
            NATIVE_MOVEMENT_TRANSLATION.computeIfAbsent(controller.getUUID(), ignored -> new java.util.ArrayDeque<>());
        if (trace.size() >= 8) trace.removeFirst();
        trace.addLast(sample);
    }

    public static String nativeMovementTranslationState(Mob controller) {
        if (controller == null) return "no-controller";
        var trace = NATIVE_MOVEMENT_TRANSLATION.get(controller.getUUID());
        return trace == null || trace.isEmpty() ? "none" : String.join(" | ", trace);
    }


    public static String nativeGoalState(Mob controller) {
        if (controller == null) return "no-controller";
        UUID id = controller.getUUID();
        return "target=[" + NATIVE_TARGET_GOALS.getOrDefault(id, "none")
            + "],goal=[" + NATIVE_GOALS.getOrDefault(id, "none") + "]";
    }

    public static void stopNativeGoalsWatch(Mob controller) {
        if (controller == null) return;
        UUID id = controller.getUUID();
        NATIVE_GOAL_WATCH.remove(id);
        NATIVE_TARGET_GOALS.remove(id);
        NATIVE_GOALS.remove(id);
        NATIVE_AI_PIPELINE.remove(id);
        NATIVE_MELEE_GOAL_PROBES.remove(id);
        NATIVE_BODY_FACING.remove(id);
        NATIVE_LOOK_CONTROL.remove(id);
        NATIVE_MOVE_CONTROL.remove(id);
        NATIVE_MOVE_CONTROL_FACING_TICKS.remove(id);
        NATIVE_MOVE_CONTROL_FACING_INVALID.remove(id);
        NATIVE_MOVE_CONTROL_FACING.remove(id);
        NATIVE_MOVE_CONTROL_FACING_FIRST_INVALID.remove(id);
        NATIVE_MOVEMENT_TRANSLATION.remove(id);
        NATIVE_ENTITY_MOVE.remove(id);
        NATIVE_BODY_FACING_MOVING_TICKS.remove(id);
        NATIVE_BODY_FACING_LATEST_DOT.remove(id);
    }

    private record Session(ServerPlayer account, ServerPlayer player, Mob npcBody,
            boolean originalNpcNoGravity, Vec3 originalPlayerPosition, Vec3 originalNpcPosition, ServerLevel level) {}

    public static String start(MinecraftServer server, ServerLevel level, Mob npcBody) {
        if (server == null || level == null || npcBody == null)
            return "A server, level and NPC body are required.";
        if (npcBody.level() != level || !npcBody.isAlive())
            return "The NPC body must be alive and in the command source's dimension.";
        if (!SESSIONS.isEmpty())
            return "A debug ServerPlayer possession fixture is already active; end it first.";

        boolean aiCounterStarted = false;
        boolean originalNpcNoGravity = npcBody.isNoGravity();
        UUID profileId = UUID.randomUUID();
        String profileName = "FFPossess" + profileId.toString().substring(0, 8);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
            new GameProfile(profileId, profileName), false);
        ServerPlayer account = new ServerPlayer(
            server, level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void tick() {
                super.tick();
                account.resetLastActionTime();
            }

            @Override
            public boolean isMemoryConnection() {
                return true;
            }

            @Override
            public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
                super.send(packet, listener, flush);
                if (packet instanceof ClientboundKeepAlivePacket keepAlive) {
                    account.connection.handleKeepAlive(
                        new ServerboundKeepAlivePacket(keepAlive.getId()));
                }
            }
        };

        try {
            // Match NeoForge 26.2's ExtendedGameTestHelper ticking mock-player
            // connection so keep-alive and chunk-batch state stay valid.
            new EmbeddedChannel(connection);
            net.neoforged.neoforge.network.registration.NetworkRegistry
                .configureMockConnection(connection);
            server.getPlayerList().placeNewPlayer(connection, account, cookie);
            server.getConnection().getConnections().add(connection);
            // Start this live fixture in Creative, matching the reported
            // possession scenario where changing back to Survival exposed
            // camera/input ownership leaks.
            account.gameMode.changeGameModeForPlayer(GameType.CREATIVE);

            // Keep the account body spatially separate and stationary. The
            // NPC physical body is the one driven by captured digital input.
            account.setNoGravity(true);
            // Make the movement regression deterministic: yaw zero faces +Z,
            // so a forward input must move the physical Mob toward +Z, not -Z.
            npcBody.setYRot(0.0F);
            npcBody.setYHeadRot(0.0F);
            npcBody.setYBodyRot(0.0F);
            account.snapTo(npcBody.getX() + 8.0, npcBody.getY(), npcBody.getZ() + 8.0,
                0.0F, 0.0F);
            account.connection.chunkSender.sendNextChunks(account);
            account.connection.chunkSender.onChunkBatchReceivedByClient(64.0f);
            account.connection.markClientLoaded();
            // Keep the fixture Mob inside the ticking test area while the two
            npcBody.setNoGravity(true);
            npcBody.setDeltaMovement(0.0, 0.0, 0.0);
            npcBody.setOnGround(true);

            account.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
            Vec3 accountStart = account.position();
            Vec3 npcStart = npcBody.position();
            // Give the Bat a deterministic original resting state so the
            // possession cleanup assertion can prove it restores both flags.
            if (npcBody instanceof Bat bat) bat.setResting(true);

            // Exercise the same transaction entry point called by the
            // two-click book workflow, not a test-only possession shortcut.
            String exchangeFailure = MindExchangeRuntime.exchange(account, npcBody);
            if (exchangeFailure != null) {
                throw new IllegalStateException(exchangeFailure);
            }

            ServerPlayer player = PlayerPossessionState.bodyForPlayer(profileId);
            if (player == null || player == account || !account.isRemoved()
                    || level.getEntity(profileId) == account
                    || level.getEntity(player.getUUID()) != player
                    || player.getId() == account.getId()
                    || player.getUUID().equals(account.getUUID())
                    || account.connection.player != account
                    || server.getPlayerList().getPlayer(profileId) != account
                    || account.getCamera() != npcBody
                    || player.getInventory() == account.getInventory()
                    || player.getInventory().getItem(0).getItem() != Items.DIAMOND
                    || account.getInventory().getItem(0).getItem() == Items.DIAMOND) {
                throw new IllegalStateException(
                    "Independent surrogate invariant failed: account shell, connection endpoint, and physical Player body were not separated.");
            }

            // Reproduce the user's Creative -> Survival transition while the
            // account is actually possessing the NPC. Ownership must remain a
            // single bijection and the camera must stay attached to the NPC.
            account.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            PlayerPossessionState.validateOrEnd(player);
            if (player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL) {
                throw new IllegalStateException(
                    "Surrogate Player body did not inherit the account's Creative -> Survival transition");
            }
            if (!PlayerPossessionState.isActive(player)
                    || account.getCamera() != npcBody
                    || !MindBodyBindings.controllerForBody(player.getUUID()).equals(npcBody.getUUID())
                    || !MindBodyBindings.controllerForBody(npcBody.getUUID()).equals(player.getUUID())) {
                throw new IllegalStateException(
                    "Creative-to-Survival transition broke possession camera or controller ownership");
            }

            // Simulate vanilla resetting the camera during a game-mode change.
            // Input must stop targeting the NPC while the account camera is
            // elsewhere, then possession validation must restore the NPC view.
            account.setCamera(account);
            if (PlayerPossessionState.isPlayerControlledBody(npcBody)) {
                throw new IllegalStateException("NPC continued accepting player input after camera returned to account body");
            }
            PlayerPossessionState.validateOrEnd(player);
            if (account.getCamera() != npcBody
                    || !PlayerPossessionState.isPlayerControlledBody(npcBody)) {
                throw new IllegalStateException("Active possession did not restore its NPC camera after a vanilla camera reset");
            }

            // Live-server assertions for the two regressions reported by the
            // user: the controller's LookControl must
            // rotate the recipient ServerPlayer body, and the controller must
            // never attack itself through its surrogate physical body.
            float playerHeadBefore = player.yHeadRot;
            float controllerHeadBefore = npcBody.yHeadRot;
            float desiredHeadYaw = playerHeadBefore + 70.0F;
            double radians = desiredHeadYaw * (Math.PI / 180.0);
            double lookX = player.getX() - Math.sin(radians) * 10.0;
            double lookZ = player.getZ() + Math.cos(radians) * 10.0;
            try (MindBodyContext.Scope ignored = MindBodyContext.bind(npcBody, player)) {
                npcBody.getLookControl().setLookAt(
                    lookX, player.getEyeY(), lookZ, 180.0F, 180.0F);
                // Execute the controller's native AI phase while its body
                // context is active. serverAiStep RETURN runs LookControl and
                // the explicit native tickHeadTurn phase before asserting yaw.
                for (int headTick = 0; headTick < 5; headTick++) {
                    npcBody.aiStep();
                }
                npcBody.setTarget(player);
                if (npcBody.getTargetUnchecked() != null || npcBody.canAttack(player)) {
                    throw new IllegalStateException(
                        "NPC controller still considers its own surrogate Player body an attack target");
                }
                // Exercise the actual attack helper too, not only target
                // selection. A stale/retained target must never be able to
                // damage the authenticated account body directly.
                if (PlayerBodyActions.attack(npcBody, player)) {
                    throw new IllegalStateException(
                        "NPC controller physically attacked its own surrogate ServerPlayer body");
                }
                if (PlayerBodyActions.attack(npcBody, npcBody)) {
                    throw new IllegalStateException(
                        "NPC controller physically attacked its own native Mob host");
                }
            }
            float headDelta = Math.abs(net.minecraft.util.Mth.wrapDegrees(
                player.yHeadRot - playerHeadBefore));
            if (headDelta < 1.0F) {
                throw new IllegalStateException(
                    "Native head-turn phase did not rotate the physical Player body's head; delta=" + headDelta +
                    ", playerHead=" + playerHeadBefore + "->" + player.yHeadRot +
                    ", playerBodyYaw=" + player.getYRot() +
                    ", playerBodyRot=" + player.yBodyRot +
                    ", controllerHead=" + controllerHeadBefore + "->" + npcBody.yHeadRot +
                    ", controllerYaw=" + npcBody.getYRot() +
                    ", target=" + vector(new Vec3(lookX, player.getEyeY(), lookZ)));
            }
            float controllerHeadDelta = net.minecraft.util.Mth.wrapDegrees(
                npcBody.yHeadRot - controllerHeadBefore);
            if (Math.abs(controllerHeadDelta) > 1.0F) {
                throw new IllegalStateException(
                    "Native head-turn phase changed controller-host head rotation instead of the physical body's head; " +
                    "physicalHead=" + playerHeadBefore + "->" + player.yHeadRot +
                    ", controllerHead=" + controllerHeadBefore + "->" + npcBody.yHeadRot +
                    ", headDelta=" + headDelta + ", controllerDelta=" + controllerHeadDelta);
            }

            // Player mind must be able to damage the independent surrogate body piloted by the displaced NPC mind.
            if (npcBody.getType() == EntityTypes.ZOMBIE) {
                verifyPlayerCanAttackOriginalBody(npcBody, player);
            }

            // Exercise the real 26.2 packet handlers, not just the input bridge.
            verifyServerboundInputRouting(account, npcBody);

            double mobMindForwardProgress = verifyChickenTemptationDrivesZombie(level, player);

            // Player mind -> NPC body and NPC mind -> Player body must both move.
            // Give the NPC controller a native MoveControl target for the
            // ServerPlayer body; natural ticks must move the Player body.
            if (!(npcBody instanceof Bat)) {
                npcBody.getNavigation().stop();
                npcBody.getMoveControl().setWantedPosition(
                    player.getX() + 6.0, player.getY(), player.getZ(), 1.0);
            }

            MindHostRegistry.startDebugAiPhaseCounter(npcBody);
            aiCounterStarted = true;
            boolean batFlightProbe = npcBody.getType() == EntityTypes.BAT;
            PlayerInputBridge.capture(account, batFlightProbe
                ? new Input(true, false, false, false, true, false, false)
                : new Input(true, false, false, false, false, false, false));
            SESSIONS.put(account.getUUID(),
                new Session(account, player, npcBody, originalNpcNoGravity, accountStart, npcStart, level));
            return "DEBUG ServerPlayer possession started: player=" + player.getUUID()
                + " npc=" + npcBody.getUUID()
                + " camera=" + account.getCamera().getUUID()
                + " mobMindForwardProgress=" + String.format(java.util.Locale.ROOT, "%.3f", mobMindForwardProgress)
                + " accountEntityRemoved=" + account.isRemoved()
                + " surrogateDistinct=" + (player != account)
                + " connectionBoundToAccount=" + (account.connection.player == account)
                + " originalInventoryOnSurrogate=" + (player.getInventory().getItem(0).getItem() == Items.DIAMOND)
                + " accountInventoryShowsMob=" + BodyInventoryRegistry.accountViewMatchesBody(npcBody, account)
                + ". Natural server ticks will now drive both bodies.";
        } catch (RuntimeException failure) {
            if (aiCounterStarted) MindHostRegistry.stopDebugAiPhaseCounter(npcBody);
            PlayerPossessionState.end(account);
            npcBody.setNoGravity(originalNpcNoGravity);
            if (connection != null) {
                connection.disconnect(Component.literal("Freaky Friday debug fixture setup failed"));
            }
            return "DEBUG ServerPlayer fixture failed: " + safeMessage(failure);
        }
    }

    /**
     * Exercises the actual 26.2 ServerGamePacketListenerImpl handlers through
     * the embedded ServerPlayer connection. A forged client position must be
     * ignored; only the rotation and seven digital input values are routed to
     * the possessed NPC body.
     */
    private static void verifyPlayerCanAttackOriginalBody(Mob playerDrivenBody, ServerPlayer originalBody) {
        ServerLevel level = (ServerLevel) playerDrivenBody.level();
        Vec3 originalPosition = originalBody.position();
        float originalYaw = originalBody.getYRot();
        float originalPitch = originalBody.getXRot();
        Vec3 originalVelocity = originalBody.getDeltaMovement();
        float originalHealth = originalBody.getHealth();
        boolean originalNoGravity = originalBody.isNoGravity();
        boolean originalOnGround = originalBody.onGround();

        Vec3 mobPosition = playerDrivenBody.position();
        float mobYaw = playerDrivenBody.getYRot();
        float mobPitch = playerDrivenBody.getXRot();
        Vec3 mobVelocity = playerDrivenBody.getDeltaMovement();
        boolean mobNoGravity = playerDrivenBody.isNoGravity();
        boolean mobOnGround = playerDrivenBody.onGround();

        // The fixture can be invoked inside an arbitrary GameTest structure.
        // Relocate both bodies to a tiny, temporarily flattened arena so
        // vanilla line-of-sight and melee checks test combat rather than the
        // wall/terrain around the selected test entity.
        Map<BlockPos, BlockState> priorBlocks = new LinkedHashMap<>();
        for (int x = 198; x <= 203; x++) {
            for (int z = 198; z <= 202; z++) {
                BlockPos floor = new BlockPos(x, 79, z);
                priorBlocks.putIfAbsent(floor, level.getBlockState(floor));
                level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
                for (int y = 80; y <= 82; y++) {
                    BlockPos clearance = new BlockPos(x, y, z);
                    priorBlocks.putIfAbsent(clearance, level.getBlockState(clearance));
                    level.setBlockAndUpdate(clearance, Blocks.AIR.defaultBlockState());
                }
            }
        }

        boolean targetAlive;
        boolean allowed;
        boolean inRange;
        boolean visible;
        double distance;
        boolean hit;
        Vec3 mobTestPosition = new Vec3(200.5, 80.0, 200.5);
        Vec3 playerTestPosition = new Vec3(201.5, 80.0, 200.5);
        try {
            playerDrivenBody.snapTo(mobTestPosition.x, mobTestPosition.y, mobTestPosition.z, 0.0F, 0.0F);
            playerDrivenBody.setDeltaMovement(Vec3.ZERO);
            playerDrivenBody.setNoGravity(true);
            playerDrivenBody.setOnGround(true);

            originalBody.snapTo(playerTestPosition.x, playerTestPosition.y, playerTestPosition.z, -90.0F, 0.0F);
            originalBody.setDeltaMovement(Vec3.ZERO);
            originalBody.setNoGravity(true);
            originalBody.setOnGround(true);

            targetAlive = originalBody.isAlive();
            allowed = playerDrivenBody.canAttack(originalBody);
            inRange = playerDrivenBody.isWithinMeleeAttackRange(originalBody);
            visible = playerDrivenBody.hasLineOfSight(originalBody);
            distance = playerDrivenBody.distanceTo(originalBody);
            hit = PlayerBodyActions.attack(playerDrivenBody, originalBody);
            if (!hit) {
                throw new IllegalStateException(
                    "Player-controlled Mob could not damage the independent surrogate Player body; " +
                    "targetAlive=" + targetAlive + ", canAttack=" + allowed +
                    ", inRange=" + inRange + ", lineOfSight=" + visible +
                    ", distance=" + distance + ", mobPos=" + playerDrivenBody.position() +
                    ", playerPos=" + originalBody.position());
            }
        } finally {
            originalBody.setHealth(originalHealth);
            originalBody.setDeltaMovement(originalVelocity);
            originalBody.setNoGravity(originalNoGravity);
            originalBody.setOnGround(originalOnGround);
            originalBody.snapTo(originalPosition.x, originalPosition.y, originalPosition.z,
                originalYaw, originalPitch);

            playerDrivenBody.setDeltaMovement(mobVelocity);
            playerDrivenBody.setNoGravity(mobNoGravity);
            playerDrivenBody.setOnGround(mobOnGround);
            playerDrivenBody.snapTo(mobPosition.x, mobPosition.y, mobPosition.z, mobYaw, mobPitch);

            for (Map.Entry<BlockPos, BlockState> entry : priorBlocks.entrySet()) {
                level.setBlockAndUpdate(entry.getKey(), entry.getValue());
            }
        }
    }
    private static void verifyServerboundInputRouting(ServerPlayer player, Mob npcBody) {
        Vec3 accountPositionBefore = player.position();
        float accountYawBefore = player.getYRot();
        float accountPitchBefore = player.getXRot();

        float expectedYaw = 123.0F;
        float expectedPitch = -17.0F;
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(
            player.getX() + 128.0,
            player.getY() + 64.0,
            player.getZ() - 128.0,
            expectedYaw,
            expectedPitch,
            true,
            false
        ));
        PlayerInputBridge.applyMovementInput(npcBody);

        float npcYawError = Math.abs(net.minecraft.util.Mth.wrapDegrees(
            npcBody.getYRot() - expectedYaw));
        float npcHeadError = Math.abs(net.minecraft.util.Mth.wrapDegrees(
            npcBody.yHeadRot - expectedYaw));
        float npcBodyYawError = Math.abs(net.minecraft.util.Mth.wrapDegrees(
            npcBody.yBodyRot - expectedYaw));
        float npcPitchError = Math.abs(npcBody.getXRot() - expectedPitch);
        double accountPositionDrift = player.position().distanceTo(accountPositionBefore);
        float accountYawDrift = Math.abs(net.minecraft.util.Mth.wrapDegrees(
            player.getYRot() - accountYawBefore));
        float accountPitchDrift = Math.abs(player.getXRot() - accountPitchBefore);
        if (npcYawError > 1.0F || npcHeadError > 1.0F
                || npcBodyYawError > 1.0F || npcPitchError > 1.0F
                || accountPositionDrift > 1.0E-6
                || accountYawDrift > 1.0F || accountPitchDrift > 1.0F) {
            throw new IllegalStateException(
                "Serverbound movement packet did not route look exclusively to the NPC body; " +
                "npcYaw=" + npcBody.getYRot() +
                ", npcHead=" + npcBody.yHeadRot +
                ", npcBodyYaw=" + npcBody.yBodyRot +
                ", npcPitch=" + npcBody.getXRot() +
                ", playerPositionDrift=" + accountPositionDrift +
                ", playerYawDrift=" + accountYawDrift +
                ", playerPitchDrift=" + accountPitchDrift);
        }

        verifyInputIntent(player,
            new Input(true, false, false, false, false, false, false),
            new Vec3(0.0, 0.0, 1.0), "forward");
        verifyInputIntent(player,
            new Input(false, true, false, false, false, false, false),
            new Vec3(0.0, 0.0, -1.0), "backward");
        verifyInputIntent(player,
            new Input(false, false, true, false, false, false, false),
            new Vec3(1.0, 0.0, 0.0), "left");
        verifyInputIntent(player,
            new Input(false, false, false, true, false, false, false),
            new Vec3(-1.0, 0.0, 0.0), "right");
        verifyInputIntent(player,
            new Input(true, false, true, false, false, false, false),
            new Vec3(Math.sqrt(0.5), 0.0, Math.sqrt(0.5)), "forward-left diagonal");

        // Leave the fixture in its deterministic +Z forward-drive state.
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(
            player.getX(), player.getY(), player.getZ(), 0.0F, 0.0F, true, false));
        player.connection.handlePlayerInput(new ServerboundPlayerInputPacket(
            new Input(true, false, false, false, false, false, false)));
        PlayerInputBridge.applyMovementInput(npcBody);
    }

    private static void verifyInputIntent(ServerPlayer player, Input input,
            Vec3 expected, String label) {
        player.connection.handlePlayerInput(new ServerboundPlayerInputPacket(input));
        Vec3 actual = PlayerInputBridge.movementIntent(player);
        if (actual.distanceTo(expected) > 1.0E-3) {
            throw new IllegalStateException(
                "Serverbound player input was routed with reversed or incorrect " + label +
                " direction; expected=" + expected + ", actual=" + actual);
        }
    }

    /** Reissues the synthetic MoveControl target to model a navigation goal over time. */
    public static void refreshControllerMovementProbe(Mob controller) {
        Session session = SESSIONS.values().stream().findFirst().orElse(null);
        if (session == null || controller != session.npcBody() || controller instanceof Bat) return;
        ServerPlayer player = session.player();
        controller.getMoveControl().setWantedPosition(
            player.getX() + 6.0, player.getY(), player.getZ(), 1.0);
    }
    /** Debug-only snapshot taken after the NPC controller's native serverAiStep. */
    public static void recordControllerMovement(Mob controller) {
        Session session = SESSIONS.values().stream().findFirst().orElse(null);
        if (session == null || controller != session.npcBody()) return;
        LAST_CONTROLLER_XXA = controller.xxa;
        LAST_CONTROLLER_YYA = controller.yya;
        LAST_CONTROLLER_ZZA = controller.zza;
        var moveControl = controller.getMoveControl();
        LAST_MOVE_HAS_WANTED = moveControl.hasWanted();
        LAST_MOVE_WANTED_X = moveControl.getWantedX();
        LAST_MOVE_WANTED_Y = moveControl.getWantedY();
        LAST_MOVE_WANTED_Z = moveControl.getWantedZ();
        LAST_PHYSICAL_PLAYER_VELOCITY = session.player().getDeltaMovement();
        LAST_CONTROLLER_SPEED = controller.getSpeed();
        LAST_CONTROLLER_MOVEMENT_ATTRIBUTE = controller.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        LAST_MOVE_SPEED_MODIFIER = moveControl.getSpeedModifier();
        LAST_PLAYER_SPEED = session.player().getSpeed();
        LAST_PLAYER_MOVEMENT_ATTRIBUTE = session.player().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
    }
    public static String status() {
        Session session = SESSIONS.values().stream().findFirst().orElse(null);
        if (session == null) return "DEBUG no ServerPlayer possession fixture is active.";
        ServerPlayer player = session.player();
        Mob npc = session.npcBody();
        Vec3 playerNow = player.position();
        Vec3 npcNow = npc.position();
        UUID cameraId = session.account().getCamera().getUUID();
        double npcForwardDelta = npcNow.z - session.originalNpcPosition().z;
        return "DEBUG ServerPlayer possession active=" + PlayerPossessionState.isActive(player)
            + " player=" + player.getUUID()
            + " npc=" + npc.getUUID()
            + " camera=" + cameraId
            + " cameraMatchesNpc=" + cameraId.equals(npc.getUUID())
            + " accountEntityRemoved=" + session.account().isRemoved()
            + " surrogateDistinct=" + (session.account() != player)
            + " accountNotInLevel=" + (session.level().getEntity(session.account().getUUID()) != session.account())
            + " surrogateEntityInLevel=" + (player.level().getEntity(player.getUUID()) == player)
            + " identityDistinct=" + (!session.account().getUUID().equals(player.getUUID()) && session.account().getId() != player.getId())
            + " connectionBoundToAccount=" + (player.connection.player == session.account())
            + " accountPlayerListRetained=" + (session.level().getServer().getPlayerList().getPlayer(session.account().getUUID()) == session.account())
            + " surrogateRetainsOriginalDiamond=" + (player.getInventory().getItem(0).getItem() == Items.DIAMOND)
            + " accountInventoryShowsMob=" + BodyInventoryRegistry.accountViewMatchesBody(npc, session.account())
            + " accountSlot0=" + session.account().getInventory().getItem(0).getItem()
            + " accountSlot0Count=" + session.account().getInventory().getItem(0).getCount()
            + " npcMainHand=" + npc.getItemBySlot(EquipmentSlot.MAINHAND).getItem()
            + " npcMainHandCount=" + npc.getItemBySlot(EquipmentSlot.MAINHAND).getCount()
            + " playerDelta=" + distance(session.originalPlayerPosition(), playerNow)
            + " playerTakeoverProgress=" + (playerNow.x - session.originalPlayerPosition().x)
            + " npcDelta=" + distance(session.originalNpcPosition(), npcNow)
            + " npcForwardDelta=" + npcForwardDelta
            + " npcYDelta=" + (npcNow.y - session.originalNpcPosition().y)
            + " npcNoGravity=" + npc.isNoGravity()
            + " npcResting=" + (npc instanceof Bat bat ? bat.isResting() : "n/a")
            + " playerPos=" + vector(playerNow)
            + " npcPos=" + vector(npcNow)
            + " playerTicks=" + player.tickCount
            + " npcTicks=" + npc.tickCount
            + " npcAiPhases=" + MindHostRegistry.debugAiPhaseCount(npc)
            + " playerHeadYaw=" + String.format(java.util.Locale.ROOT, "%.2f", player.yHeadRot)
            + " npcHeadYaw=" + String.format(java.util.Locale.ROOT, "%.2f", npc.yHeadRot)
            + " controllerAxes=" + String.format(java.util.Locale.ROOT, "%.3f,%.3f,%.3f",
                LAST_CONTROLLER_XXA, LAST_CONTROLLER_YYA, LAST_CONTROLLER_ZZA)
            + " moveHasWanted=" + LAST_MOVE_HAS_WANTED
            + " moveWanted=" + vector(new Vec3(LAST_MOVE_WANTED_X, LAST_MOVE_WANTED_Y, LAST_MOVE_WANTED_Z))
            + " playerVelocity=" + vector(LAST_PHYSICAL_PLAYER_VELOCITY)
            + " controllerSpeed=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_CONTROLLER_SPEED)
            + " controllerMovementAttr=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_CONTROLLER_MOVEMENT_ATTRIBUTE)
            + " moveSpeedModifier=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_MOVE_SPEED_MODIFIER)
            + " playerSpeed=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_PLAYER_SPEED)
            + " playerMovementAttr=" + String.format(java.util.Locale.ROOT, "%.4f", LAST_PLAYER_MOVEMENT_ATTRIBUTE)
            + " playerMindOnNpc=" + MindBodyBindings.controllerForBody(npc.getUUID()).equals(player.getUUID())
            + " npcMindOnPlayer=" + MindBodyBindings.controllerForBody(player.getUUID()).equals(npc.getUUID())
            + " sessionEndReason=" + PlayerPossessionState.lastEndReason(session.account().getUUID());
    }

    public static String stop() {
        Session session = SESSIONS.values().stream().findFirst().orElse(null);
        if (session == null) return "DEBUG no ServerPlayer possession fixture is active.";
        ServerPlayer player = session.player();
        boolean cancelled = MindSwapSessions.cancel(session.account());
        MindHostRegistry.stopDebugAiPhaseCounter(session.npcBody());
        session.npcBody().setNoGravity(session.originalNpcNoGravity());
        ServerPlayer account = session.account();
        boolean originalRestored = !account.isRemoved()
            && session.level().getEntity(account.getUUID()) == account
            && session.level().getServer().getPlayerList().getPlayer(account.getUUID()) == account
            && player.connection.player == account
            && account.getCamera() == account;
        if (!cancelled || PlayerPossessionState.isActive(session.account()) || !originalRestored || !player.isRemoved()) {
            SESSIONS.remove(session.account().getUUID());
            if (player.connection != null)
                player.connection.disconnect(Component.literal("Freaky Friday debug cancellation assertion failed"));
            return "DEBUG cancellation failed: active=" + PlayerPossessionState.isActive(session.account())
                + " originalRestored=" + originalRestored
                + " surrogateRemoved=" + player.isRemoved();
        }
        if (account.getInventory().getItem(0).getItem() != Items.DIAMOND) {
            SESSIONS.remove(session.account().getUUID());
            if (player.connection != null)
                player.connection.disconnect(Component.literal("Freaky Friday inventory restoration assertion failed"));
            return "DEBUG cancellation failed: original Player inventory marker was not restored.";
        }
        if (session.npcBody() instanceof Bat bat && (bat.isNoGravity() || !bat.isResting())) {
            SESSIONS.remove(session.account().getUUID());
            if (player.connection != null)
                player.connection.disconnect(Component.literal("Freaky Friday debug Bat cleanup assertion failed"));
            return "DEBUG Bat cleanup failed: expected original gravity and resting state; "
                + "noGravity=" + bat.isNoGravity() + " resting=" + bat.isResting();
        }
        SESSIONS.remove(session.account().getUUID());
        if (player.connection != null)
            player.connection.disconnect(Component.literal("Freaky Friday debug possession fixture ended"));
        return "DEBUG ServerPlayer possession ended and controller bindings reversed for player="
            + player.getUUID() + " npc=" + session.npcBody().getUUID()
            // Report the invariant captured before intentionally disconnecting
            // the shared fake-player connection above. Recomputing it here
            // would report false because that disconnect removes the account.
            + " originalAccountRestored=" + originalRestored
            + " surrogateRemoved=" + session.player().isRemoved()
            + " originalInventoryRestored=" + (account.getInventory().getItem(0).getItem() == Items.DIAMOND);
    }

    private static double verifyChickenTemptationDrivesZombie(ServerLevel level, ServerPlayer player) {
        Mob bat = EntityTypes.BAT.create(level, EntitySpawnReason.COMMAND);
        if (bat == null) {
            throw new IllegalStateException("Could not create Bat flight-capability probe");
        }
        boolean batFlightControlDetected = PlayerInputBridge.shouldTickMoveControl(bat);
        bat.discard();
        if (!batFlightControlDetected) {
            throw new IllegalStateException(
                "Bat native flight capability was not detected by the generic movement bridge");
        }

        Mob chickenMind = EntityTypes.CHICKEN.create(level, EntitySpawnReason.COMMAND);
        Mob zombieBody = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        Mob zombieTarget = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        if (chickenMind == null || zombieBody == null || zombieTarget == null) {
            if (chickenMind != null) chickenMind.discard();
            if (zombieBody != null) zombieBody.discard();
            if (zombieTarget != null) zombieTarget.discard();
            throw new IllegalStateException("Could not create Chicken/Zombie movement regression pair and Villager target");
        }

        Vec3 playerPosition = player.position();
        float playerYaw = player.getYRot();
        float playerPitch = player.getXRot();
        ItemStack heldItem = player.getItemInHand(InteractionHand.MAIN_HAND).copy();
        Map<BlockPos, BlockState> priorBlocks = new LinkedHashMap<>();
        // This fixture dispatches controller/body ticks manually instead of
        // asking ServerLevel to tick the whole world. Native goals use the
        // Level game clock (including MeleeAttackGoal's 20-tick canUse check
        // cooldown), so advance that clock once per simulated world tick.
        // Restore it in finally; these are diagnostic ticks, not elapsed world time.
        long originalGameTime = level.getGameTime();
        ServerLevelData levelData = (ServerLevelData) level.getLevelData();
        try {
            // Explicitly create/load the full chunks under and around the
            // fixture. setBlockAndUpdate does not make an absent remote chunk
            // a reliable pathfinding region in a GameTest's otherwise tiny
            // loaded area.
            for (int chunkX = 5; chunkX <= 8; chunkX++) {
                for (int chunkZ = -1; chunkZ <= 1; chunkZ++) {
                    level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, true);
                }
            }

            // Build a small temporary, cleared stone pad so vanilla ground
            // navigation has a deterministic walkable surface at this remote
            // fixture coordinate. Preserve every previous block for cleanup.
            for (int x = 98; x <= 120; x++) {
                for (int z = -2; z <= 8; z++) {
                    BlockPos floor = new BlockPos(x, 63, z);
                    priorBlocks.putIfAbsent(floor, level.getBlockState(floor));
                    level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
                    for (int y = 64; y <= 65; y++) {
                        BlockPos clearance = new BlockPos(x, y, z);
                        priorBlocks.putIfAbsent(clearance, level.getBlockState(clearance));
                        level.setBlockAndUpdate(clearance, Blocks.AIR.defaultBlockState());
                    }
                }
            }
            BlockPos chickenFloorCheck = new BlockPos(112, 63, 0);
            BlockPos villagerFloorCheck = new BlockPos(106, 63, 6);
            if (!level.getBlockState(chickenFloorCheck).is(Blocks.STONE)
                    || !level.getBlockState(villagerFloorCheck).is(Blocks.STONE)) {
                throw new IllegalStateException(
                    "Cross-species pathfinding arena floor was not actually present after chunk load: "
                        + "chickenFloor=" + level.getBlockState(chickenFloorCheck)
                        + ", villagerFloor=" + level.getBlockState(villagerFloorCheck));
            }

            // Put both physical bodies near their native AI stimuli. The
            // Chicken mind follows a Player holding seeds; the Zombie mind
            // attacks a Villager. Separate targets avoid confusing the
            // reciprocal hostile-target test with the ServerLevel player's
            // authenticated account shell during a Player surrogate session.
            // Both use the same native controller/body dispatcher with no
            // species adapter or hand-authored goal mapping.
            chickenMind.setPos(116.5, 64.0, 2.5);
            zombieBody.setPos(100.5, 64.0, 2.5);
            chickenMind.setNoGravity(false);
            zombieBody.setNoGravity(false);
            chickenMind.setOnGround(true);
            zombieBody.setOnGround(true);
            zombieBody.setYRot(0.0F);
            chickenMind.getNavigation().stop();
            zombieBody.getNavigation().stop();
            level.addFreshEntity(chickenMind);
            level.addFreshEntity(zombieBody);

            zombieTarget.setPos(106.5, 64.0, 6.5);
            zombieTarget.setNoGravity(false);
            zombieTarget.setOnGround(true);
            level.addFreshEntity(zombieTarget);

            // Baseline control: prove ordinary, unpossessed Chicken and
            // Zombie navigators can each create a path across this exact
            // loaded stone arena before involving MindBodyContext or swapping
            // controller ownership. This separates world/path setup from the
            // cross-body service bridge.
            player.snapTo(240.0, 64.0, 240.0, playerYaw, playerPitch);
            boolean baselineChickenPathAccepted =
                chickenMind.getNavigation().moveTo(zombieTarget, 1.0);
            boolean baselineChickenPathActive = !chickenMind.getNavigation().isDone();
            chickenMind.getNavigation().stop();

            boolean baselineZombiePathAccepted =
                zombieBody.getNavigation().moveTo(zombieTarget, 1.0);
            boolean baselineZombiePathActive = !zombieBody.getNavigation().isDone();
            zombieBody.getNavigation().stop();

            if (!baselineChickenPathAccepted || !baselineChickenPathActive
                    || !baselineZombiePathAccepted || !baselineZombiePathActive) {
                throw new IllegalStateException(
                    "Vanilla pathfinding baseline failed before any mind/body exchange; "
                        + "chickenAccepted=" + baselineChickenPathAccepted
                        + ", chickenActive=" + baselineChickenPathActive
                        + ", chickenGrounded=" + chickenMind.onGround()
                        + ", chickenNoGravity=" + chickenMind.isNoGravity()
                        + ", zombieAccepted=" + baselineZombiePathAccepted
                        + ", zombieActive=" + baselineZombiePathActive
                        + ", zombieGrounded=" + zombieBody.onGround()
                        + ", zombieNoGravity=" + zombieBody.isNoGravity()
                        + ", floor=" + level.getBlockState(new BlockPos(112, 63, 0))
                        + ", targetFloor=" + level.getBlockState(new BlockPos(106, 63, 6))
                        + ", chickenPos=" + chickenMind.position()
                        + ", villagerPos=" + zombieTarget.position());
            }

            // The Villager above is only a neutral pathfinding baseline. Remove
            // it before the exchange so both native minds have one shared
            // stimulus: the seed-holding Player surrogate. The Chicken's native
            // TemptGoal follows it; the Zombie's native target/melee goals attack
            // it. Their physical bodies begin on opposite sides of that Player.
            zombieTarget.discard();
            player.setNoGravity(true);
            player.setOnGround(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS));
            player.snapTo(240.0, 64.0, 240.0, 0.0F, 0.0F);

            // Let each native body complete ordinary gravity/collision ticks on
            // the actual stone floor before exchanging minds. Then restore the
            // centered fixture positions and zero velocity. The subsequent test
            // uses gravity normally; no per-tick forced ground flags are used.
            for (int settle = 0; settle < 4; settle++) {
                chickenMind.tickCount++;
                chickenMind.tick();
                zombieBody.tickCount++;
                zombieBody.tick();
                zombieTarget.tickCount++;
                zombieTarget.tick();
            }
            chickenMind.setPos(116.5, 64.0, 2.5);
            zombieBody.setPos(100.5, 64.0, 2.5);
            zombieTarget.setPos(106.5, 64.0, 6.5);
            chickenMind.setDeltaMovement(Vec3.ZERO);
            zombieBody.setDeltaMovement(Vec3.ZERO);
            zombieTarget.setDeltaMovement(Vec3.ZERO);
            chickenMind.setOnGround(true);
            zombieBody.setOnGround(true);
            zombieTarget.setOnGround(true);

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS));
            player.snapTo(108.5, 64.0, 2.5, 0.0F, 0.0F);
            Vec3 zombieStart = zombieBody.position();
            Vec3 chickenStart = chickenMind.position();
            double zombieDistanceBefore = zombieBody.distanceTo(player);
            double chickenDistanceBefore = chickenMind.distanceTo(player);
            zombieBody.setTarget(null);

            // Baseline ordinary, unpossessed navigation toward the actual
            // surrogate ServerPlayer. A Villager-only path test is insufficient
            // because both native goals in the real exchange target the Player.
            boolean baselineChickenPlayerPath =
                chickenMind.getNavigation().moveTo(player, 1.0);
            boolean baselineChickenPlayerActive = !chickenMind.getNavigation().isDone();
            chickenMind.getNavigation().stop();
            boolean baselineZombiePlayerPath =
                zombieBody.getNavigation().moveTo(player, 1.0);
            boolean baselineZombiePlayerActive = !zombieBody.getNavigation().isDone();
            zombieBody.getNavigation().stop();
            if (!baselineChickenPlayerPath || !baselineChickenPlayerActive
                    || !baselineZombiePlayerPath || !baselineZombiePlayerActive) {
                throw new IllegalStateException(
                    "Vanilla navigation cannot path to the separate surrogate ServerPlayer before mind exchange; "
                        + "chickenPath=" + baselineChickenPlayerPath
                        + ", chickenActive=" + baselineChickenPlayerActive
                        + ", zombiePath=" + baselineZombiePlayerPath
                        + ", zombieActive=" + baselineZombiePlayerActive
                        + ", playerOnGround=" + player.onGround()
                        + ", playerNoGravity=" + player.isNoGravity()
                        + ", playerPosition=" + player.position()
                        + ", chickenPosition=" + chickenMind.position()
                        + ", zombiePosition=" + zombieBody.position());
            }
            // Seed distinct outgoing movement commands and horizontal momentum
            // on both physical bodies. The exchange must discard axes, stale
            // navigation, and horizontal drift while retaining vertical motion.
            // The assertion above proves that the swap itself preserves the
            // complete physical velocity vector. Remove these deliberately
            // synthetic, opposing test velocities before measuring native AI
            // path direction; otherwise residual momentum can dominate the
            // independent "move toward the target" acceptance assertion.
            chickenMind.setDeltaMovement(Vec3.ZERO);
            zombieBody.setDeltaMovement(Vec3.ZERO);
            chickenMind.xxa = 0.19F;
            chickenMind.yya = 0.03F;
            chickenMind.zza = 0.23F;
            zombieBody.xxa = -0.17F;
            zombieBody.yya = 0.02F;
            zombieBody.zza = -0.21F;
            Vec3 chickenVelocityBeforeExchange = new Vec3(0.31, 0.07, -0.23);
            Vec3 zombieVelocityBeforeExchange = new Vec3(-0.27, -0.04, 0.19);
            chickenMind.setDeltaMovement(chickenVelocityBeforeExchange);
            zombieBody.setDeltaMovement(zombieVelocityBeforeExchange);

            DebugPlayerPossession.watchNativeGoals(chickenMind);
            DebugPlayerPossession.watchNativeGoals(zombieBody);
            MindHostRegistry.exchangeMobControllers(chickenMind, zombieBody);
            if (chickenMind.xxa != 0.0F || chickenMind.yya != 0.0F || chickenMind.zza != 0.0F
                    || zombieBody.xxa != 0.0F || zombieBody.yya != 0.0F || zombieBody.zza != 0.0F) {
                throw new IllegalStateException(
                    "Outgoing movement axes leaked across exchange; "
                        + "chickenAxes=" + chickenMind.xxa + "," + chickenMind.yya + "," + chickenMind.zza
                        + ", zombieAxes=" + zombieBody.xxa + "," + zombieBody.yya + "," + zombieBody.zza);
            }
            Vec3 chickenVelocityAfterExchange = chickenMind.getDeltaMovement();
            Vec3 zombieVelocityAfterExchange = zombieBody.getDeltaMovement();
            if (Math.abs(chickenVelocityAfterExchange.x - chickenVelocityBeforeExchange.x) > 1.0E-7
                    || Math.abs(chickenVelocityAfterExchange.y - chickenVelocityBeforeExchange.y) > 1.0E-7
                    || Math.abs(chickenVelocityAfterExchange.z - chickenVelocityBeforeExchange.z) > 1.0E-7
                    || Math.abs(zombieVelocityAfterExchange.x - zombieVelocityBeforeExchange.x) > 1.0E-7
                    || Math.abs(zombieVelocityAfterExchange.y - zombieVelocityBeforeExchange.y) > 1.0E-7
                    || Math.abs(zombieVelocityAfterExchange.z - zombieVelocityBeforeExchange.z) > 1.0E-7) {
                throw new IllegalStateException(
                    "Resolved physical velocity changed across controller exchange; "
                        + "chickenVelocity=" + chickenVelocityBeforeExchange + "->" + chickenVelocityAfterExchange
                        + ", zombieVelocity=" + zombieVelocityBeforeExchange + "->" + zombieVelocityAfterExchange);
            }
            try {
                for (int tick = 0; tick < 100; tick++) {
                    levelData.setGameTime(originalGameTime + tick + 1);
                    zombieBody.tickCount++;
                    chickenMind.tickCount++;
                    MindHostRegistry.tickAssignedController(zombieBody);
                    MindHostRegistry.tickAssignedController(chickenMind);
                }
            } finally {
                // Restore the temporary ownership map before discarding fixtures.
                MindBodyBindings.exchangeBodies(chickenMind.getUUID(), zombieBody.getUUID());
            }

            String zombieNativeGoals = DebugPlayerPossession.nativeGoalState(zombieBody);
            String chickenNativeGoals = DebugPlayerPossession.nativeGoalState(chickenMind);
            String zombieNativeAiPipeline = DebugPlayerPossession.nativeAiPipelineState(zombieBody);
            String chickenNativeAiPipeline = DebugPlayerPossession.nativeAiPipelineState(chickenMind);
            String zombieMeleeGoalProbe = DebugPlayerPossession.nativeMeleeGoalProbe(zombieBody);
            String chickenMeleeGoalProbe = DebugPlayerPossession.nativeMeleeGoalProbe(chickenMind);
            String zombieBodyFacingTrace = DebugPlayerPossession.nativeBodyFacingState(zombieBody);
            String chickenBodyFacingTrace = DebugPlayerPossession.nativeBodyFacingState(chickenMind);
            String zombieLookControlTrace = DebugPlayerPossession.nativeLookControlState(zombieBody);
            String chickenLookControlTrace = DebugPlayerPossession.nativeLookControlState(chickenMind);
            String zombieMoveControlTrace = DebugPlayerPossession.nativeMoveControlState(zombieBody);
            String chickenMoveControlTrace = DebugPlayerPossession.nativeMoveControlState(chickenMind);
            String zombieMovementTranslation = DebugPlayerPossession.nativeMovementTranslationState(zombieBody);
            String chickenMovementTranslation = DebugPlayerPossession.nativeMovementTranslationState(chickenMind);
            String zombieEntityMoveTranslation = DebugPlayerPossession.nativeEntityMoveTranslationState(zombieBody);
            String chickenEntityMoveTranslation = DebugPlayerPossession.nativeEntityMoveTranslationState(chickenMind);
            boolean zombieControllerFacingValid = DebugPlayerPossession.nativeMoveControlFacingValid(zombieBody);
            boolean chickenControllerFacingValid = DebugPlayerPossession.nativeMoveControlFacingValid(chickenMind);
            String zombieMoveControlFacingTrace = DebugPlayerPossession.nativeMoveControlFacingState(zombieBody);
            String chickenMoveControlFacingTrace = DebugPlayerPossession.nativeMoveControlFacingState(chickenMind);
            String zombieMoveControlFacingFirstInvalid =
                DebugPlayerPossession.nativeMoveControlFacingFirstInvalidState(zombieBody);
            String chickenMoveControlFacingFirstInvalid =
                DebugPlayerPossession.nativeMoveControlFacingFirstInvalidState(chickenMind);
            DebugPlayerPossession.stopNativeGoalsWatch(chickenMind);
            DebugPlayerPossession.stopNativeGoalsWatch(zombieBody);

            Vec3 zombieDisplacement = zombieBody.position().subtract(zombieStart);
            Vec3 chickenDisplacement = chickenMind.position().subtract(chickenStart);
            double zombieProgress = zombieDistanceBefore - zombieBody.distanceTo(player);
            double chickenProgress = chickenDistanceBefore - chickenMind.distanceTo(player);
            double towardCx = player.getX() - chickenStart.x;
            double towardCz = player.getZ() - chickenStart.z;
            double chickenTowardLength = Math.sqrt(towardCx * towardCx + towardCz * towardCz);
            double chickenToward = (chickenDisplacement.x * towardCx + chickenDisplacement.z * towardCz)
                / Math.max(1.0E-6, chickenTowardLength);
            double towardZx = player.getX() - zombieStart.x;
            double towardZz = player.getZ() - zombieStart.z;
            double zombieTowardLength = Math.sqrt(towardZx * towardZx + towardZz * towardZz);
            double zombieToward = (zombieDisplacement.x * towardZx + zombieDisplacement.z * towardZz)
                / Math.max(1.0E-6, zombieTowardLength);

            if (zombieToward < 0.25 || zombieProgress < 0.25 || zombieBody.getTargetUnchecked() != player
                    || chickenToward < 0.25 || chickenProgress < 0.25) {
                // Diagnostic only: after recording the untouched native-goal
                // result, explicitly request a path through the controller's
                // normal Mob service accessor under the same controller/body
                // context. If this moves the Chicken, physical path execution
                // works and the defect is in Zombie goal selection/dispatch.
                // We still fail the fixture until native goals do it unaided.
                boolean navigationIdentityMatches;
                boolean directEntityPathAccepted;
                boolean directCoordinatePathAccepted = false;
                Vec3 directPathStart = chickenMind.position();
                try (MindBodyContext.Scope ignored =
                        MindBodyContext.bind(zombieBody, chickenMind)) {
                    var controllerNavigation = zombieBody.getNavigation();
                    var physicalNavigation = chickenMind.getNavigation();
                    navigationIdentityMatches = controllerNavigation == physicalNavigation;
                    directEntityPathAccepted = controllerNavigation.moveTo(player, 1.0);
                    if (!directEntityPathAccepted) {
                        directCoordinatePathAccepted =
                            physicalNavigation.moveTo(player.getX(), player.getY(), player.getZ(), 1.0);
                    }
                }
                for (int tick = 0; tick < 30; tick++) {
                    levelData.setGameTime(originalGameTime + 101 + tick);
                    zombieBody.tickCount++;
                    chickenMind.tickCount++;
                    MindHostRegistry.tickAssignedController(chickenMind);
                    MindHostRegistry.tickAssignedController(zombieBody);
                }
                Vec3 directPathDisplacement = chickenMind.position().subtract(directPathStart);

                throw new IllegalStateException(
                    "Chicken/Zombie exchanged minds did not both move toward the seed-holding Player; "
                        + "zombieToward=" + zombieToward + ", zombieProgress=" + zombieProgress
                        + ", zombieDisplacement=" + zombieDisplacement
                        + ", chickenToward=" + chickenToward + ", chickenProgress=" + chickenProgress
                        + ", chickenDisplacement=" + chickenDisplacement
                        + ", controllerTarget=" + (zombieBody.getTargetUnchecked() == null
                            ? "none" : zombieBody.getTargetUnchecked().getType())
                        + ", controllerTargetIsSurrogatePlayer=" + (zombieBody.getTargetUnchecked() == player)
                        + ", controllerCanAttackPlayer=" + zombieBody.canAttack(player)
                        + ", baselineChickenPlayerPath=" + baselineChickenPlayerPath
                        + ", baselineZombiePlayerPath=" + baselineZombiePlayerPath
                        + ", bodyNavigationDone=" + chickenMind.getNavigation().isDone()
                        + ", bodyMoveHasWanted=" + chickenMind.getMoveControl().hasWanted()
                        + ", bodyMoveWanted=(" + chickenMind.getMoveControl().getWantedX()
                            + "," + chickenMind.getMoveControl().getWantedZ() + ")"
                        + ", navigationIdentityMatches=" + navigationIdentityMatches
                        + ", directEntityPathAccepted=" + directEntityPathAccepted
                        + ", directCoordinatePathAccepted=" + directCoordinatePathAccepted
                        + ", directPathDisplacement=" + directPathDisplacement
                        + ", physicalOnGround=" + chickenMind.onGround()
                        + ", physicalNoGravity=" + chickenMind.isNoGravity()
                        + ", controllerOnGround=" + zombieBody.onGround()
                        + ", targetOnGround=" + player.onGround()
                        + ", pathFloor=" + level.getBlockState(new BlockPos(112, 63, 0))
                        + ", pathStart=" + chickenMind.position()
                        + ", targetPosition=" + player.position()
                        + ", zombieNativeGoals=" + zombieNativeGoals
                        + ", chickenNativeGoals=" + chickenNativeGoals
                        + ", zombieNativeAiPipeline=" + zombieNativeAiPipeline
                        + ", chickenNativeAiPipeline=" + chickenNativeAiPipeline
                        + ", zombieMeleeGoalProbe=" + zombieMeleeGoalProbe
                        + ", chickenMeleeGoalProbe=" + chickenMeleeGoalProbe
                        + ", zombieLookControlTrace=" + zombieLookControlTrace
                        + ", chickenLookControlTrace=" + chickenLookControlTrace
                        + ", chickenOnGroundBeforeExchange=" + chickenMind.onGround()
                        + ", zombieOnGroundBeforeExchange=" + zombieBody.onGround()
                        + ", chickenNoGravityBeforeExchange=" + chickenMind.isNoGravity()
                        + ", zombieNoGravityBeforeExchange=" + zombieBody.isNoGravity());
            }

            double zombieFacingDot = facingDot(zombieBody, zombieDisplacement);
            double chickenFacingDot = facingDot(chickenMind, chickenDisplacement);
            if (!zombieControllerFacingValid || !chickenControllerFacingValid) {
                throw new IllegalStateException(
                    "Cross-species body heading diverged during an actual movement tick; "
                        + "zombieControllerFacingValid=" + zombieControllerFacingValid
                        + ", chickenControllerFacingValid=" + chickenControllerFacingValid
                        + ", zombieNetFacingDot=" + zombieFacingDot
                        + ", chickenNetFacingDot=" + chickenFacingDot
                        + ", zombieDisplacement=" + zombieDisplacement
                        + ", chickenDisplacement=" + chickenDisplacement
                        + ", zombieVelocity=" + zombieBody.getDeltaMovement()
                        + ", chickenVelocity=" + chickenMind.getDeltaMovement()
                        + ", zombieYaw=" + zombieBody.getYRot()
                        + ", chickenYaw=" + chickenMind.getYRot()
                        + ", zombieHeadYaw=" + zombieBody.getYHeadRot()
                        + ", chickenHeadYaw=" + chickenMind.getYHeadRot()
                        + ", zombieBodyYaw=" + zombieBody.yBodyRot
                        + ", chickenBodyYaw=" + chickenMind.yBodyRot
                        + ", moveControlFacing=" + zombieMoveControlFacingTrace
                        + ", moveControlFacingFirstInvalid=" + zombieMoveControlFacingFirstInvalid
                        + ", chickenMoveControlFacingFirstInvalid=" + chickenMoveControlFacingFirstInvalid
                        + ", travel=" + zombieMovementTranslation
                        + ", entityMove=" + zombieEntityMoveTranslation);
            }
            return zombieProgress;
        } finally {
            levelData.setGameTime(originalGameTime);
            player.setItemInHand(InteractionHand.MAIN_HAND, heldItem);
            player.snapTo(playerPosition.x, playerPosition.y, playerPosition.z, playerYaw, playerPitch);
            chickenMind.discard();
            zombieBody.discard();
            zombieTarget.discard();
            for (Map.Entry<BlockPos, BlockState> entry : priorBlocks.entrySet()) {
                level.setBlockAndUpdate(entry.getKey(), entry.getValue());
            }
        }
    }

    private static double facingDot(Mob body, Vec3 displacement) {
        double length = Math.sqrt(displacement.x * displacement.x + displacement.z * displacement.z);
        if (length < 1.0E-6) return 1.0;
        double yaw = Math.toRadians(body.getYRot());
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        return (forwardX * displacement.x + forwardZ * displacement.z) / length;
    }

    private static double distance(Vec3 first, Vec3 second) {
        return first.distanceTo(second);
    }

    private static String vector(Vec3 value) {
        return String.format(java.util.Locale.ROOT, "%.3f,%.3f,%.3f",
            value.x, value.y, value.z);
    }

    private static String safeMessage(Throwable failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank()
            ? failure.getClass().getSimpleName()
            : message;
    }
}
