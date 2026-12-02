# R0.14.41 AI/physics ownership audit

**Target:** Minecraft 26.2 / NeoForge 26.2.0.95  
**Audited source:** R0.14.41 on `feature/whole-mind-swap`  
**Status:** A concrete architecture defect is visible in source. Exact 26.2 bytecode inspection is being added before the tick bridge is changed.

## Observed control flow

For a Mob whose mind is assigned to a different Mob body, the current server dispatch is:

1. `ServerLevelMobTickDispatchMixin` intercepts the body's normal `Entity.tick()` and calls `MindHostRegistry.tickAssignedController(body)`.
2. `MindHostRegistry.tickAssignedController` enters `MindBodyContext.bind(controller, physicalBody)`, calls the donor's full concrete `controller.tick()`, then calls only `physicalBody.freakyfriday$invokeLivingEntityTick()`.
3. `MobTickBodyBridgeMixin` suppresses the donor controller's `LivingEntity.tick()` call, so the donor Mob's concrete tick override continues without its original superclass tick.
4. The receiving body's base `LivingEntity.tick()` eventually enters `LivingEntityAiStepBodyBridgeMixin`.
5. That bridge invokes the donor controller's base `Mob.aiStep()`, then invokes the physical body's `aiStep()` inside `MindBodyContext.physicalBodyAiStep(...)`.
6. `MobAiStepBodyOwnershipMixin` handles these two contexts differently: for the controller it explicitly calls `super.aiStep()`; for the physical-body phase it returns without running the body's `Mob.aiStep()`.
7. `LivingEntityPhysicalAiStepMixin` also skips `LivingEntity.aiStep()` during the physical-body phase.

The result is that the shared `LivingEntity.aiStep()` movement/physics phase is executed with the **controller object as its receiver**, while selected method calls such as `move`, position, dimensions, rotation and velocity are redirected to the receiving body. The physical body's own shared `LivingEntity.aiStep()` is suppressed.

## Why this is a structural defect

Entity movement/physics code operates on more state than position and velocity alone. Grounding, collision, fall tracking, fluid contact, jump state, and other tick-local flags are examples of state that must be consistently associated with the body whose collision box is moving.

The current `EntityBodyContextMixin` redirects a selected set of accessors and mutators, but does not currently show a complete mediation layer for all physical tick state. Any unredirected field read during the controller's `LivingEntity.aiStep()` observes the controller's own state, while movement may be applied to the recipient. Any unredirected field write may likewise mutate the wrong entity.

This is a plausible structural explanation for inconsistent movement and periodic vertical impulses in cross-species exchanges, including the reported Villager/Zombie result. It is **not yet proof of the exact Villager impulse instruction**; the exact Minecraft 26.2 method bytecode must identify the relevant reads and writes before an implementation change is made.

## Required 26.2 bytecode inspection

The new CI task `scripts/audit-entity-ai-bytecode.sh` exports the exact patched classes used by the target build. Inspect the method bodies and call graph for:

- `Entity.tick`, `Entity.baseTick`, `Entity.move`, `Entity.onGround`, `Entity.setOnGround`, gravity, collision, fluid-contact, and velocity methods;
- `LivingEntity.tick`, `LivingEntity.aiStep`, `LivingEntity.travel`, jump, fall, and collision handling;
- `Mob.tick`, `Mob.aiStep`, `Mob.serverAiStep`, and `Mob.customServerAiStep`;
- the exact point where AI selection/control output becomes physical movement;
- direct field accesses that bypass the currently redirected methods.

Do not infer the call order from comments or method names. Record the exact mapped bytecode call sequence.

## Design direction to validate

The controller must own decision-making state and retain its native AI runtime. The recipient must own physical integration: its own position, bounding box, collision resolution, gravity, grounding, fluid contact, fall tracking, velocity integration, and species-specific physical tick behavior.

The next implementation must separate those phases explicitly rather than running shared physical integration on the controller and attempting to virtualize it through a partial set of Entity accessors. Before changing the runtime, use the 26.2 bytecode audit to identify which parts of `Mob.tick`, `Mob.aiStep`, `LivingEntity.aiStep`, and `LivingEntity.travel` are decision/controller work versus recipient-body physics. Preserve original owner-bound Goal/Brain objects; do not replace this defect with Goal/Brain transplantation.

## Acceptance tests for this subsystem

On a real 26.2 dedicated server, log controller UUID/type and body UUID/type plus, before and after every relevant phase:

- position, yaw/pitch, velocity;
- on-ground, vertical/horizontal collision, fall distance;
- gravity and fluid contact;
- movement axes, MoveControl operation/wanted target, navigation intent;
- damage/attack outcomes and target UUID.

Run Villager ↔ Zombie, Chicken ↔ Zombie, and Creeper ↔ Zombie in both directions. A pass requires the receiving body to move using the incoming controller's decision while its own physical integration remains self-consistent. Fail on an unexplained upward impulse, movement being applied to both bodies, stale target/self-target, wrong facing, duplicate physical tick, or non-reversible state. The current mapping/tick-count smoke is not sufficient.

No new user-facing JAR may be issued until this subsystem and the real connected-client Player ↔ Mob path both pass their gameplay gates.

## Implementation attempt — exact call-site split

The first implementation experiment separated the donor's serverAiStep() from the recipient's full aiStep(), but bytecode review exposed an ordering issue: in Minecraft 26.2, LivingEntity.aiStep() calls serverAiStep() *inside* its own method, after input preparation and before jump/travel resolution. Executing the donor phase before the recipient's complete method would still move that operation to the wrong point in the tick.

The current branch therefore uses a narrower interception:

1. The receiving Mob enters its own normal Mob.aiStep() and LivingEntity.aiStep() once.
2. At the original LivingEntity.aiStep() -> serverAiStep() invocation, the mixin redirects that single call to the incoming controller's Mob.serverAiStep() through an invoker.
3. The donor's native GoalSelector/targetSelector and customServerAiStep() stay on the donor host. Its navigation, sensing, MoveControl, LookControl, and JumpControl field lookups resolve to the physical body using the existing service-owner redirects.
4. Control returns to the same receiving body's LivingEntity.aiStep() continuation. Its raw jumping, noJumpDelay, movement axes, velocity, gravity, travel, and collision operations therefore stay on the physical body and retain the original vanilla call order.
5. The receiving body's own original serverAiStep is not run a second time. Its outgoing mind's goals are not invoked for that body during this phase.

The old MobAiStepBodyOwnershipMixin server-AI invoker remains available for the separate ServerPlayer route; the Mob/Mob branch no longer runs the donor's full aiStep().

### New runtime probes

The branch now includes operator-only test support:
- A deterministic Goal stored in the donor Zombie's native GoalSelector, which writes a forward movement target through the receiving body's MoveControl.
- Commands to clear only the isolated test pair's goal selectors, arm per-mind serverAiStep counters and per-body completed aiStep counters, install/remove the movement Goal, and sample entity/world ticks, position, facing, velocity, gravity, grounding, collision, and Goal ticks.
- A dedicated-server test that exchanges Zombie ↔ Villager, verifies the Villager body moves under the Zombie mind while the vacated Zombie body remains still, reverses the exchange and verifies the Zombie body moves again, checks that each body's complete physical aiStep and donor-owned concrete Mob.tick counts each match its entity tick count, validates facing, and rejects unexplained vertical movement. The test mind is deliberately a Zombie so Villager Brain navigation cannot compete with the deterministic Goal; the receiving Villager still executes its own physical Mob/LivingEntity tick.

**Status: unverified implementation.** This is a deterministic server-side runtime test of the mind-to-body execution boundary, not proof that natural cross-species behavior is fully compatible. It does not test the connected client, camera/body identity, inventory, attacks, death, or modded entities. A passing CI build or this controlled Goal test does not authorize release. The Villager/Zombie natural-AI scenario and Player/Mob connected-client path remain acceptance blockers.

## Exchange-boundary command reset

Bytecode review of the actual 26.2 MoveControl API found that stopping PathNavigation does **not** clear the separate MoveControl operation. A body can retain MOVE_TO or STRAFE after its controller changes, so its old wanted position may still be applied by the next MoveControl tick. The exchange reset now clears navigation, MoveControl operation, pending jump, jumping input, movement axes/speed, and LookControl's target cooldown.

The exchange reset now also:
- calls MoveControl.setWait() to clear the old wanted movement operation;
- clears JumpControl's pending jump bit and LivingEntity's resolved jumping input, while preserving the body's no-jump-delay cooldown;
- clears LookControl's short-lived look-at cooldown while retaining the physical body's current yaw, head yaw, and pitch;
- preserves the complete already-resolved X/Y/Z velocity vector. Horizontal momentum is physical body state too, not a stale controller command.

The jump and look command bits are exposed through narrow Mixin accessors. These are body-owned pending commands, not mind state to carry across an exchange.

The reciprocal controlled-Goal test plants stale MOVE_TO, jump, and look commands on both bodies immediately before each exchange. It verifies all six command states clear synchronously and deliberately seeds non-zero X/Y/Z velocity on both bodies to assert that the transaction preserves momentum. The probe velocity is cleared immediately afterwards so it cannot contaminate the motion-leak assertions.

