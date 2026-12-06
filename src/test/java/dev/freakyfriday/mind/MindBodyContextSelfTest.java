package dev.freakyfriday.mind;

/** Pure Java regression checks for nested controller/body context handling. */
public final class MindBodyContextSelfTest {
    private MindBodyContextSelfTest() {}
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        Object a = new Object();
        Object b = new Object();
        Object c = new Object();

        check(!MindBodyContext.isBound(), "context starts empty");
        check(MindBodyContext.currentPhysicalBody() == null, "unbound context has no physical body");
        check(MindBodyContext.currentController() == null, "unbound context has no controller");
        check(!MindBodyContext.isExecutingPhysicalBodyAiStep(b), "no physical-body AI phase initially");
        check(MindBodyContext.bodyFor(a) == a, "unbound controller resolves to itself");
        check(MindBodyContext.controllerFor(a) == a, "unbound body resolves to itself");

        try (MindBodyContext.Scope ignored = MindBodyContext.bind(a, b)) {
            check(MindBodyContext.isBound(), "outer context is active");
            check(MindBodyContext.currentController() == a, "top-level current controller is A");
            check(MindBodyContext.currentPhysicalBody() == b, "top-level current body is B");
            check(MindBodyContext.bodyFor(a) == b, "controller A sees physical body B");
            check(MindBodyContext.controllerFor(b) == a, "body B resolves to controller A");
            check(MindBodyContext.isExecutingController(a), "controller A is active");
            check(!MindBodyContext.isExecutingController(b), "physical body B is not mistaken for controller");
            check(MindBodyContext.bodyFor(c) == c, "unrelated object is unaffected");

            try (MindBodyContext.Scope nativeAccess = MindBodyContext.nativeEntityAccess()) {
                check(!MindBodyContext.isBound(), "native equipment snapshot suspends body routing");
                check(MindBodyContext.currentController() == null, "native snapshot exposes no routed controller");
                check(MindBodyContext.currentPhysicalBody() == null, "native snapshot exposes no routed physical body");
                check(MindBodyContext.bodyFor(a) == a, "native snapshot keeps controller entity identity");
                check(MindBodyContext.bodyFor(b) == b, "native snapshot keeps recipient entity identity");
                check(MindBodyContext.controllerFor(b) == b, "native snapshot keeps native reverse identity");
                check(!MindBodyContext.isExecutingController(a), "native snapshot is not a controller invocation");
                try (MindBodyContext.Scope nestedNative = MindBodyContext.nativeEntityAccess()) {
                    check(!MindBodyContext.isBound(), "nested native snapshot remains suspended");
                    check(MindBodyContext.bodyFor(a) == a, "nested native snapshot preserves native identity");
                }
                check(!MindBodyContext.isBound(), "closing nested native snapshot restores outer native boundary");
            }
            check(MindBodyContext.isBound(), "closing native snapshot restores routed controller context");
            check(MindBodyContext.bodyFor(a) == b, "closing native snapshot restores controller-to-body mapping");

            try (MindBodyContext.BodyAiStepScope physical = MindBodyContext.physicalBodyAiStep(b)) {
                check(MindBodyContext.isExecutingPhysicalBodyAiStep(b), "recipient-specific AI phase is visible");
                check(!MindBodyContext.isExecutingPhysicalBodyAiStep(a), "controller is not the physical AI recipient");
                try (MindBodyContext.BodyAiStepScope nestedPhysical = MindBodyContext.physicalBodyAiStep(c)) {
                    check(MindBodyContext.isExecutingPhysicalBodyAiStep(c), "nested body AI phase is visible");
                    check(!MindBodyContext.isExecutingPhysicalBodyAiStep(b), "nested phase masks outer phase");
                }
                check(MindBodyContext.isExecutingPhysicalBodyAiStep(b), "closing nested phase restores outer phase");
            }
            check(!MindBodyContext.isExecutingPhysicalBodyAiStep(b), "closing physical phase clears marker");

            try (MindBodyContext.Scope nested = MindBodyContext.bind(c, a)) {
                check(MindBodyContext.currentController() == c, "nested context exposes controller C");
                check(MindBodyContext.currentPhysicalBody() == a, "nested context exposes body A");
                check(MindBodyContext.bodyFor(c) == a, "nested controller C sees body A");
                check(MindBodyContext.controllerFor(a) == c, "nested body A resolves to controller C");
                check(MindBodyContext.bodyFor(a) == a,
                    "nearest physical body A keeps its identity instead of being remapped by ancestor controller A");
                check(MindBodyContext.controllerFor(c) == c,
                    "nearest controller C keeps its identity instead of being remapped by ancestor body");
                check(MindBodyContext.isExecutingController(c), "nested controller is active");
                check(!MindBodyContext.isExecutingController(a), "outer controller is not the active inner invocation");
            }

            // Exact reciprocal-mob case: outer A -> B, nested B -> A.
            // While A is the inner physical body, a call from its own Entity
            // spatial accessor must not redirect A.position() back to B.
            try (MindBodyContext.Scope reciprocal = MindBodyContext.bind(b, a)) {
                check(MindBodyContext.bodyFor(b) == a, "reciprocal controller B sees body A");
                check(MindBodyContext.bodyFor(a) == a,
                    "reciprocal physical body A remains the terminal spatial entity");
                check(MindBodyContext.controllerFor(a) == b,
                    "reciprocal physical body A resolves to its nearest controller B");
                check(MindBodyContext.controllerFor(b) == b,
                    "reciprocal controller B is not remapped to ancestor controller A");
            }

            check(MindBodyContext.currentController() == a, "closing nested scope restores outer controller");
            check(MindBodyContext.currentPhysicalBody() == b, "closing nested scope restores outer physical body");
            check(MindBodyContext.bodyFor(a) == b, "closing nested scope restores outer binding");
            check(MindBodyContext.controllerFor(b) == a, "closing nested scope restores inverse lookup");
        }

        check(!MindBodyContext.isBound(), "closing outer scope clears thread-local context");
        check(MindBodyContext.currentPhysicalBody() == null, "outer close clears current physical body");
        check(MindBodyContext.bodyFor(a) == a, "outer close restores default body resolution");

        // Exception unwinding must never leak a mapping into a later entity tick.
        try {
            try (MindBodyContext.Scope ignored = MindBodyContext.bind(a, b)) {
                try (MindBodyContext.BodyAiStepScope physical = MindBodyContext.physicalBodyAiStep(b)) {
                    throw new IllegalStateException("fixture");
                }
            }
        } catch (IllegalStateException expected) {
            check(expected.getMessage().equals("fixture"), "fixture exception propagated");
        }
        check(!MindBodyContext.isBound(), "try/finally unwinding clears context after exception");
        check(!MindBodyContext.isExecutingPhysicalBodyAiStep(b), "exception unwinding clears physical AI phase");

        MindBodyContext.Scope outer = MindBodyContext.bind(a, b);
        MindBodyContext.Scope inner = MindBodyContext.bind(c, a);
        try {
            outer.close();
            throw new AssertionError("out-of-order close must fail");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("LIFO"), "out-of-order close is detected");
        }
        inner.close();
        outer.close();
        check(!MindBodyContext.isBound(), "valid LIFO cleanup restores empty context");

        System.out.println("PASS MindBodyContextSelfTest: " + checks
            + " checks; nested mapping, physical AI phase, reverse lookup, exception cleanup and LIFO validation");
    }
}
