package dev.freakyfriday.mind;

import com.mojang.logging.LogUtils;
import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collection;
import java.util.Optional;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.entity.Mob;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * Dynamic, species-independent registry of native Mob AI hosts.
 *
 * The registry is confined to the logical server thread. It keeps weak
 * references to original Mob hosts so later controller/body binding can
 * preserve the host's real Goals, Brain, callbacks and mod-added state.
 * Observation is passive and does not change native AI execution.
 */
public final class MindHostRegistry {
    private static final Logger LOGGER = LogUtils.getLogger();

    private record HostRef(WeakReference<Mob> mob, String entityType) {}

    // Mob AI phases run on the logical server thread, so concurrent collections
    // and atomic counters add overhead without providing useful safety here.
    private static final Map<UUID, HostRef> HOSTS = new HashMap<>();
    private static final Map<String, Long> AI_PHASES_BY_TYPE = new HashMap<>();
    // Disabled in normal play; only operator diagnostics opt a Mob into counting.
    private static final Set<UUID> DEBUG_TICK_WATCH = new HashSet<>();
    private static final Map<UUID, Long> DEBUG_NATIVE_MOB_TICKS = new HashMap<>();
    private static final Map<UUID, Long> DEBUG_CONTROLLER_DISPATCHES = new HashMap<>();
    private static final Map<UUID, String> DEBUG_LAST_ASSIGNED_BODY = new HashMap<>();
    private static final Map<UUID, String> DEBUG_LAST_DISPATCH_RESULT = new HashMap<>();
    // Allocated only for explicit player-possession diagnostics. The normal
    // server AI hot path performs just one Set membership check for watched IDs.
    private static final Set<UUID> DEBUG_AI_PHASE_WATCH = new HashSet<>();
    private static final Map<UUID, Long> DEBUG_NATIVE_AI_PHASES = new HashMap<>();
    private static final Set<UUID> DEBUG_PHYSICAL_AI_STEP_WATCH = new HashSet<>();
    private static final Map<UUID, Long> DEBUG_PHYSICAL_AI_STEPS = new HashMap<>();
    private static final Map<UUID, DebugForwardMovementGoal> DEBUG_FORWARD_GOALS = new HashMap<>();
    private static boolean debugTickCountingActive;
    private static boolean hookActivationLogged;

    private MindHostRegistry() {}

    /**
     * Called at the start of Mob.serverAiStep on the logical server.
     * Hot path is O(1), performs no reflection, and allocates only on first sight.
     */
    public static void registerNativeHost(Mob host) {
        registerHost(host);
    }

    private static void registerHost(Mob host) {
        if (host == null || host.level().isClientSide()) return;
        UUID id = host.getUUID();
        HostRef reference = HOSTS.get(id);
        if (reference == null || reference.mob().get() != host) {
            String entityType = host.getType().toString();
            reference = new HostRef(new WeakReference<>(host), entityType);
            HOSTS.put(id, reference);
            MindBodyBindings.ensureOriginalBinding(id);
            LOGGER.debug("Freaky Friday registered native AI host {} ({})", id, entityType);
        }
    }

    /**
     * Called from ServerLevel.tickNonPassenger before the Mob's concrete tick.
     * The original controller's subclass tick executes under a scoped context;
     * Mob.tick/LivingEntity.tick mixins route its superclass physical tick to
     * the recipient body.
     */
    public static void tickAssignedController(Mob physicalBody) {
        if (physicalBody == null || physicalBody.level().isClientSide()) return;
        registerHost(physicalBody);

        UUID bodyId = physicalBody.getUUID();
        UUID controllerId = MindBodyBindings.controllerForBody(bodyId);
        if (bodyId.equals(controllerId)) {
            Vec3 positionBeforeTick = physicalBody.position();
            physicalBody.tick();
            // Keep the facing probe current after a controller is returned to
            // its own body; otherwise reversal could reuse the last swapped
            // recipient's body-facing sample.
            DebugPlayerPossession.recordBodyFacing(
                physicalBody, physicalBody, physicalBody.position().subtract(positionBeforeTick));
            return;
        }

        Mob controller = resolve(controllerId);
        if (DEBUG_TICK_WATCH.contains(controllerId)) {
            DEBUG_CONTROLLER_DISPATCHES.merge(controllerId, 1L, Long::sum);
            DEBUG_LAST_ASSIGNED_BODY.put(controllerId,
                physicalBody.getType() + "/" + physicalBody.getUUID());
            DEBUG_LAST_DISPATCH_RESULT.put(controllerId,
                controller == null ? "resolve-null" : controller.isRemoved() ? "controller-removed" : "controller-resolved");
        }
        if (controller == null || controller.isRemoved()) {
            // Keep the body ticking safely. The missing host is logged and
            // the ownership mapping is retained for recovery; never reset it
            // or reject the pair because the controller is temporarily absent.
            LOGGER.error("Freaky Friday cannot currently resolve controller {} for body {}; native body tick is used as a temporary fallback",
                controllerId, bodyId);
            physicalBody.tick();
            return;
        }

        Vec3 positionBeforeControllerTick = physicalBody.position();
        prepareControllerTick(controller, physicalBody);

        try (MindBodyContext.Scope ignored = MindBodyContext.bind(controller, physicalBody)) {
            if (DEBUG_TICK_WATCH.contains(controllerId))
                DEBUG_LAST_DISPATCH_RESULT.put(controllerId, "controller.tick-entered");
            // First run the donor's concrete tick override. MobTickBodyBridgeMixin
            // suppresses only this controller invocation's LivingEntity super-tick,
            // preserving subclass-owned mind state without double-ticking the body.
            controller.tick();

            // Run the recipient's physical LivingEntity tick without invoking
            // the recipient's concrete Mob.tick a second time. During its
            // aiStep, the controller's native serverAiStep supplies decisions
            // through recipient-owned navigation/controls; the recipient then
            // performs its complete shared LivingEntity/Mob physics, travel,
            // collision, and species-specific aiStep on its own entity.
            ((LivingEntityTickInvoker) (Object) physicalBody)
                .freakyfriday$invokeLivingEntityTick();

            // Observe the recipient's resolved movement without changing yaw.
            // Facing must come from the native controller/LookControl translation.
            Vec3 resolvedDisplacement =
                physicalBody.position().subtract(positionBeforeControllerTick);
            DebugPlayerPossession.recordBodyFacing(
                controller, physicalBody, resolvedDisplacement);
        }
    }

    /**
     * Advance the original controller's AI clock and interpolation snapshots
     * from the physical body it now inhabits. Used for both Mob and Player bodies.
     */
    public static void prepareControllerTick(Mob controller, net.minecraft.world.entity.Entity physicalBody) {
        // ServerLevel increments every loaded entity's tickCount exactly once
        // before dispatch. The controller host is still an entity in that
        // manager, so do NOT increment it here or it will count twice per
        // world tick. Its own manager turn advances the same native host clock.
        controller.xo = physicalBody.xo;
        controller.yo = physicalBody.yo;
        controller.zo = physicalBody.zo;
        controller.xOld = physicalBody.xOld;
        controller.yOld = physicalBody.yOld;
        controller.zOld = physicalBody.zOld;
        controller.yRotO = physicalBody.yRotO;
        controller.xRotO = physicalBody.xRotO;
    }

    /**
     * Species-agnostic NPC-to-NPC controller assignment. No native Goal/Brain
     * object is transplanted; original Mob hosts retain their native runtimes.
     */
    public static void exchangeMobControllers(Mob first, Mob second) {
        if (first == null || second == null) throw new IllegalArgumentException("Two Mob bodies are required");
        if (first == second) throw new IllegalArgumentException("Choose two different Mob bodies");
        if (!first.isAlive() || !second.isAlive()) throw new IllegalArgumentException("Both bodies must be alive");
        if (first.level() != second.level()) throw new IllegalArgumentException("Both bodies must be in the same dimension");
        registerHost(first);
        registerHost(second);

        // Clear body-owned pending commands before changing the ownership
        // ledger. If a required Mixin accessor/control implementation fails,
        // the old controller/body assignment remains intact rather than
        // returning an error after a partially committed swap.
        clearOutgoingMovementIntent(first);
        clearOutgoingMovementIntent(second);

        // A mind can still hold a living target reference to the body it is
        // about to inhabit. Once the bindings exchange, that reference would
        // become a self-target. Clear only those two alias cases; preserve
        // every external target so the incoming mind retains valid attention.
        prepareControllerForBody(first, second);
        prepareControllerForBody(second, first);

        // This is the commit point: after both bodies are clean, exchange the
        // two controller assignments in one ledger operation.
        MindBodyBindings.exchangeBodies(first.getUUID(), second.getUUID());
    }

    /** Resolve a Brain through the common public getBrain() contract when a Mob exposes one. */
    private static Brain<?> brainFor(Mob controller) {
        try {
            Method getter = controller.getClass().getMethod("getBrain");
            Object value = getter.invoke(controller);
            return value instanceof Brain<?> brain ? brain : null;
        } catch (NoSuchMethodException ignored) {
            return null;
        } catch (IllegalAccessException | InvocationTargetException ignored) {
            // Brain inspection is best-effort for third-party Mobs; failure to
            // expose getBrain() must never reject or partially apply a swap.
            return null;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Object brainMemoryValue(Brain<?> brain, MemoryModuleType<?> type) {
        Optional<?> memory = brain.getMemoryInternal((MemoryModuleType) type);
        // 26.2 returns null, rather than Optional.empty(), for a memory type
        // that a particular Brain has not registered.
        return memory == null ? null : memory.orElse(null);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void eraseBrainMemory(Brain<?> brain, MemoryModuleType<?> type) {
        brain.eraseMemory((MemoryModuleType) type);
    }

    private static boolean memoryContainsEntity(Object value, Entity entity) {
        if (value == entity) return true;
        if (value instanceof Collection<?> values) {
            for (Object candidate : values) {
                if (candidate == entity) return true;
            }
        }
        return false;
    }

    private static boolean eraseBrainMemoryIfReferences(Brain<?> brain, MemoryModuleType<?> type, Entity body) {
        Object value = brainMemoryValue(brain, type);
        if (!memoryContainsEntity(value, body)) return false;
        eraseBrainMemory(brain, type);
        return true;
    }

    /**
     * Remove body-owned target/perception aliases before a Mob mind changes
     * physical entities. Shared by NPC↔NPC swaps and authenticated Player
     * possession, where the incoming body is a ServerPlayer surrogate.
     */
    public static void prepareControllerForBody(Mob controller, LivingEntity incomingBody) {
        if (controller == null || incomingBody == null) return;
        if (controller.getTarget() == incomingBody) controller.setTarget(null);
        clearBrainSelfReferences(controller, incomingBody);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void stopRunningBrainBehaviors(Brain<?> brain, Mob controller) {
        // Behavior instances may hold body-specific internals beyond Brain
        // memories. MoveToTargetSink retains a Path, target position, and a
        // stuck-navigation retry cooldown. Brain.stopAll calls Behavior.stop,
        // but 26.2 MoveToTargetSink.stop may SET remainingCooldown when the
        // old body's navigation is stuck and does not reset it afterwards.
        // That old-body cooldown can then reject and erase the restored body's
        // fresh WALK_TARGET on the very next tick.
        ((Brain) brain).stopAll((ServerLevel) controller.level(), controller);
        resetMoveToTargetSinkState(brain);
    }

    private static List<dev.freakyfriday.mixin.MoveToTargetSinkStateAccessMixin>
            moveToTargetSinkBehaviors(Brain<?> brain) {
        List<dev.freakyfriday.mixin.MoveToTargetSinkStateAccessMixin> result = new ArrayList<>();
        Map<?, ?> byPriority =
            ((dev.freakyfriday.mixin.BrainBehaviorRegistryAccessMixin) (Object) brain)
                .freakyfriday$getAvailableBehaviorsByPriority();
        for (Object activityMapValue : byPriority.values()) {
            if (!(activityMapValue instanceof Map<?, ?> activityMap)) continue;
            for (Object behaviorSetValue : activityMap.values()) {
                if (!(behaviorSetValue instanceof Iterable<?> behaviors)) continue;
                for (Object behavior : behaviors) {
                    if (behavior instanceof dev.freakyfriday.mixin.MoveToTargetSinkStateAccessMixin sink) {
                        result.add(sink);
                    }
                }
            }
        }
        return result;
    }

    private static void resetMoveToTargetSinkState(Brain<?> brain) {
        for (var sink : moveToTargetSinkBehaviors(brain)) {
            sink.freakyfriday$setRemainingCooldown(0);
            sink.freakyfriday$setPath(null);
            sink.freakyfriday$setLastTargetPos(null);
        }
    }

    /** Diagnostic snapshot of all registered native MoveToTargetSink retry cooldowns. */
    public static String debugBrainMoveToTargetSinkCooldowns(Mob mob) {
        Brain<?> brain = brainFor(mob);
        if (brain == null) return "n/a";
        List<String> cooldowns = new ArrayList<>();
        for (var sink : moveToTargetSinkBehaviors(brain)) {
            cooldowns.add(Integer.toString(sink.freakyfriday$getRemainingCooldown()));
        }
        return cooldowns.toString().replace(" ", "");
    }

    private static void clearBrainSelfReferences(Mob controller, LivingEntity incomingBody) {
        Brain<?> brain = brainFor(controller);
        if (brain == null) return;

        stopRunningBrainBehaviors(brain, controller);

        // These memories directly store one entity or a collection of nearby
        // entities. They survive entity ownership changes unless explicitly
        // invalidated, and can otherwise direct the new body to attack/flee
        // from itself.
        // Damage, navigation and look intents belong to the previous
        // physical body, not to the persistent controller's mind. A stale
        // HURT_BY memory can keep VillagerPanicTrigger active even after the
        // hostile sensor cache has been cleared.
        eraseBrainMemory(brain, MemoryModuleType.HURT_BY);
        eraseBrainMemory(brain, MemoryModuleType.HURT_BY_ENTITY);
        eraseBrainMemory(brain, MemoryModuleType.PATH);
        eraseBrainMemory(brain, MemoryModuleType.WALK_TARGET);
        eraseBrainMemory(brain, MemoryModuleType.LOOK_TARGET);
        brain.setActiveActivityIfPossible(Activity.IDLE);

        // All NEAREST_* memories are sensor outputs tied to the old body's
        // location, field of view, and threat radius. They must be recomputed
        // after the body changes even when their current value is not the new
        // body; it may be a now-dead or distant entity from the old context.
        eraseBrainMemory(brain, MemoryModuleType.NEAREST_HOSTILE);
        eraseBrainMemory(brain, MemoryModuleType.NEAREST_ATTACKABLE);
        eraseBrainMemory(brain, MemoryModuleType.NEAREST_VISIBLE_ADULT);
        eraseBrainMemory(brain, MemoryModuleType.NEAREST_VISIBLE_NEMESIS);
        eraseBrainMemory(brain, MemoryModuleType.NEAREST_VISIBLE_ZOMBIFIED);
        eraseBrainMemory(brain, MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES);
        eraseBrainMemory(brain, MemoryModuleType.NEAREST_LIVING_ENTITIES);
        eraseBrainMemory(brain, MemoryModuleType.NEAREST_PLAYERS);

        // Preserve intentional interaction state unless it would become a
        // direct self-target on the newly assigned physical body.
        eraseBrainMemoryIfReferences(brain, MemoryModuleType.ATTACK_TARGET, incomingBody);
        eraseBrainMemoryIfReferences(brain, MemoryModuleType.INTERACTION_TARGET, incomingBody);
    }

    /** Test-only hook that plants the stale hostile-memory alias before exchange. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean debugSeedNearestHostileMemory(Mob controller, Mob target) {
        Brain<?> brain = brainFor(controller);
        if (brain == null) return false;
        // The Brain API distinguishes an unregistered memory type by
        // returning null from getMemoryInternal in 26.2.
        Optional<?> memorySlot = brain.getMemoryInternal((MemoryModuleType) MemoryModuleType.NEAREST_HOSTILE);
        if (memorySlot == null) return false;
        try {
            brain.setMemory(MemoryModuleType.NEAREST_HOSTILE, target);
            return true;
        } catch (RuntimeException notRegistered) {
            return false;
        }
    }

    /** Test-only assertion for the stale hostile-memory alias after exchange. */
    public static boolean debugBrainNearestHostileTargets(Mob controller, Mob target) {
        Brain<?> brain = brainFor(controller);
        return brain != null
            && brainMemoryValue(brain, MemoryModuleType.NEAREST_HOSTILE) == target;
    }

    /**
     * Navigation paths, MoveControl operations, movement axes, pending jump
     * commands, and pending look targets are transient commands from the
     * outgoing mind. Clear those commands, but preserve the physical body's
     * complete resolved velocity vector. Horizontal momentum is body state too:
     * an exchange must not abruptly erase inertia or silently stop a fall/jump.
     */
    private static void clearOutgoingMovementIntent(Mob body) {
        // Navigation and MoveControl hold separate transient commands. Stopping
        // the path alone does not reset MoveControl's MOVE_TO/STRAFE operation.
        body.getNavigation().stop();
        body.getMoveControl().setWait();

        // JumpControl also caches a one-tick command, while LivingEntity keeps
        // the resolved jumping input bit. Drop both commands but preserve the
        // body's already-resolved vertical velocity and noJumpDelay cooldown.
        ((JumpControlStateAccess) (Object) body.getJumpControl())
            .freakyfriday$setPendingJump(false);
        body.setJumping(false);

        // LookControl retains a short-lived target independent of body yaw.
        // Keep the physical body's current orientation, but discard the
        // outgoing mind's pending look target.
        ((LookControlStateAccess) (Object) body.getLookControl())
            .freakyfriday$setLookAtCooldown(0);

        body.setSpeed(0.0F);
        body.xxa = 0.0F;
        body.yya = 0.0F;
        body.zza = 0.0F;
        // Do not change getDeltaMovement(): the vector is already-resolved
        // physical momentum, not a pending navigation/MoveControl command.
    }

    /**
     * Operator-only development hook. Exchanges original native controller
     * assignments and clears outgoing transient movement commands.
     */
    public static void debugExchangeControllers(Mob first, Mob second) {
        if (first == null || second == null) throw new IllegalArgumentException("Two Mob bodies are required");
        if (first == second) throw new IllegalArgumentException("Choose two different Mob bodies");
        UUID firstBody = first.getUUID();
        UUID secondBody = second.getUUID();
        exchangeMobControllers(first, second);
        UUID firstControllerNow = MindBodyBindings.controllerForBody(firstBody);
        UUID secondControllerNow = MindBodyBindings.controllerForBody(secondBody);
        LOGGER.info("Freaky Friday DEBUG exchange result: body {} ({}) now runs controller {} ({}); body {} ({}) now runs controller {} ({})",
            firstBody, first.getType(), firstControllerNow, typeOf(firstControllerNow),
            secondBody, second.getType(), secondControllerNow, typeOf(secondControllerNow));
    }

    private static String typeOf(UUID controllerId) {
        Mob host = resolve(controllerId);
        return host == null ? "unloaded" : host.getType().toString();
    }

    /** Invokes one real native controller/body tick from an operator command on the server thread. */
    public static void debugTickBody(Mob physicalBody) {
        if (physicalBody == null) throw new IllegalArgumentException("A Mob body is required");
        UUID controllerId = MindBodyBindings.controllerForBody(physicalBody.getUUID());
        Mob controller = resolve(controllerId);
        int before = controller == null ? -1 : controller.tickCount;
        tickAssignedController(physicalBody);
        int after = controller == null ? -1 : controller.tickCount;
        LOGGER.info("Freaky Friday DEBUG tick: body {} ({}) ran controller {} ({}) tickCount {} -> {}",
            physicalBody.getUUID(), physicalBody.getType(), controllerId, typeOf(controllerId), before, after);
    }

    /** Start a bounded diagnostic counter for one selected Mob's concrete Mob.tick calls. */
    public static void startDebugMobTickCounter(Mob mob) {
        if (mob == null) throw new IllegalArgumentException("A Mob is required");
        UUID id = mob.getUUID();
        DEBUG_TICK_WATCH.add(id);
        DEBUG_NATIVE_MOB_TICKS.put(id, 0L);
        DEBUG_CONTROLLER_DISPATCHES.put(id, 0L);
        DEBUG_LAST_ASSIGNED_BODY.put(id, "none");
        DEBUG_LAST_DISPATCH_RESULT.put(id, "none");
        debugTickCountingActive = true;
    }

    /** Called by the Mob.tick HEAD Mixin; normal play takes one predictable boolean branch. */
    public static void countDebugMobTick(Mob mob) {
        if (!debugTickCountingActive || mob == null) return;
        UUID id = mob.getUUID();
        if (DEBUG_TICK_WATCH.contains(id))
            DEBUG_NATIVE_MOB_TICKS.merge(id, 1L, Long::sum);
    }

    public static long debugMobTickCount(Mob mob) {
        if (mob == null) return -1L;
        return DEBUG_NATIVE_MOB_TICKS.getOrDefault(mob.getUUID(), -1L);
    }

    public static long debugControllerDispatchCount(Mob controller) {
        if (controller == null) return -1L;
        return DEBUG_CONTROLLER_DISPATCHES.getOrDefault(controller.getUUID(), 0L);
    }

    public static String debugLastAssignedBody(Mob controller) {
        if (controller == null) return "none";
        return DEBUG_LAST_ASSIGNED_BODY.getOrDefault(controller.getUUID(), "none");
    }

    public static String debugLastDispatchResult(Mob controller) {
        if (controller == null) return "none";
        return DEBUG_LAST_DISPATCH_RESULT.getOrDefault(controller.getUUID(), "none");
    }

    /** Enable per-host AI-phase counting for an explicit live-server diagnostic. */
    public static void startDebugAiPhaseCounter(Mob mob) {
        if (mob == null) throw new IllegalArgumentException("A Mob is required");
        UUID id = mob.getUUID();
        DEBUG_AI_PHASE_WATCH.add(id);
        DEBUG_NATIVE_AI_PHASES.put(id, 0L);
    }

    /** Stop and discard the selected host's diagnostic counter. */
    public static void stopDebugAiPhaseCounter(Mob mob) {
        if (mob == null) return;
        UUID id = mob.getUUID();
        DEBUG_AI_PHASE_WATCH.remove(id);
        DEBUG_NATIVE_AI_PHASES.remove(id);
    }

    public static long debugAiPhaseCount(Mob mob) {
        if (mob == null) return -1L;
        return DEBUG_NATIVE_AI_PHASES.getOrDefault(mob.getUUID(), -1L);
    }

    /** Watch complete physical LivingEntity.aiStep executions for one Mob. */
    public static void startDebugPhysicalAiStepCounter(Mob mob) {
        if (mob == null) throw new IllegalArgumentException("A Mob is required");
        UUID id = mob.getUUID();
        DEBUG_PHYSICAL_AI_STEP_WATCH.add(id);
        DEBUG_PHYSICAL_AI_STEPS.put(id, 0L);
    }

    /** Called after the recipient's complete shared aiStep body returns successfully. */
    public static void countDebugPhysicalAiStep(LivingEntity body) {
        if (body == null || !MindBodyContext.isExecutingPhysicalBodyAiStep(body)) return;
        UUID id = body.getUUID();
        if (DEBUG_PHYSICAL_AI_STEP_WATCH.contains(id))
            DEBUG_PHYSICAL_AI_STEPS.merge(id, 1L, Long::sum);
    }

    public static long debugPhysicalAiStepCount(Mob body) {
        if (body == null) return -1L;
        return DEBUG_PHYSICAL_AI_STEPS.getOrDefault(body.getUUID(), -1L);
    }

    /** Remove all native goal entries from an isolated operator test mind. */
    public static void clearGoalsForDebugTest(Mob mob) {
        if (mob == null) throw new IllegalArgumentException("A Mob is required");
        MobGoalSelectorAccess selectors = (MobGoalSelectorAccess) (Object) mob;
        selectors.freakyfriday$getGoalSelector().removeAllGoals(goal -> true);
        selectors.freakyfriday$getTargetSelector().removeAllGoals(goal -> true);
    }

    /** Install a deterministic one-way movement goal on the original mind host for live tests only. */
    public static void installDebugForwardMovementGoal(Mob controller) {
        if (controller == null) throw new IllegalArgumentException("A Mob is required");
        registerHost(controller);
        removeDebugForwardMovementGoal(controller);
        DebugForwardMovementGoal goal = new DebugForwardMovementGoal(controller);
        ((MobGoalSelectorAccess) (Object) controller)
            .freakyfriday$getGoalSelector().addGoal(Integer.MIN_VALUE, goal);
        DEBUG_FORWARD_GOALS.put(controller.getUUID(), goal);
        LOGGER.info("Freaky Friday DEBUG installed forward movement probe on controller {} ({})",
            controller.getUUID(), controller.getType());
    }

    public static void removeDebugForwardMovementGoal(Mob controller) {
        if (controller == null) return;
        ((MobGoalSelectorAccess) (Object) controller)
            .freakyfriday$getGoalSelector().removeAllGoals(goal -> goal instanceof DebugForwardMovementGoal);
        DEBUG_FORWARD_GOALS.remove(controller.getUUID());
    }

    public static long debugForwardMovementGoalTicks(Mob controller) {
        if (controller == null) return -1L;
        DebugForwardMovementGoal goal = DEBUG_FORWARD_GOALS.get(controller.getUUID());
        return goal == null ? -1L : goal.ticks();
    }

    public static void observeServerAiPhase(Mob host) {
        if (host == null || host.level().isClientSide()) return;
        registerHost(host);

        if (!hookActivationLogged) {
            hookActivationLogged = true;
            LOGGER.info("Freaky Friday 26.2 native Mob AI observer is active");
        }

        HostRef reference = HOSTS.get(host.getUUID());
        if (reference != null) {
            AI_PHASES_BY_TYPE.merge(reference.entityType(), 1L, Long::sum);
        }
        if (DEBUG_AI_PHASE_WATCH.contains(host.getUUID())) {
            DEBUG_NATIVE_AI_PHASES.merge(host.getUUID(), 1L, Long::sum);
        }
    }

    /** Resolves an original controller host while it remains strongly reachable elsewhere. */
    public static Mob resolve(UUID hostId) {
        HostRef reference = HOSTS.get(hostId);
        Mob host = reference == null ? null : reference.mob().get();
        if (host == null && reference != null) HOSTS.remove(hostId, reference);
        return host;
    }

    /** Lightweight diagnostic snapshot; no live entity objects escape. */
    public static List<TypeObservation> observedTypes() {
        List<TypeObservation> result = new ArrayList<>(AI_PHASES_BY_TYPE.size());
        AI_PHASES_BY_TYPE.forEach((type, ticks) -> result.add(new TypeObservation(type, ticks)));
        result.sort(Comparator.comparing(TypeObservation::entityType));
        return List.copyOf(result);
    }

    public static int liveHostCount() {
        int count = 0;
        var iterator = HOSTS.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().mob().get() == null) iterator.remove();
            else count++;
        }
        return count;
    }

    public record TypeObservation(String entityType, long aiPhaseCount) {}
}
