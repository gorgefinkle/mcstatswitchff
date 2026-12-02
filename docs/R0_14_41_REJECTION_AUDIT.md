# R0.14.41 rejection audit — release gate

**Audited ref:** `feature/whole-mind-swap` at `12aa59450ae22f0359938ce80388c194cf6c5e9d`  
**Status:** R0.14.41-alpha is rejected by real gameplay feedback. It is not a user-test-ready build. Do not issue another user-facing JAR until the release gates below pass.

This is a source and test audit, not a claim that the underlying gameplay defect has already been fixed.

## Confirmed gaps in the current runtime path

### 1. The actual book path

`MindSwapSessions.select` calls `MindExchangeRuntime.exchange`.

- Player ↔ Mob routes to `PlayerPossessionState.begin`.
- Mob ↔ Mob routes directly to `MindHostRegistry.exchangeMobControllers`.
- The book path does not call `NativeBrainSwap.exchange` or `GoalMindRuntime.exchange`. Those are separate experimental implementations and must not be mistaken for the live runtime.

The R0.14 surrogate design is an intentional identity split: the authenticated account remains the connection endpoint, its server-side entity is removed, a distinct surrogate represents the displaced Player body, and the selected Mob is the player-controlled body. The surrogate is not, by itself, proof of the reported defect. The actual client camera, visible bodies, packet routing, and controls must be tested together.

### 2. Mob ↔ Mob smoke test did not prove a mind/body exchange

`scripts/test-server-mixin.sh` exchanges a Zombie and Creeper, then samples the Creeper controller's fuse progress and tick counters. It asserts that the controller's concrete `Mob.tick` count matches its entity tick count and checks the UUID assignment log.

It does **not** assert that:
- the receiving physical body moved because of the incoming mind's decision;
- the receiving body faced the direction of that movement;
- the incoming mind perceived the new body's surroundings or selected valid targets there;
- attacks, damage, collision, jumping, or other body actions occurred on the receiving body;
- a Villager ↔ Zombie exchange behaved correctly;
- reversing the exchange restored the prior decision state and body ownership.

The current test can therefore pass while the visible behavior is still wrong.

### 3. Current body virtualization has unproven coverage

`MindHostRegistry.tickAssignedController` invokes the original controller's concrete tick under `MindBodyContext`, then invokes the recipient's `LivingEntity` tick. This preserves the native controller host, but correctness depends on every relevant body-facing read and write being mediated.

Current mixins route selected Entity, LivingEntity, and Mob methods/services. That is not proof that all physical state is rebound. Fields and behaviors requiring specific audit include collision/on-ground state, fall distance, velocity and travel internals, tick-relative state, target references, Brain memories, navigation state, and subclass-specific actions.

`MobBodyServicesMixin` rejects a controller's own physical body as a target, but a complete target/attention transfer and revalidation path is not demonstrated. This is a concrete area to investigate for reciprocal cross-species pairs, where an old target can become the controller's new physical body.

### 4. Player ↔ Mob smoke test did not exercise a connected client

The server fixture in `DebugPlayerPossession` creates an embedded ServerPlayer/connection and injects movement/look packets. It verifies selected server-side identity, mapping, and movement invariants.

The graphical smoke in `scripts/test-client-mixins.sh` launches the client to the title screen and checks that mixins apply. It does not connect to a server, receive a possession camera packet, move a Mob, render the displaced body, or verify that the old local-player body is no longer presented as the controlled body.

It therefore cannot catch:
- the player remaining visually in their original body;
- the camera staying on the player while the Mob moves elsewhere;
- stale LocalPlayer input, camera rotation, or position packets;
- the surrogate being absent, duplicated, or rendered incorrectly;
- real attack, damage, inventory, death, and reversal behavior.

The current manual failure is authoritative over those synthetic checks.

## Mandatory gates before another user-facing JAR

### A. Real connected-client player test

Use a real NeoForge 26.2 client connected to a dedicated 26.2 server. Start possession through the same book-selection and packet path used in gameplay, not a debug-only fixture.

The test must verify on both server and client:
- camera entity is the selected Mob and remains there while moving;
- the selected Mob is the body moved by keyboard input and mouse look;
- no visible or moving duplicate of the account's original LocalPlayer remains;
- the displaced Player body is represented exactly once and is independently driven by the displaced Mob mind;
- attack, swing, block interaction, item use, drop, inventory, health, damage, death, and cancellation operate on the intended bodies;
- reversal restores the authenticated account entity, inventory, camera, and connection without duplicates or stale mappings;
- chunk tracking remains correct after the two physical bodies separate.

### B. Real reciprocal cross-species AI tests

At minimum:
- Villager ↔ Zombie, both directions;
- Chicken ↔ Zombie, both directions;
- Skeleton ↔ Zombie, both directions;
- Creeper ↔ Zombie, both directions;
- a large/atypical pair such as Ender Dragon ↔ Chicken, in a safe isolated fixture.

For each pair, record both entity UUIDs and types, assigned controller UUIDs, target/attention state, positions, rotations, velocity, on-ground/collision state, navigation requests, and actual movement/action outcomes. Assert that each receiving body is driven by the incoming mind, not merely that a mapping changed or a controller tick counter advanced. Check for unexplained vertical impulses, duplicated movement, stale self-targets, and incorrect facing. Reverse the exchange and repeat the test.

### C. Regression and lifecycle tests

Repeat exchanges and reversals, verify one physical tick per entity tick, and cover death, removal, unload/reload, dimension change, disconnect, and rollback. Add at least one vanilla-to-modded and one modded-to-modded pair before claiming the universal compatibility gate.

### D. Honest release status

Compilation, JAR integrity, mixin application, pure-Java tests, server fixtures with injected input, and title-screen client startup are engineering checks only. They are not gameplay acceptance. Do not call the build ready for user testing until A and B pass on a connected client and a real server. Keep the JAR internal to engineering validation until the gates close.

## Immediate source investigations

1. Trace the clientbound camera transition and client entity removal/addition during a real session. Determine whether the LocalPlayer remains visible or whether the camera packet/entity tracking fails.
2. Audit every body-facing state read/write used by the donor's tick and AI phases. Prioritize vertical motion, ground/collision state, travel, tick-relative state, and body-bound controls.
3. Add explicit target/attention rebinding and revalidation at exchange boundaries; test a pair whose pre-swap target becomes the controller's new body.
4. Replace mapping-only success markers with assertions on physical-body movement, facing, action outcomes, and reversal.
5. Remove or clearly quarantine dead experimental paths so the book runtime and documentation describe the same implementation.
