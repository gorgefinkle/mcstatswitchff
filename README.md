# Freaky Friday — Whole Mind Swap

**Gameplay direction:** one book, two living bodies, exchange their complete minds/controllers.

- **Mob ↔ Mob:** exchange minds while physical bodies remain unchanged.
- **Player ↔ Player:** each authenticated user controls the other's physical avatar; account identity remains attached to the account.
- **Player ↔ Mob:** the player controls the Mob body while the displaced Mob mind controls the vacated Player body.
- Reverse the exchange to restore the original assignments.

The binding product requirements are in [docs/UNIVERSAL_MIND_EXCHANGE_ARCHITECTURE.md](docs/UNIVERSAL_MIND_EXCHANGE_ARCHITECTURE.md). The AI-runtime investigation is in [docs/DYNAMIC_AI_CAPTURE_STUDY.md](docs/DYNAMIC_AI_CAPTURE_STUDY.md). The Player/Mob identity design is in [docs/NPC_PLAYER_SWAP_26_2_DESIGN.md](docs/NPC_PLAYER_SWAP_26_2_DESIGN.md).

## Current engineering status — TESTABLE ALPHA, NOT RELEASE-CERTIFIED

**R0.14.42-alpha is now testable on Minecraft 26.2.** The complete CI acceptance run passed on December 6, 2026:
- Commit: `d4bfdfbb9a8b480e528ce5fa070e7dfe069dfee6`
- Workflow run: [#47589839345](https://github.com/gorgefinkle/mcstatswitchff/actions/runs/47589839345)
- Tested artifact: `freakyfriday-mc26.2-neoforge-0.14.42-alpha.jar`
- SHA-256: `baee2873dd3e1aee1b840eacf31be696b01234b5dc79a99bd88d8f84ed4d9eba`

The passing acceptance run included a **real connected NeoForge 26.2 client**:
- Book selection entered Player↔Zombie possession; the client camera switched to the Zombie, including deferred resolution when the camera packet arrived before the entity.
- The local account renderer was suppressed and exactly one distinct surrogate Player representation remained.
- Mouse-look affected the Mob without rotating the account; Mob inventory projection and a routed attack/damage event passed.
- Real client input moved the possessed Mob 27.39 blocks. The displaced Zombie mind independently moved its Player surrogate 2.24 blocks toward its Villager target, while the authenticated LocalPlayer position stayed fixed. Reversal restored the account camera and original book/inventory.
- Dedicated-server receiving-body tests passed reciprocal Villager/Zombie, Chicken/Zombie, Skeleton/Zombie, and Creeper/Zombie exchanges with reversal. The Villager's native WORK Brain moved its assigned Zombie body toward its job target; no upward impulse was reported.
- Build, exact 26.2 bytecode audit, pure-Java regressions, artifact integrity, and SHA-256 verification passed.

**This is a testable alpha, not a claim of universal compatibility or a production release.** The connected graphical-client acceptance currently covers Player↔Zombie. The other listed species pairs are dedicated-server harness tests, not separate live-client sessions. Bat flight passed only in the embedded server fixture, not a connected-client test. Player↔Player, broad vanilla species coverage, modded entities/pairs, and lifecycle edge cases such as unload/reload still need dedicated acceptance.

The earlier R0.14.41 rejection remains documented in [docs/R0_14_41_REJECTION_AUDIT.md](docs/R0_14_41_REJECTION_AUDIT.md). Do not use R0.14.41; use only the SHA-verified R0.14.42-alpha artifact above for this test cycle.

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
