# NPC ↔ Player Mind Exchange — Minecraft 26.2

The borrowed-ServerPlayer/camera-only prototype in 0.13.x is retired. The active design is now **R0.14 independent surrogate-body possession**.

See [R0_14_SURROGATE_BODY_REWRITE.md](R0_14_SURROGATE_BODY_REWRITE.md) for the transaction, inventory ownership, packet handling and acceptance checklist.

The non-negotiable physical model is:

- The original authenticated ServerPlayer remains the account/connection endpoint and PlayerList entry, but its entity is removed from ServerLevel during possession. `ServerGamePacketListenerImpl.tickPlayer` redirects its `doTick` call to the independent surrogate.
- A new independent vanilla ServerPlayer surrogate with a **different UUID and entity ID** is spawned as the physical Player body controlled by the displaced NPC mind.
- The selected Mob is the physical body controlled by player input.
- The Mob camera is a view choice only; it does not teleport, move or stand in for either physical body.
- Combat, health, movement, facing and inventory belong to the body being controlled.
- Reversal copies the surrogate's current Player state back to the original account object, removes the surrogate, reinserts the account and restores the camera.

R0.14 source implementation is not considered accepted until a Minecraft 26.2 build and server smoke pass, followed by real-client tests of camera/look, attacks/damage, Mob-specific inventory, long-distance entity tracking, reciprocal Zombie ↔ Chicken movement/facing and lifecycle recovery.