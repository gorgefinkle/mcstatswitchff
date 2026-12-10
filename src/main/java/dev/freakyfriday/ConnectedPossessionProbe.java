package dev.freakyfriday;

import java.util.List;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Opt-in CI acceptance probe that uses a real LocalPlayer connected to a real
 * dedicated server. It exercises the book interaction, self selection,
 * camera/look routing, input packets, and possession reversal. It is inert in
 * normal clients unless the explicit JVM system property is enabled.
 */
@EventBusSubscriber(modid = FreakyFriday.MODID, value = Dist.CLIENT)
public final class ConnectedPossessionProbe {
    private enum Phase {
        WAITING_FOR_WORLD,
        WAITING_FOR_BOOK_AND_TARGET,
        WAITING_FOR_FIRST_SELECTION,
        WAITING_FOR_CAMERA,
        VERIFYING_POSSESSED_ACTIONS,
        DRIVING_MOB,
        ENDING_POSSESSION,
        COMPLETE,
        FAILED
    }

    private static Phase phase = Phase.WAITING_FOR_WORLD;
    private static int ticks;
    private static int drivingTicks;
    private static LocalPlayer account;
    private static Mob possessedBody;
    private static Mob selectedTarget;
    private static int selectedTargetEntityId = -1;
    private static java.util.UUID selectedTargetUuid;
    private static Mob attackTarget;
    private static Player displacedPlayerBody;
    private static Mob npcPursuitTarget;
    private static double npcPursuitStartDistance;
    private static double displacedStartX;
    private static double displacedStartY;
    private static double displacedStartZ;
    private static double accountStartX;
    private static double accountStartY;
    private static double accountStartZ;
    private static float attackTargetHealthBefore;
    private static int actionVerificationTicks;
    private static int attackTargetWaitTicks;
    private static int readyStableTicks;
    private static boolean possessionInventorySwitched;
    private static boolean attackDamageObserved;
    private static boolean originalBookWasPresentBeforeSwap;
    private static double startBodyX;
    private static double startBodyY;
    private static double startBodyZ;
    private static float accountYawBeforeLook;
    private static float accountHeadYawBeforeLook;
    private static float bodyYawBeforeLook;
    private static float bodyHeadYawBeforeLook;
    private static boolean lookRoutingVerified;
    private static boolean npcAiEnableSent;
    private static boolean movementKeyHeld;

    private ConnectedPossessionProbe() {}

    private static boolean enabled() {
        return Boolean.getBoolean("freakyfriday.ci.connectedClientTest");
    }

    private static void log(String text) {
        System.out.println("[FreakyFriday ConnectedClientTest] " + text);
    }

    private static String nearbyMobSnapshot(Minecraft minecraft, Mob center) {
        List<Mob> nearby = minecraft.level.getEntitiesOfClass(
            Mob.class, center.getBoundingBox().inflate(8.0D), candidate -> candidate != center);
        return nearby.stream().limit(20).map(candidate ->
            candidate.getType() + "#" + candidate.getId() + "@"
                + String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f",
                    candidate.getX(), candidate.getY(), candidate.getZ()))
            .toList().toString();
    }

    private static String waitingSnapshot(Minecraft minecraft, LocalPlayer player, boolean holdingBook) {
        List<Mob> nearby = minecraft.level.getEntitiesOfClass(
            Mob.class, player.getBoundingBox().inflate(64.0D), mob -> true);
        StringBuilder mobs = new StringBuilder();
        for (Mob mob : nearby.stream()
                .filter(candidate -> candidate instanceof Zombie)
                .limit(12).toList()) {
            if (!mobs.isEmpty()) mobs.append(" | ");
            mobs.append(mob.getType()).append('@')
                .append(String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f",
                    mob.getX(), mob.getY(), mob.getZ()));
        }
        return "waitSnapshot ticks=" + ticks
            + " book=" + holdingBook
            + " mainhand=" + player.getMainHandItem()
            + " offhand=" + player.getOffhandItem()
            + " playerPos=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f",
                player.getX(), player.getY(), player.getZ())
            + " nearbyMobs=" + nearby.size() + " nearbyZombies="
            + nearby.stream().filter(candidate -> candidate instanceof Zombie).count()
            + " [" + mobs + "]";
    }

    private static void fail(Minecraft minecraft, String reason) {
        if (phase == Phase.FAILED || phase == Phase.COMPLETE) return;
        phase = Phase.FAILED;
        if (movementKeyHeld) {
            minecraft.options.keyUp.setDown(false);
            movementKeyHeld = false;
        }
        log("FAIL " + reason);
        if (minecraft.player != null && minecraft.player.connection != null
                && minecraft.getCameraEntity() != minecraft.player) {
            minecraft.player.connection.sendCommand("freakyfriday end");
        }
        minecraft.stop();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!enabled() || phase == Phase.COMPLETE || phase == Phase.FAILED) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null
                || minecraft.player.connection == null || minecraft.gameMode == null) {
            phase = Phase.WAITING_FOR_WORLD;
            return;
        }
        ticks++;

        try {
            switch (phase) {
                case WAITING_FOR_WORLD -> {
                    account = minecraft.player;
                    phase = Phase.WAITING_FOR_BOOK_AND_TARGET;
                    ticks = 0;
                    log("Connected to server as " + account.getGameProfile().name()
                        + "; waiting for the server-provisioned book and test Zombie.");
                }
                case WAITING_FOR_BOOK_AND_TARGET -> {
                    if (minecraft.player != account) {
                        account = minecraft.player;
                        ticks = 0;
                    }
                    if (ticks > 600) {
                        boolean holdingBook = account.getMainHandItem().is(FreakyFriday.BOOK.get())
                            || account.getOffhandItem().is(FreakyFriday.BOOK.get());
                        fail(minecraft, "Timed out waiting for the book and test Mob. "
                            + waitingSnapshot(minecraft, account, holdingBook));
                        return;
                    }
                    boolean holdingBook = account.getMainHandItem().is(FreakyFriday.BOOK.get())
                        || account.getOffhandItem().is(FreakyFriday.BOOK.get());
                    // The client can receive the login, inventory replacement,
                    // and entity-tracking packets on adjacent ticks. Keep the
                    // wait visible so a failed fixture reports which side is
                    // not synchronized instead of timing out without context.
                    if (ticks % 100 == 0) log(waitingSnapshot(minecraft, account, holdingBook));
                    if (!holdingBook) {
                        readyStableTicks = 0;
                        return;
                    }
                    originalBookWasPresentBeforeSwap = true;
                    // Do not send interaction while the initial login/chunk
                    // tracking stream is still arriving. ServerGamePacketListener
                    // may still reject entity actions until hasClientLoaded is
                    // true; require a stable book and target window first.
                    List<Mob> candidates = minecraft.level.getEntitiesOfClass(
                        Mob.class, account.getBoundingBox().inflate(4.0D),
                        mob -> mob instanceof Zombie && account.distanceToSqr(mob) <= 9.0D);
                    if (candidates.isEmpty()) {
                        readyStableTicks = 0;
                        return;
                    }
                    readyStableTicks++;
                    if (readyStableTicks < 60) {
                        if (readyStableTicks % 20 == 0)
                            log("Client fixture stable for " + readyStableTicks
                                + "/60 ticks before sending the first book interaction.");
                        return;
                    }
                    Mob target = candidates.stream()
                        .min(Comparator.comparingDouble(account::distanceToSqr))
                        .orElseThrow();
                    selectedTarget = target;
                    selectedTargetEntityId = target.getId();
                    selectedTargetUuid = target.getUUID();
                    accountYawBeforeLook = account.getYRot();
                    var interaction = minecraft.gameMode.interact(
                        account, target, new EntityHitResult(target, target.position()),
                        InteractionHand.MAIN_HAND);
                    log("Sent actual EntityInteract packet to nearest in-range test Zombie "
                        + target.getUUID() + "; playerPos=" + account.position()
                        + "; targetPos=" + target.position()
                        + "; distanceSqr=" + account.distanceToSqr(target)
                        + "; result=" + interaction);
                    phase = Phase.WAITING_FOR_FIRST_SELECTION;
                    ticks = 0;
                }
                case WAITING_FOR_FIRST_SELECTION -> {
                    // Commands and interactions share the ordered connection.
                    // The self selection is sent only after the first right-click
                    // has had a full second to be processed by the loaded server.
                    if (ticks == 20) {
                        account.connection.sendCommand("freakyfriday self");
                        phase = Phase.WAITING_FOR_CAMERA;
                        ticks = 0;
                        log("Sent the ordinary self-selection command after the first book click.");
                    }
                }
                case WAITING_FOR_CAMERA -> {
                    Entity camera = minecraft.getCameraEntity();
                    if (ticks % 20 == 0) {
                        Entity trackedSelected = selectedTargetEntityId < 0
                            ? null : minecraft.level.getEntity(selectedTargetEntityId);
                        log("cameraWait ticks=" + ticks
                            + " camera=" + (camera == null ? "null"
                                : camera.getType() + "#" + camera.getId() + "/" + camera.getUUID())
                            + " selectedTarget=" + selectedTargetEntityId + "/" + selectedTargetUuid
                            + " selectedStillTracked=" + (trackedSelected != null)
                            + " trackedEntity=" + (trackedSelected == null ? "null"
                                : trackedSelected.getType() + "#" + trackedSelected.getId()
                                    + "/" + trackedSelected.getUUID())
                            + " cameraIsSelected=" + (camera == selectedTarget)
                            + " accountLevelEntity=" + (minecraft.level.getEntity(account.getId()) == account));
                    }
                    if (camera instanceof Mob mob && camera != account) {
                        if (possessedBody == null) {
                            possessedBody = mob;
                        startBodyX = mob.getX();
                        startBodyY = mob.getY();
                        startBodyZ = mob.getZ();
                        // Capture both independent rotation channels only
                        // after the camera has changed. Mouse-look must rotate
                        // the possessed Mob without rotating the off-camera
                        // authenticated LocalPlayer or its head/body.
                        accountYawBeforeLook = account.getYRot();
                        accountHeadYawBeforeLook = account.getYHeadRot();
                        bodyYawBeforeLook = mob.getYRot();
                        bodyHeadYawBeforeLook = mob.getYHeadRot();

                        boolean accountStillInClientLevel =
                            minecraft.level.getEntity(account.getId()) == account;
                        if (!dev.freakyfriday.mind.ClientPossessionLookRouter
                                .shouldHideLocalPlayerBody(account)) {
                            fail(minecraft, "Off-camera LocalPlayer render suppression predicate did not activate.");
                            return;
                        }

                        // Invoke the actual renderer method. The Mixin must
                        // intercept this exact path and return false before
                        // touching the null Frustum argument.
                        boolean accountActuallyRenders =
                            minecraft.getEntityRenderDispatcher().shouldRender(
                                account, null, mob.getX(), mob.getY(), mob.getZ());
                        if (accountActuallyRenders) {
                            fail(minecraft, "EntityRenderDispatcher still renders the authenticated LocalPlayer beside the possessed Mob.");
                            return;
                        }

                        // The displaced Player mind must appear as one distinct
                        // surrogate entity. Exclude the account endpoint from
                        // this query, because it is deliberately not a body.
                        List<Player> surrogateBodies = minecraft.level.getEntitiesOfClass(
                            Player.class, mob.getBoundingBox().inflate(8.0D),
                            candidate -> candidate != account);
                        if (surrogateBodies.size() != 1) {
                            fail(minecraft, "Expected exactly one player-shaped surrogate body beside the Mob camera; found "
                                + surrogateBodies.size() + " (LocalPlayerInLevel=" + accountStillInClientLevel + ").");
                            return;
                        }
                        Player surrogateBody = surrogateBodies.get(0);
                        displacedPlayerBody = surrogateBody;
                        displacedStartX = surrogateBody.getX();
                        displacedStartY = surrogateBody.getY();
                        displacedStartZ = surrogateBody.getZ();
                        List<Mob> villagerTargets = minecraft.level.getEntitiesOfClass(
                            Mob.class, surrogateBody.getBoundingBox().inflate(16.0D),
                            candidate -> candidate instanceof net.minecraft.world.entity.npc.villager.Villager
                                && candidate.isAlive());
                        npcPursuitTarget = villagerTargets.stream()
                            .min(Comparator.comparingDouble(surrogateBody::distanceToSqr))
                            .orElse(null);
                        if (npcPursuitTarget == null) {
                            fail(minecraft, "Connected-client fixture could not resolve its nearby Villager pursuit target.");
                            return;
                        }
                        npcPursuitStartDistance = surrogateBody.distanceTo(npcPursuitTarget);
                        accountStartX = account.getX();
                        accountStartY = account.getY();
                        accountStartZ = account.getZ();
                        if (surrogateBody.getUUID().equals(account.getUUID())
                                || surrogateBody.getId() == account.getId()) {
                            fail(minecraft, "Surrogate body reused the authenticated LocalPlayer UUID/entity ID.");
                            return;
                        }
                        log("Physical-player representation check: localEntityInClientLevel="
                            + accountStillInClientLevel + "; actualAccountRender=" + accountActuallyRenders
                            + "; renderHookIntercepted=true"
                            + "; surrogateCount=" + surrogateBodies.size()
                            + "; distinctSurrogateUUID=true; distinctSurrogateEntityId=true.");

                        // Call the exact LocalPlayer.turn path used by mouse
                        // input. ClientEntityTurnCameraMixin must redirect it
                        // to the camera Mob without changing any rotation channel
                        // on the off-camera account.
                        account.turn(18.0D, 0.0D);
                        float accountYawAfterLook = account.getYRot();
                        float accountHeadYawAfterLook = account.getYHeadRot();
                        float bodyYawAfterLook = mob.getYRot();
                        if (Math.abs(accountYawAfterLook - accountYawBeforeLook) > 0.01F
                                || Math.abs(accountHeadYawAfterLook - accountHeadYawBeforeLook) > 0.01F) {
                            fail(minecraft, "Mouse-look routing changed the off-camera LocalPlayer yaw/head/body rotation.");
                            return;
                        }
                        if (Math.abs(bodyYawAfterLook - bodyYawBeforeLook) < 0.1F) {
                            fail(minecraft, "Mouse-look routing did not rotate the possessed Mob camera.");
                            return;
                        }
                        }

                        if (mob != possessedBody) {
                            fail(minecraft, "Camera changed away from the verified possessed Mob before action testing.");
                            return;
                        }
                        List<Mob> attackTargets = minecraft.level.getEntitiesOfClass(
                            Mob.class, mob.getBoundingBox().inflate(5.0D),
                            candidate -> candidate != mob
                                && candidate instanceof net.minecraft.world.entity.animal.cow.Cow
                                && Math.abs(candidate.getX() - 2.5D) < 0.75D
                                && Math.abs(candidate.getZ() - 1.5D) < 0.75D);
                        if (attackTargets.isEmpty()) {
                            attackTargetWaitTicks++;
                            if (attackTargetWaitTicks == 1 || attackTargetWaitTicks % 10 == 0) {
                                log("Waiting for synchronized Cow attack target: ticks=" + attackTargetWaitTicks
                                    + " camera=" + mob.getX() + "," + mob.getY() + "," + mob.getZ()
                                    + " nearbyMobs=" + nearbyMobSnapshot(minecraft, mob));
                            }
                            if (attackTargetWaitTicks > 40) {
                                fail(minecraft, "Connected test could not find its synchronized Cow attack target "
                                    + "after 40 client ticks; nearbyMobs=" + nearbyMobSnapshot(minecraft, mob));
                            }
                            return;
                        }
                        attackTarget = attackTargets.get(0);
                        attackTargetHealthBefore = attackTarget.getHealth();
                        if (!originalBookWasPresentBeforeSwap) {
                            fail(minecraft, "Original Player inventory was not verified before the exchange.");
                            return;
                        }

                        // Send one ordinary client attack packet while the
                        // LocalPlayer camera is the Zombie. Server-side
                        // handleAttack must apply the attack as the physical
                        // Zombie body, not as the off-world account shell.
                        minecraft.gameMode.attack(account, attackTarget);
                        possessionInventorySwitched = false;
                        attackDamageObserved = false;
                        actionVerificationTicks = 0;
                        phase = Phase.VERIFYING_POSSESSED_ACTIONS;
                        ticks = 0;
                        log("Camera changed to Zombie " + mob.getUUID()
                            + "; LocalPlayer yaw stayed isolated; testing Mob inventory projection and routed attack.");
                    } else if (ticks > 160) {
                        fail(minecraft, "Server never changed the actual client camera to the selected Mob.");
                    }
                }
                case VERIFYING_POSSESSED_ACTIONS -> {
                    actionVerificationTicks++;
                    if (minecraft.getCameraEntity() != possessedBody) {
                        fail(minecraft, "Camera stopped following the Zombie while verifying body actions.");
                        return;
                    }

                    boolean bookVisibleInAccountInventory =
                        account.getMainHandItem().is(FreakyFriday.BOOK.get())
                            || account.getOffhandItem().is(FreakyFriday.BOOK.get());
                    if (!bookVisibleInAccountInventory) possessionInventorySwitched = true;

                    if (attackTarget == null || attackTarget.isRemoved()) {
                        fail(minecraft, "Cow attack target disappeared before its health update.");
                        return;
                    }
                    if (attackTarget.getHealth() < attackTargetHealthBefore - 0.01F)
                        attackDamageObserved = true;

                    // Wait for the server's head/body rotation updates as well
                    // as the immediate camera yaw change. The displaced NPC AI
                    // remains disabled until this check completes, so its own
                    // look behavior cannot mask a failed player-look route.
                    if (!lookRoutingVerified && actionVerificationTicks >= 5) {
                        float accountYawNow = account.getYRot();
                        float accountHeadYawNow = account.getYHeadRot();
                        float mobHeadYawNow = possessedBody.getYHeadRot();
                        if (Math.abs(accountYawNow - accountYawBeforeLook) > 0.01F
                                || Math.abs(accountHeadYawNow - accountHeadYawBeforeLook) > 0.01F) {
                            fail(minecraft, "Server/client look synchronization rotated the off-camera account head/body.");
                            return;
                        }
                        if (Math.abs(mobHeadYawNow - bodyHeadYawBeforeLook) > 0.1F) {
                            lookRoutingVerified = true;
                            log("PASS look routing: Mob yaw/head rotated; account yaw/head remained isolated. "
                                + "mob=" + possessedBody.getYRot() + "/" + mobHeadYawNow
                                + " account=" + accountYawNow + "/" + accountHeadYawNow);
                        }
                    }
                    if (lookRoutingVerified && !npcAiEnableSent) {
                        // Enable the displaced NPC mind only after look routing
                        // is verified, so its own look controller cannot create
                        // a false positive for the player's camera input.
                        account.connection.sendCommand(
                            "data merge entity @e[tag=ff_player_test,limit=1] {NoAI:0b}");
                        npcAiEnableSent = true;
                    }

                    if (possessionInventorySwitched && attackDamageObserved
                            && lookRoutingVerified && npcAiEnableSent) {
                        minecraft.options.keyUp.setDown(true);
                        movementKeyHeld = true;
                        drivingTicks = 0;
                        phase = Phase.DRIVING_MOB;
                        ticks = 0;
                        log("PASS possessed-body action checks: account inventory now mirrors the Mob's empty body inventory; "
                            + "Cow health changed from " + attackTargetHealthBefore + " to "
                            + attackTarget.getHealth() + " after the routed Zombie-body attack.");
                    } else if (actionVerificationTicks > 40) {
                        fail(minecraft, "Possessed body actions did not complete: inventorySwitched="
                            + possessionInventorySwitched + " attackDamageObserved=" + attackDamageObserved
                            + " lookRoutingVerified=" + lookRoutingVerified
                            + " npcAiEnableSent=" + npcAiEnableSent
                            + " targetHealth=" + (attackTarget == null ? "missing" : attackTarget.getHealth())
                            + " targetHealthBefore=" + attackTargetHealthBefore
                            + " bookStillVisible=" + bookVisibleInAccountInventory
                            + " accountIsMinecraftPlayer=" + (account == minecraft.player)
                            + " accountMainHand=" + account.getMainHandItem()
                            + " accountOffHand=" + account.getOffhandItem()
                            + " accountSlot0=" + account.getInventory().getItem(0)
                            + " minecraftMainHand=" + minecraft.player.getMainHandItem()
                            + " minecraftOffHand=" + minecraft.player.getOffhandItem()
                            + " minecraftSlot0=" + minecraft.player.getInventory().getItem(0)
                            + " mobMainHand=" + possessedBody.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND)
                            + " mobOffHand=" + possessedBody.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND)
                            + " mobYawHead=" + possessedBody.getYRot() + "/"
                                + possessedBody.getYHeadRot()
                            + " accountYawHead=" + account.getYRot() + "/"
                                + account.getYHeadRot());
                    }
                }
                case DRIVING_MOB -> {
                    drivingTicks++;
                    if (drivingTicks == 300) {
                        minecraft.options.keyUp.setDown(false);
                        movementKeyHeld = false;
                        log("Released forward input after 300 connected-client ticks; verifying separated-body tracking.");
                    }
                    if (drivingTicks >= 420) {
                        double dx = possessedBody.getX() - startBodyX;
                        double dy = possessedBody.getY() - startBodyY;
                        double dz = possessedBody.getZ() - startBodyZ;
                        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (displacedPlayerBody == null) {
                            fail(minecraft, "The displaced Player surrogate reference was lost during possession.");
                            return;
                        }
                        double bodySeparation = possessedBody.distanceTo(displacedPlayerBody);
                        if (bodySeparation <= 128.0D) {
                            fail(minecraft, "The two physical bodies never separated beyond the 128-block view-distance gate; "
                                + "separation=" + bodySeparation + "; Mob displacement=" + distance);
                            return;
                        }
                        if (minecraft.level.getEntity(displacedPlayerBody.getId()) != displacedPlayerBody
                                || displacedPlayerBody.isRemoved() || !displacedPlayerBody.isAlive()) {
                            fail(minecraft, "The remote Player surrogate stopped being tracked after the camera Mob moved beyond view distance; "
                                + "separation=" + bodySeparation + "; surrogateId=" + displacedPlayerBody.getId()
                                + "; clientLevelEntity=" + minecraft.level.getEntity(displacedPlayerBody.getId()));
                            return;
                        }
                        log("PASS separated-body client tracking: surrogate remained present and alive at "
                            + displacedPlayerBody.position() + " while camera Mob was " + bodySeparation
                            + " blocks away (beyond 128-block view-distance gate).");
                        if (distance < 0.25D) {
                            fail(minecraft, "Real client input did not move the possessed Mob body; displacement="
                                + distance + " from " + startBodyX + "," + startBodyY + "," + startBodyZ
                                + " to " + possessedBody.getX() + "," + possessedBody.getY() + "," + possessedBody.getZ());
                            return;
                        }
                        double displacedDx = displacedPlayerBody.getX() - displacedStartX;
                        double displacedDy = displacedPlayerBody.getY() - displacedStartY;
                        double displacedDz = displacedPlayerBody.getZ() - displacedStartZ;
                        double displacedDistance = Math.sqrt(
                            displacedDx * displacedDx + displacedDy * displacedDy + displacedDz * displacedDz);
                        if (displacedDistance < 0.25D) {
                            fail(minecraft, "NPC mind did not move the displaced Player surrogate toward the Villager target; "
                                + "displacement=" + displacedDistance + " from "
                                + displacedStartX + "," + displacedStartY + "," + displacedStartZ + " to "
                                + displacedPlayerBody.getX() + "," + displacedPlayerBody.getY() + ","
                                + displacedPlayerBody.getZ());
                            return;
                        }
                        if (npcPursuitTarget == null || !npcPursuitTarget.isAlive()) {
                            fail(minecraft, "The native NPC pursuit target disappeared during the connected-client run.");
                            return;
                        }
                        double npcPursuitEndDistance = displacedPlayerBody.distanceTo(npcPursuitTarget);
                        double npcPursuitProgress = npcPursuitStartDistance - npcPursuitEndDistance;
                        if (npcPursuitProgress < 0.25D) {
                            fail(minecraft, "NPC mind moved the surrogate without closing distance to its Villager target; "
                                + "startDistance=" + npcPursuitStartDistance
                                + " endDistance=" + npcPursuitEndDistance
                                + " progress=" + npcPursuitProgress
                                + " target=" + npcPursuitTarget.getUUID()
                                + " surrogate=" + displacedPlayerBody.position());
                            return;
                        }
                        double accountDx = account.getX() - accountStartX;
                        double accountDy = account.getY() - accountStartY;
                        double accountDz = account.getZ() - accountStartZ;
                        double accountDistance = Math.sqrt(
                            accountDx * accountDx + accountDy * accountDy + accountDz * accountDz);
                        if (accountDistance > 0.10D) {
                            fail(minecraft, "Authenticated LocalPlayer account moved while input was driving the Mob body; "
                                + "accountDisplacement=" + accountDistance);
                            return;
                        }
                        log("Independent body-motion check: player-driven Mob displacement=" + distance
                            + "; NPC-driven displaced-Player surrogate displacement=" + displacedDistance
                            + "; NPC pursuit target progress=" + npcPursuitProgress
                            + "; authenticated LocalPlayer displacement=" + accountDistance + ".");
                        if (minecraft.getCameraEntity() != possessedBody) {
                            fail(minecraft, "Camera stopped following the possessed Mob during movement.");
                            return;
                        }
                        account.connection.sendCommand("freakyfriday cancel");
                        phase = Phase.ENDING_POSSESSION;
                        ticks = 0;
                        log("PASS controlled Mob displaced by " + distance
                            + "; requesting the ordinary book-session cancel path to restore the account.");
                    }
                }
                case ENDING_POSSESSION -> {
                    if (minecraft.getCameraEntity() == minecraft.player) {
                        if (minecraft.player == null || minecraft.player.isRemoved()) {
                            fail(minecraft, "Account LocalPlayer was not restored as the active camera entity.");
                            return;
                        }
                        boolean originalBookRestored =
                            account.getMainHandItem().is(FreakyFriday.BOOK.get())
                                || account.getOffhandItem().is(FreakyFriday.BOOK.get());
                        if (!originalBookRestored) {
                            if (ticks > 20)
                                fail(minecraft, "Original Player book/inventory was not restored after possession reversal.");
                            return;
                        }
                        phase = Phase.COMPLETE;
                        log("PASS real connected-client Player<->Mob test: camera and original Player book/inventory restored; "
                            + "book click/self selection, Mob mouse-look routing, routed attack/damage, Mob inventory projection, "
                            + "forward input, server movement, and end/reversal all completed. bodyDisplacement="
                            + Math.sqrt(Math.pow(possessedBody.getX() - startBodyX, 2)
                                + Math.pow(possessedBody.getY() - startBodyY, 2)
                                + Math.pow(possessedBody.getZ() - startBodyZ, 2)));
                        minecraft.stop();
                    } else if (ticks > 160) {
                        fail(minecraft, "Possession end did not restore the account camera.");
                    }
                }
                default -> { }
            }
        } catch (Throwable failure) {
            fail(minecraft, "Exception in connected-client probe: " + failure);
        }
    }
}
