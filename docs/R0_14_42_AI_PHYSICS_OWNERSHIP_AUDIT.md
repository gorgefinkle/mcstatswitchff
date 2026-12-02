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
