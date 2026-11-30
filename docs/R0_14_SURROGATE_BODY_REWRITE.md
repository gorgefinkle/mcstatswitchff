# R0.14 — Independent Surrogate Player Body

**Version:** 0.14.0-alpha  
**Target:** Minecraft 26.2 / NeoForge 26.2 / Java 25  
**Status:** architecture rewrite implemented in source; build and runtime acceptance are pending. This is not yet a gameplay-test release.

## Why 0.13.x was retired

The 0.13.x implementation left the authenticated ServerPlayer in the world, assigned an NPC controller to it, redirected input and actions to a nearby Mob, then changed the camera. The account entity was still the physical body. This is why camera wobble, arm animation on the old body, attacks failing to damage the apparent target, and inventory leakage could coexist with passing controller-map tests.

That implementation is not the foundation for R0.14.

## Required identity split

There are now three separately owned concepts:

1. **Authenticated account endpoint** — the original ServerPlayer. It remains registered in PlayerList, owns the authenticated packet listener, profile, permissions and account identity. During possession, its entity is removed from ServerLevel; it is not either physical body.
2. **Player-controlled Mob body** — the selected Mob. Client movement/look/actions are dispatched to this entity and its species physics and equipment remain on it.
3. **Surrogate Player body** — a newly constructed independent vanilla ServerPlayer surrogate, with a new UUID and entity ID. It is added to ServerLevel as a distinct, targetable physical entity. The displaced NPC mind drives it through the existing native controller/body bridge.

The surrogate shares the connection's outbound transport for entity/chunk replication, but ServerGamePacketListenerImpl.player remains the authenticated account endpoint. The account object is not moved to the Mob and does not masquerade as a second physical body.

`ServerGamePacketListenerImpl.tickPlayer` normally invokes `ServerPlayer.doTick` as the second half of the connected player's tick. The mod redirects only that invocation to the surrogate while leaving the connection-side position bracket attached to the off-world account. This is required because `Player.tick` and `LivingEntity` physics run from `doTick`, not from the ordinary world tick.

## Transaction

On the logical server thread:

1. Validate the account, target Mob, level and active connection.
2. Construct the surrogate with a fresh UUID and entity ID. Copy the account's physical Player state and former inventory to it.
3. Register the surrogate and Mob as physical bodies in the mind/body ledger. The account shell is deliberately excluded from that ledger.
4. Remove the original account entity from ServerLevel.
5. Add the independent surrogate Player entity.
6. Start the player-input bridge for the account-to-Mob direction.
7. Project the Mob's body-owned inventory into the authenticated account's inventory menu.
8. Set the account camera to the Mob without teleporting either physical body.
9. Assert that the account is absent from the world, the surrogate is a distinct entity with a different UUID/entity ID, the account remains the PlayerList/connection endpoint, and the camera is the selected Mob.

Any setup failure rolls the map and entity changes back. Cancellation reverses the physical state: copy the surrogate's current Player state back to the original account object, remove the surrogate, reinsert the account, restore controller/body ownership, and return the camera.

Logout/respawn hooks reverse the exchange before vanilla PlayerList lifecycle processing.

## Inventory ownership

The surrogate Player entity receives the former Player body's inventory through the ordinary Player state copy. This inventory remains on the surrogate while the NPC mind inhabits it.

The selected Mob owns its own equipment plus a universal 36-slot virtual storage inventory (BodyInventoryRegistry) keyed by Mob UUID. The authenticated account's vanilla inventory menu is only a client-facing projection of that Mob inventory while possession is active. Container clicks, item-use and Mob ticks synchronize that view to the Mob's storage/equipment. The surrogate's own default container broadcast is suppressed so its retained former-player inventory cannot overwrite the account's Mob-facing menu. Reversal restores the original Player inventory from the surrogate.

The virtual Mob storage is currently in-memory only; persistence across server restart is not implemented. This must be solved before treating inventory as production-safe.

## Movement, look and combat

- Account packet handlers capture digital input and validated look rotation; client-supplied coordinates are not used as a movement authority. The connection's second-phase `doTick` is explicitly routed to the surrogate, not the account endpoint.
- Player input drives the Mob body using its physical controls and capabilities.
- The displaced NPC controller runs its native tick against the surrogate Player body; Player physics resolves surrogate movement.
- Attacks are performed by the actual Mob body, with range/line-of-sight checks based on its position. Swing animation is issued on that Mob body.
- Other entities can resolve the surrogate using its own entity ID and UUID.
- A generic post-tick heading correction aligns NPC-controlled Mob bodies with their resolved horizontal movement. No species allowlist or per-pair facing rule is used.

## Tracking limitation

The account connection has one active chunk-view center. R0.14 recenters that view around the controlled Mob while the surrogate stays at the old Player body's physical location. This does not yet prove dual-location chunk/entity tracking when the bodies move beyond one another's view distance. The surrogate remains a server-side entity, but may not be streamed to the client at long distances. A second tracking bubble/entity visibility path is still an acceptance blocker.

## Acceptance gates

Do not call R0.14 test-ready until the 26.2 build and live fixtures pass all of these:

- Original account entity is absent from ServerLevel; surrogate is a distinct object with a different UUID/entity ID; PlayerList and connection listener still point to the account.
- Reversal removes the surrogate and restores the original account object to ServerLevel and the original Player inventory.
- Camera/mouse look is stable without oscillation or perspective snapping.
- Player input moves the Mob body; the NPC mind independently moves the surrogate Player body.
- A player-controlled Mob can damage the surrogate at its physical location; the Mob itself receives the swing animation. The displaced NPC mind cannot self-attack its surrogate body.
- The inventory screen portrait shows the Mob. Hotbar, equipment, container clicks, item-use, drop and reversal operate on the correct body's items.
- Zombie ↔ Chicken exchanges in both directions move toward their AI's selected goal and the physical body faces its actual travel direction.
- Both bodies remain targetable and tracked after they are separated beyond normal view distance.
- Death, removal, chunk unload, dimension changes, disconnect, respawn and repeated cancellation do not orphan entities or stale connections.

The automated graphical-client smoke verifies that the client Mixins load. The dedicated-server fixture also exercises the surrogate's second-phase `doTick`, but neither test is a manual client session. They cannot certify mouse look, inventory use, distant tracking or combat in a real client.