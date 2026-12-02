# Freaky Friday — Whole Mind Swap

**Gameplay direction:** one book, two living bodies, exchange their complete minds/controllers.

- **Mob ↔ Mob:** exchange minds while physical bodies remain unchanged.
- **Player ↔ Player:** each authenticated user controls the other's physical avatar; account identity remains attached to the account.
- **Player ↔ Mob:** the player controls the Mob body while the displaced Mob mind controls the vacated Player body.
- Reverse the exchange to restore the original assignments.

The binding product requirements are in [docs/UNIVERSAL_MIND_EXCHANGE_ARCHITECTURE.md](docs/UNIVERSAL_MIND_EXCHANGE_ARCHITECTURE.md). The AI-runtime investigation is in [docs/DYNAMIC_AI_CAPTURE_STUDY.md](docs/DYNAMIC_AI_CAPTURE_STUDY.md). The Player/Mob identity design is in [docs/NPC_PLAYER_SWAP_26_2_DESIGN.md](docs/NPC_PLAYER_SWAP_26_2_DESIGN.md).

<!-- Validation branch follows the current R0.14.42 source snapshot. -->

## Current engineering status — NOT TEST-READY

**R0.14.41-alpha was rejected by real gameplay testing on December 2, 2026. Do not distribute it as a test-ready build.** The observed failures were that the client remained in the original player body while a second body moved, and a Villager/Zombie exchange produced intermittent upward movement.

The source-level rejection audit is [docs/R0_14_41_REJECTION_AUDIT.md](docs/R0_14_41_REJECTION_AUDIT.md). The R0.14.42 work now redirects the incoming Mob mind's native `serverAiStep()` at the original call site inside the receiving body's `LivingEntity.aiStep()`, so the physical body retains its native preparation, jump, travel, and collision order. The exchange boundary also clears stale MoveControl targets, pending jump commands, and LookControl target cooldowns while preserving resolved body velocity and orientation. A deterministic Mob-to-Mob server regression is being strengthened around these cases; it has **not yet passed** and does not validate the connected-client Player/Mob path. The controller-versus-physical-body AI-step finding is documented in [docs/R0_14_42_AI_PHYSICS_OWNERSHIP_AUDIT.md](docs/R0_14_42_AI_PHYSICS_OWNERSHIP_AUDIT.md). It identifies material gaps in the former smoke tests: the Mob/Mob test verified controller counters and mapping logs rather than receiving-body behavior; the Player/Mob server fixture used an embedded connection with injected input; and the graphical client test stopped at the title screen.

A passing compile, JAR-integrity check, Mixin load, synthetic fixture, or title-screen launch is **not** gameplay acceptance. No further user-facing JAR should be issued until a real connected-client Player/Mob test and reciprocal cross-species Mob/Mob tests pass.

## Active development target

- Minecraft **26.2**
- NeoForge **26.2.0.95**
- Java **25**
- Gradle wrapper / ModDevGradle

Only Minecraft 26.2 is in the active implementation and acceptance scope. Later versions will be considered after 26.2 is proven.

## Required work before release

1. Trace the real connected-client camera, LocalPlayer removal/visibility, packet, and entity-tracking path during Player/Mob possession.
2. Audit body-facing AI state mediation, especially target/attention state, physical collision/ground state, velocity/travel, and tick-relative state.
3. Replace mapping-only Mob/Mob checks with tests proving that each receiving physical body enacts the incoming mind's decisions, movement, facing, and actions.
4. Pass reciprocal Villager/Zombie, Chicken/Zombie, Skeleton/Zombie, and Creeper/Zombie tests, including reversal and repeated exchanges.
5. Pass player movement/look, attacks, damage, inventory, death, cancellation, and separated-body tracking with an actual connected client.
6. Add vanilla/modded and modded/modded pairs before claiming universal compatibility.

## Engineering checks

Run pure Java regressions:

```bash
sh scripts/test-core.sh
```

Build the active target:

```bash
./gradlew clean build --no-daemon
```

These commands validate engineering quality only. A build artifact remains internal until the gameplay gates above close.
