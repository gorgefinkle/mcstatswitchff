package dev.freakyfriday.mind;

import java.util.Objects;

/**
 * Re-entrant, thread-scoped mapping between an original controller host and
 * the physical body it currently drives.
 *
 * The context stores identity tokens rather than Minecraft-specific objects,
 * which lets the same mechanism serve NPC controllers and player controllers.
 * Callers are responsible for casting a resolved body to the expected type.
 *
 * All use is confined to a single logical server tick thread. Nested dispatches
 * are supported and must close in strict LIFO order.
 */
public final class MindBodyContext {
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<BodyAiStepFrame> PHYSICAL_BODY_AI_STEP = new ThreadLocal<>();

    private MindBodyContext() {}

    /** Pushes a controller → physical-body mapping for the current call stack. */
    public static Scope bind(Object controller, Object physicalBody) {
        Objects.requireNonNull(controller, "controller");
        Objects.requireNonNull(physicalBody, "physicalBody");
        Frame frame = new Frame(controller, physicalBody, CURRENT.get(), Thread.currentThread(), false);
        CURRENT.set(frame);
        return new Scope(frame);
    }

    /**
     * Temporarily suspend all mind/body routing while vanilla code snapshots
     * an entity's own persistent state. In particular, LivingEntity's
     * detectEquipmentUpdates must compare and publish the Mob host's real
     * equipment, not the surrogate Player inventory currently exposed to its
     * AI through bodyFor().
     *
     * This is a normal LIFO scope. Nested bind() calls inside it may still
     * establish their own mapping; closing those calls restores this native
     * identity boundary before the outer controller context is resumed.
     */
    public static Scope nativeEntityAccess() {
        Frame frame = new Frame(null, null, CURRENT.get(), Thread.currentThread(), true);
        CURRENT.set(frame);
        return new Scope(frame);
    }

    /**
     * Resolves the physical body associated with this controller, or the input
     * itself. The nearest frame's physical-body identity takes precedence over
     * an ancestor frame where the same object was a controller. In reciprocal
     * swaps, one Mob can be the current body and an ancestor controller at once.
     * Returning the ancestor's body for that entity makes its own position()
     * and other spatial accessors recurse between the two Mobs.
     */
    public static Object bodyFor(Object controller) {
        Objects.requireNonNull(controller, "controller");
        for (Frame frame = CURRENT.get(); frame != null; frame = frame.parent) {
            if (frame.nativeEntityAccess) return controller;
            if (frame.physicalBody == controller) return controller;
            if (frame.controller == controller) return frame.physicalBody;
        }
        return controller;
    }

    /**
     * Resolves the active controller for a physical body, or the input itself.
     * Like bodyFor, the nearest frame owns the identity decision: a current
     * controller must not be rebound as an ancestor frame's physical body.
     */
    public static Object controllerFor(Object physicalBody) {
        Objects.requireNonNull(physicalBody, "physicalBody");
        for (Frame frame = CURRENT.get(); frame != null; frame = frame.parent) {
            if (frame.nativeEntityAccess) return physicalBody;
            if (frame.physicalBody == physicalBody) return frame.controller;
            if (frame.controller == physicalBody) return physicalBody;
        }
        return physicalBody;
    }

    /** True only while this object is the active native controller invocation. */
    public static boolean isExecutingController(Object controller) {
        Frame current = CURRENT.get();
        return current != null && !current.nativeEntityAccess && current.controller == controller;
    }

    /** The physical body owned by the topmost controller invocation, or null when unbound. */
    public static Object currentPhysicalBody() {
        Frame current = CURRENT.get();
        return current == null || current.nativeEntityAccess ? null : current.physicalBody;
    }

    /** The controller host for the topmost body mapping, or null when unbound. */
    public static Object currentController() {
        Frame current = CURRENT.get();
        return current == null || current.nativeEntityAccess ? null : current.controller;
    }

    public static boolean isBound() {
        Frame current = CURRENT.get();
        return current != null && !current.nativeEntityAccess;
    }

    /**
     * Marks the complete physical recipient aiStep phase. During this phase,
     * its full shared LivingEntity/Mob physics and subclass behavior execute
     * against the receiving body. LivingEntityAiStepBodyBridgeMixin routes the
     * serverAiStep call at its native position to the incoming controller;
     * MobServerAiStepMixin remains a fail-safe against a second autonomous
     * serverAiStep on the physical body.
     */
    public static BodyAiStepScope physicalBodyAiStep(Object physicalBody) {
        Objects.requireNonNull(physicalBody, "physicalBody");
        BodyAiStepFrame frame = new BodyAiStepFrame(
            physicalBody, PHYSICAL_BODY_AI_STEP.get(), Thread.currentThread());
        PHYSICAL_BODY_AI_STEP.set(frame);
        return new BodyAiStepScope(frame);
    }

    public static boolean isExecutingPhysicalBodyAiStep(Object physicalBody) {
        BodyAiStepFrame frame = PHYSICAL_BODY_AI_STEP.get();
        return frame != null && frame.physicalBody == physicalBody;
    }

    private record Frame(Object controller, Object physicalBody, Frame parent,
                         Thread ownerThread, boolean nativeEntityAccess) {}
    private record BodyAiStepFrame(Object physicalBody, BodyAiStepFrame parent, Thread ownerThread) {}

    public static final class BodyAiStepScope implements AutoCloseable {
        private final BodyAiStepFrame frame;
        private boolean closed;

        private BodyAiStepScope(BodyAiStepFrame frame) {
            this.frame = frame;
        }

        @Override
        public void close() {
            if (closed) return;
            if (Thread.currentThread() != frame.ownerThread) {
                throw new IllegalStateException("Physical-body AI phase must close on its opening server thread");
            }
            if (PHYSICAL_BODY_AI_STEP.get() != frame) {
                throw new IllegalStateException("Physical-body AI phases must close in LIFO order");
            }
            if (frame.parent == null) PHYSICAL_BODY_AI_STEP.remove();
            else PHYSICAL_BODY_AI_STEP.set(frame.parent);
            closed = true;
        }
    }

    public static final class Scope implements AutoCloseable {
        private final Frame frame;
        private boolean closed;

        private Scope(Frame frame) {
            this.frame = frame;
        }

        @Override
        public void close() {
            if (closed) return;
            if (Thread.currentThread() != frame.ownerThread) {
                throw new IllegalStateException("Mind/body context must be closed on its opening server thread");
            }
            if (CURRENT.get() != frame) {
                throw new IllegalStateException("Mind/body contexts must be closed in LIFO order");
            }
            if (frame.parent == null) CURRENT.remove();
            else CURRENT.set(frame.parent);
            closed = true;
        }
    }
}
