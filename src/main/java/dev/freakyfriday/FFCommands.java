package dev.freakyfriday;

import dev.freakyfriday.mind.MindHostRegistry;
import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.MindBodyBindings;
import dev.freakyfriday.mind.MindSwapSessions;
import dev.freakyfriday.mind.DebugPlayerPossession;
import dev.freakyfriday.mind.PlayerPossessionState;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** User commands plus explicitly operator-only native AI dispatch diagnostics. */
public final class FFCommands {
    private FFCommands() {}

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            MindSwapSessions.clearOnLogout(player.getUUID());
    }

    private static List<Mob> nearbyMobs(net.minecraft.commands.CommandSourceStack source) {
        return java.util.stream.StreamSupport.stream(
                source.getServer().getAllLevels().spliterator(), false)
            .flatMap(level -> java.util.stream.StreamSupport.stream(
                level.getAllEntities().spliterator(), false))
            .filter(Mob.class::isInstance)
            .map(Mob.class::cast)
            .sorted(Comparator.comparingDouble((Mob mob) -> mob.getX()).thenComparingDouble(mob -> mob.getZ()))
            .toList();
    }

    /**
     * Compact paired status used for atomic counter sampling. Keep this payload
     * deliberately small so one RCON response can describe both bodies without
     * truncation; verbose traces remain available through debug-ai-test-status.
     */
    private static String aiTestPairStatus(Mob mob) {
        var velocity = mob.getDeltaMovement();
        String brainWalkTarget = "n/a";
        String brainWalkTargetBlock = "n/a";
        String brainActiveActivities = "n/a";
        String brainMoveTargetSinkCooldowns = "n/a";
        if (mob instanceof Villager villager) {
            var brain = villager.getBrain();
            var walkTarget = brain.getMemory(MemoryModuleType.WALK_TARGET);
            brainWalkTarget = walkTarget.map(Object::toString).orElse("empty");
            brainWalkTargetBlock = walkTarget
                .map(target -> target.getTarget().currentBlockPosition().toString().replace(" ", ""))
                .orElse("empty");
            brainActiveActivities = brain.getActiveActivities().toString().replace(" ", "");
            brainMoveTargetSinkCooldowns = MindHostRegistry.debugBrainMoveToTargetSinkCooldowns(mob);
        }
        UUID assignedBodyId = MindBodyBindings.bodyForController(mob.getUUID());
        Entity assignedBodyEntity = assignedBodyId == null
            ? null : ((ServerLevel) mob.level()).getEntity(assignedBodyId);
        Mob assignedBody = assignedBodyEntity instanceof Mob bodyMob ? bodyMob : null;
        boolean brainNearestHostileIsAssignedBody = mob instanceof Villager villager
            && assignedBody != null
            && villager.getBrain().getMemory(MemoryModuleType.NEAREST_HOSTILE).orElse(null) == assignedBody;
        String assignedNavigation = assignedBody == null
            ? "missing" : "progress=" + assignedBody.getNavigation().isInProgress()
                + ",moveWanted=" + assignedBody.getMoveControl().hasWanted()
                + ",pos=" + String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f",
                    assignedBody.getX(), assignedBody.getY(), assignedBody.getZ())
                + ",yaw=" + assignedBody.getYRot();
        double assignedBodyX = assignedBody == null ? -1.0D : assignedBody.getX();
        double assignedBodyY = assignedBody == null ? -1.0D : assignedBody.getY();
        double assignedBodyZ = assignedBody == null ? -1.0D : assignedBody.getZ();
        float assignedBodyYaw = assignedBody == null ? -1.0F : assignedBody.getYRot();
        // Read the target from the original native controller, but measure
        // distance from the physical body currently assigned to that mind.
        LivingEntity nativeTarget = mob.getTarget();
        String nativeTargetUuid = nativeTarget == null ? "none" : nativeTarget.getUUID().toString();
        String nativeTargetType = nativeTarget == null ? "none" : nativeTarget.getClass().getSimpleName();
        double dx = assignedBody == null || nativeTarget == null ? 0.0D : assignedBody.getX() - nativeTarget.getX();
        double dy = assignedBody == null || nativeTarget == null ? 0.0D : assignedBody.getY() - nativeTarget.getY();
        double dz = assignedBody == null || nativeTarget == null ? 0.0D : assignedBody.getZ() - nativeTarget.getZ();
        double assignedTargetDistance = assignedBody == null || nativeTarget == null
            ? -1.0D : Math.sqrt(dx * dx + dy * dy + dz * dz);
        double nativeTargetX = nativeTarget == null ? -1.0D : nativeTarget.getX();
        double nativeTargetY = nativeTarget == null ? -1.0D : nativeTarget.getY();
        double nativeTargetZ = nativeTarget == null ? -1.0D : nativeTarget.getZ();
        float nativeTargetHealth = nativeTarget == null ? -1.0F : nativeTarget.getHealth();
        return "DEBUG aiTest uuid=" + mob.getUUID()
            + " type=" + mob.getType()
            + " entityTicks=" + mob.tickCount
            + " worldTick=" + mob.level().getGameTime()
            + " x=" + mob.getX() + " y=" + mob.getY() + " z=" + mob.getZ()
            + " yaw=" + mob.getYRot() + " headYaw=" + mob.getYHeadRot()
            + " bodyYaw=" + mob.yBodyRot
            + " vx=" + velocity.x + " vy=" + velocity.y + " vz=" + velocity.z
            + " noGravity=" + mob.isNoGravity()
            + " onGround=" + mob.onGround()
            + " horizontalCollision=" + mob.horizontalCollision
            + " verticalCollision=" + mob.verticalCollision
            + " moveWanted=" + mob.getMoveControl().hasWanted()
            + " jumping=" + mob.isJumping()
            + " lookTarget=" + mob.getLookControl().isLookingAtTarget()
            + " health=" + mob.getHealth()
            + " alive=" + mob.isAlive()
            + " removed=" + mob.isRemoved()
            + " controllerMobTicks=" + MindHostRegistry.debugMobTickCount(mob)
            + " aiPhases=" + MindHostRegistry.debugAiPhaseCount(mob)
            + " physicalAiSteps=" + MindHostRegistry.debugPhysicalAiStepCount(mob)
            + " forwardGoalTicks=" + MindHostRegistry.debugForwardMovementGoalTicks(mob)
            + " brainWalkTargetPresent=" + !brainWalkTarget.equals("empty")
            + " brainWalkTarget=" + brainWalkTarget
            + " brainWalkTargetBlock=" + brainWalkTargetBlock
            + " brainActiveActivities=" + brainActiveActivities
            + " brainMoveTargetSinkCooldowns=" + brainMoveTargetSinkCooldowns
            + " brainNearestHostileIsAssignedBody=" + brainNearestHostileIsAssignedBody
            + " assignedBody=" + assignedBodyId
            + " assignedNavigation=" + assignedNavigation
            + " assignedBodyX=" + String.format(java.util.Locale.ROOT, "%.2f", assignedBodyX)
            + " assignedBodyY=" + String.format(java.util.Locale.ROOT, "%.2f", assignedBodyY)
            + " assignedBodyZ=" + String.format(java.util.Locale.ROOT, "%.2f", assignedBodyZ)
            + " assignedBodyYaw=" + String.format(java.util.Locale.ROOT, "%.2f", assignedBodyYaw)
            + " nativeTargetUuid=" + nativeTargetUuid
            + " nativeTargetType=" + nativeTargetType
            + " nativeTargetX=" + String.format(java.util.Locale.ROOT, "%.2f", nativeTargetX)
            + " nativeTargetY=" + String.format(java.util.Locale.ROOT, "%.2f", nativeTargetY)
            + " nativeTargetZ=" + String.format(java.util.Locale.ROOT, "%.2f", nativeTargetZ)
            + " nativeTargetHealth=" + String.format(java.util.Locale.ROOT, "%.2f", nativeTargetHealth)
            + " assignedTargetDistance=" + String.format(java.util.Locale.ROOT, "%.3f", assignedTargetDistance)
            + " moveControlFacingValid=" + DebugPlayerPossession.nativeMoveControlFacingValid(mob)
            + " bodyFacingValid=" + DebugPlayerPossession.nativeBodyFacingValid(mob)
            + " moveFacingFirstInvalid=" + DebugPlayerPossession.nativeMoveControlFacingFirstInvalidState(mob);
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("freakyfriday")
            .then(Commands.literal("self").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                MindSwapSessions.select(player, player);
                return 1;
            }))
            .then(Commands.literal("cancel").executes(ctx ->
                MindSwapSessions.cancel(ctx.getSource().getPlayerOrException()) ? 1 : 0))
            .then(Commands.literal("end").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                if (PlayerPossessionState.end(player)) {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "NPC possession ended. Your player body and camera have been restored."), false);
                } else {
                    ctx.getSource().sendFailure(Component.literal(
                        "You do not have an active NPC possession session."));
                }
                return 1;
            }))
            .then(Commands.literal("debug-player-possess")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("npc", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "npc");
                    if (!(entity instanceof Mob npc)) {
                        ctx.getSource().sendFailure(Component.literal("Debug possession requires a Mob body."));
                        return 0;
                    }
                    try {
                        String result = DebugPlayerPossession.start(
                            ctx.getSource().getServer(), ctx.getSource().getLevel(), npc);
                        ctx.getSource().sendSuccess(() -> Component.literal(result), true);
                        return result.startsWith("DEBUG ServerPlayer possession started") ? 1 : 0;
                    } catch (RuntimeException failure) {
                        ctx.getSource().sendFailure(Component.literal(
                            "Debug ServerPlayer possession failed: " + failure.getMessage()));
                        return 0;
                    }
                })))
            .then(Commands.literal("debug-player-possession-status")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .executes(ctx -> {
                    String result = DebugPlayerPossession.status();
                    ctx.getSource().sendSuccess(() -> Component.literal(result), true);
                    return result.contains("active=true") ? 1 : 0;
                }))
            .then(Commands.literal("debug-player-possession-end")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .executes(ctx -> {
                    String result = DebugPlayerPossession.stop();
                    ctx.getSource().sendSuccess(() -> Component.literal(result), true);
                    return result.startsWith("DEBUG ServerPlayer possession ended") ? 1 : 0;
                }))
            .then(Commands.literal("debug-exchange-with-control-probe")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("first", EntityArgument.entity())
                    .then(Commands.argument("second", EntityArgument.entity()).executes(ctx -> {
                        Entity firstEntity = EntityArgument.getEntity(ctx, "first");
                        Entity secondEntity = EntityArgument.getEntity(ctx, "second");
                        if (!(firstEntity instanceof Mob first) || !(secondEntity instanceof Mob second)
                                || first == second) {
                            ctx.getSource().sendFailure(Component.literal(
                                "Control-reset probe requires two different Mob bodies."));
                            return 0;
                        }
                        // Plant stale controller commands and a known non-zero
                        // physical velocity on both bodies. Exchange and inspect
                        // everything in this same server-thread command, before
                        // either entity can tick or integrate the probe velocity.
                        net.minecraft.world.phys.Vec3 firstVelocity =
                            new net.minecraft.world.phys.Vec3(0.125D, 0.03125D, -0.25D);
                        net.minecraft.world.phys.Vec3 secondVelocity =
                            new net.minecraft.world.phys.Vec3(-0.0625D, -0.015625D, 0.1875D);
                        first.setDeltaMovement(firstVelocity);
                        second.setDeltaMovement(secondVelocity);
                        // Each donor targets the other body before the swap.
                        // After exchange that old target would be the donor's
                        // own physical body and must not survive as a self-target.
                        first.setTarget(second);
                        second.setTarget(first);
                        boolean firstBrainHostileSeeded =
                            MindHostRegistry.debugSeedNearestHostileMemory(first, second);
                        boolean secondBrainHostileSeeded =
                            MindHostRegistry.debugSeedNearestHostileMemory(second, first);
                        for (Mob body : List.of(first, second)) {
                            body.getMoveControl().setWantedPosition(
                                body.getX() + 8.0D, body.getY(), body.getZ(), 1.0D);
                            body.getJumpControl().jump();
                            body.setJumping(true);
                            body.getLookControl().setLookAt(
                                body.getX() + 8.0D, body.getY() + 1.0D, body.getZ());
                        }
                        try {
                            MindHostRegistry.debugExchangeControllers(first, second);

                            // A normal nearby-entity query must see the other
                            // physical entity. The same native query, while a
                            // controller is bound to that physical body, must
                            // not return its own body as a separate perception
                            // target. Check both reciprocal directions.
                            EntityTypeTest<Entity, Mob> mobType = EntityTypeTest.forClass(Mob.class);
                            boolean firstNormalSeesSecond = first.level().getEntities(
                                first, second.getBoundingBox().inflate(0.5D), candidate -> true).contains(second);
                            boolean firstNormalTypedSeesSecond = first.level().getEntities(
                                mobType, second.getBoundingBox().inflate(0.5D), candidate -> true).contains(second);
                            boolean firstMindHidesSecond;
                            boolean firstMindTypedHidesSecond;
                            try (MindBodyContext.Scope ignored = MindBodyContext.bind(first, second)) {
                                firstMindHidesSecond = !first.level().getEntities(
                                    first, second.getBoundingBox().inflate(0.5D), candidate -> true).contains(second);
                                firstMindTypedHidesSecond = !first.level().getEntities(
                                    mobType, second.getBoundingBox().inflate(0.5D), candidate -> true).contains(second);
                            }
                            boolean secondNormalSeesFirst = second.level().getEntities(
                                second, first.getBoundingBox().inflate(0.5D), candidate -> true).contains(first);
                            boolean secondNormalTypedSeesFirst = second.level().getEntities(
                                mobType, first.getBoundingBox().inflate(0.5D), candidate -> true).contains(first);
                            boolean secondMindHidesFirst;
                            boolean secondMindTypedHidesFirst;
                            try (MindBodyContext.Scope ignored = MindBodyContext.bind(second, first)) {
                                secondMindHidesFirst = !second.level().getEntities(
                                    second, first.getBoundingBox().inflate(0.5D), candidate -> true).contains(first);
                                secondMindTypedHidesFirst = !second.level().getEntities(
                                    mobType, first.getBoundingBox().inflate(0.5D), candidate -> true).contains(first);
                            }

                            boolean firstVelocityPreserved = first.getDeltaMovement().equals(firstVelocity);
                            boolean secondVelocityPreserved = second.getDeltaMovement().equals(secondVelocity);
                            boolean firstSelfTargetCleared = first.getTarget() == null;
                            boolean secondSelfTargetCleared = second.getTarget() == null;
                            boolean firstBrainSelfHostileCleared =
                                !MindHostRegistry.debugBrainNearestHostileTargets(first, second);
                            boolean secondBrainSelfHostileCleared =
                                !MindHostRegistry.debugBrainNearestHostileTargets(second, first);
                            String brainState = "firstBrainHostileSeeded=" + firstBrainHostileSeeded
                                + " firstBrainSelfHostileCleared=" + firstBrainSelfHostileCleared
                                + " secondBrainHostileSeeded=" + secondBrainHostileSeeded
                                + " secondBrainSelfHostileCleared=" + secondBrainSelfHostileCleared;
                            String perceptionState = "firstNormalSeesSecond=" + firstNormalSeesSecond
                                + " firstNormalTypedSeesSecond=" + firstNormalTypedSeesSecond
                                + " firstMindHidesSecond=" + firstMindHidesSecond
                                + " firstMindTypedHidesSecond=" + firstMindTypedHidesSecond
                                + " secondNormalSeesFirst=" + secondNormalSeesFirst
                                + " secondNormalTypedSeesFirst=" + secondNormalTypedSeesFirst
                                + " secondMindHidesFirst=" + secondMindHidesFirst
                                + " secondMindTypedHidesFirst=" + secondMindTypedHidesFirst;
                            String firstState = "firstMoveWanted=" + first.getMoveControl().hasWanted()
                                + " firstJumping=" + first.isJumping()
                                + " firstLookTarget=" + first.getLookControl().isLookingAtTarget()
                                + " firstVelocityPreserved=" + firstVelocityPreserved
                                + " firstSelfTargetCleared=" + firstSelfTargetCleared;
                            String secondState = "secondMoveWanted=" + second.getMoveControl().hasWanted()
                                + " secondJumping=" + second.isJumping()
                                + " secondLookTarget=" + second.getLookControl().isLookingAtTarget()
                                + " secondVelocityPreserved=" + secondVelocityPreserved
                                + " secondSelfTargetCleared=" + secondSelfTargetCleared;
                            // Remove test momentum before the next world tick;
                            // the assertion above proves exchange itself kept it.
                            first.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                            second.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                            String result = "DEBUG control-probe exchange complete; "
                                + brainState + " " + perceptionState + " " + firstState + " " + secondState;
                            ctx.getSource().sendSuccess(() -> Component.literal(result), true);
                            boolean resetComplete =
                                (!firstBrainHostileSeeded || firstBrainSelfHostileCleared)
                                    && (!secondBrainHostileSeeded || secondBrainSelfHostileCleared)
                                    && firstNormalSeesSecond && firstNormalTypedSeesSecond
                                    && firstMindHidesSecond && firstMindTypedHidesSecond
                                    && secondNormalSeesFirst && secondNormalTypedSeesFirst
                                    && secondMindHidesFirst && secondMindTypedHidesFirst
                                    && !first.getMoveControl().hasWanted() && !first.isJumping()
                                    && !first.getLookControl().isLookingAtTarget()
                                    && firstVelocityPreserved && firstSelfTargetCleared
                                    && !second.getMoveControl().hasWanted() && !second.isJumping()
                                    && !second.getLookControl().isLookingAtTarget()
                                    && secondVelocityPreserved && secondSelfTargetCleared;
                            return resetComplete ? 1 : 0;
                        } catch (RuntimeException failure) {
                            ctx.getSource().sendFailure(Component.literal(
                                "Control-reset probe exchange failed: " + failure.getMessage()));
                            return 0;
                        }
                    }))))
            .then(Commands.literal("debug-exchange")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("first", EntityArgument.entity())
                    .then(Commands.argument("second", EntityArgument.entity()).executes(ctx -> {
                        Entity firstEntity = EntityArgument.getEntity(ctx, "first");
                        Entity secondEntity = EntityArgument.getEntity(ctx, "second");
                        if (!(firstEntity instanceof Mob first) || !(secondEntity instanceof Mob second)) {
                            ctx.getSource().sendFailure(Component.literal("Debug exchange requires two Mob bodies."));
                            return 0;
                        }
                        try {
                            MindHostRegistry.debugExchangeControllers(first, second);
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                "DEBUG controller/body assignment exchanged. This is not a release-ready AI swap."), true);
                            return 1;
                        } catch (RuntimeException failure) {
                            ctx.getSource().sendFailure(Component.literal("Debug exchange failed: " + failure.getMessage()));
                            return 0;
                        }
                    }))))
            .then(Commands.literal("debug-exchange-loaded")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .executes(ctx -> {
                    List<Mob> mobs = nearbyMobs(ctx.getSource());
                    if (mobs.size() < 2) {
                        ctx.getSource().sendFailure(Component.literal(
                            "Debug exchange needs at least two loaded Mob bodies near the command source; found " + mobs.size() + "."));
                        return 0;
                    }
                    Mob first = mobs.get(0);
                    Mob second = mobs.get(1);
                    try {
                        MindHostRegistry.debugExchangeControllers(first, second);
                        ctx.getSource().sendSuccess(() -> Component.literal(
                            "DEBUG exchanged loaded controllers: " + first.getType() + " / " + second.getType()), true);
                        return 1;
                    } catch (RuntimeException failure) {
                        ctx.getSource().sendFailure(Component.literal("Debug exchange failed: " + failure.getMessage()));
                        return 0;
                    }
                }))
            .then(Commands.literal("debug-ground-ai-test")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("mob", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "mob");
                    if (!(entity instanceof Mob mob)) {
                        ctx.getSource().sendFailure(Component.literal("AI test grounding requires a Mob."));
                        return 0;
                    }
                    if (mob.level().getBlockState(mob.blockPosition().below()).isAir()) {
                        ctx.getSource().sendFailure(Component.literal(
                            "AI test grounding requires a non-air support block directly below the Mob."));
                        return 0;
                    }
                    // Test setup only: NoAI freezes a freshly exchanged body
                    // before its next collision integration. Reconcile its
                    // stale ground flag against the verified support block,
                    // without enabling either incoming controller early.
                    mob.setDeltaMovement(0.0, 0.0, 0.0);
                    mob.setOnGround(true);
                    mob.resetFallDistance();
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG grounded stationary AI test body " + mob.getUUID() + " (" + mob.getType() + ")."), true);
                    return 1;
                })))
            .then(Commands.literal("debug-watch-ai-test")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("mob", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "mob");
                    if (!(entity instanceof Mob mob)) {
                        ctx.getSource().sendFailure(Component.literal("AI test watch requires a Mob."));
                        return 0;
                    }
                    MindHostRegistry.startDebugMobTickCounter(mob);
                    MindHostRegistry.startDebugAiPhaseCounter(mob);
                    MindHostRegistry.startDebugPhysicalAiStepCounter(mob);
                    // Enable the existing bounded MoveControl/LookControl/
                    // body-facing trace for this specific controller host.
                    DebugPlayerPossession.watchNativeGoals(mob);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG AI/body phase counters armed for " + mob.getUUID() + " (" + mob.getType() + ")."), true);
                    return 1;
                })))
            .then(Commands.literal("debug-clear-ai-goals")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("mob", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "mob");
                    if (!(entity instanceof Mob mob)) {
                        ctx.getSource().sendFailure(Component.literal("AI test goal clearing requires a Mob."));
                        return 0;
                    }
                    MindHostRegistry.clearGoalsForDebugTest(mob);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG cleared both native goal selectors for " + mob.getUUID() + "."), true);
                    return 1;
                })))
            .then(Commands.literal("debug-add-forward-goal")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("mob", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "mob");
                    if (!(entity instanceof Mob mob)) {
                        ctx.getSource().sendFailure(Component.literal("Forward movement probe requires a Mob controller."));
                        return 0;
                    }
                    MindHostRegistry.installDebugForwardMovementGoal(mob);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG forward movement goal installed on mind " + mob.getUUID() + "."), true);
                    return 1;
                })))
            .then(Commands.literal("debug-probe-mob-path")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.ADMINS)))
                .then(Commands.argument("mob", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "mob");
                    if (!(entity instanceof Mob mob)) {
                        ctx.getSource().sendFailure(Component.literal("Path probe requires a Mob."));
                        return 0;
                    }
                    BlockPos target = new BlockPos(12, 80, 15);
                    var navigation = mob.getNavigation();
                    var path = navigation.createPath(target, 0);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG direct Mob path type=" + mob.getType()
                            + " uuid=" + mob.getUUID()
                            + " position=" + mob.blockPosition()
                            + " onGround=" + mob.onGround()
                            + " noAI=" + mob.isNoAi()
                            + " navigation=" + navigation.getClass().getSimpleName()
                            + " path=" + (path == null ? "null"
                                : "canReach=" + path.canReach() + ",nodes=" + path.getNodeCount())
                            + " target=" + target), true);
                    return path == null ? 0 : 1;
                })))
            .then(Commands.literal("debug-seed-villager-brain-walk-target")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.ADMINS)))
                .then(Commands.argument("villager", EntityArgument.entity())
                    .executes(ctx -> {
                        Entity entity = EntityArgument.getEntity(ctx, "villager");
                        if (!(entity instanceof Villager villager)) {
                            ctx.getSource().sendFailure(Component.literal(
                                "The selected entity is not a Villager."));
                            return 0;
                        }
                        // Keep the registered Farmer job-site composter at z=17, but
                        // navigate to the clear approach cell at z=15. The receiving
                        // Zombie's native GroundPathNavigation cannot path into the
                        // occupied workstation block; MoveToTargetSink then erases
                        // WALK_TARGET when that path request returns null.
                        BlockPos jobSitePosition = new BlockPos(12, 80, 15);
                        BlockPos target = new BlockPos(12, 80, 15);
                        GlobalPos jobSite = GlobalPos.of(villager.level().dimension(), jobSitePosition);
                        var brain = villager.getBrain();
                        brain.setMemory(MemoryModuleType.JOB_SITE, jobSite);
                        brain.setActiveActivityIfPossible(Activity.WORK);
                        boolean workActive = brain.getActiveActivities().contains(Activity.WORK);
                        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 1.0F, 1));
                        ctx.getSource().sendSuccess(() -> Component.literal(
                            "DEBUG seeded native Villager WORK Brain WALK_TARGET mind="
                                + villager.getUUID() + " jobSite=" + jobSitePosition
                                + " walkTarget=" + target
                                + " workActive=" + workActive
                                + " activities=" + brain.getActiveActivities()
                                + " moveTargetSinkCooldowns=" + MindHostRegistry.debugBrainMoveToTargetSinkCooldowns(villager)
                                + " speed=1.0 completionRange=1"), true);
                        return workActive ? 1 : 0;
                    })))
            .then(Commands.literal("debug-remove-forward-goal")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("mob", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "mob");
                    if (!(entity instanceof Mob mob)) {
                        ctx.getSource().sendFailure(Component.literal("Forward movement probe removal requires a Mob."));
                        return 0;
                    }
                    MindHostRegistry.removeDebugForwardMovementGoal(mob);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG forward movement goal removed from mind " + mob.getUUID() + "."), true);
                    return 1;
                })))
            .then(Commands.literal("debug-ai-test-status")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("mob", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "mob");
                    if (!(entity instanceof Mob mob)) {
                        ctx.getSource().sendFailure(Component.literal("AI test status requires a Mob."));
                        return 0;
                    }
                    var velocity = mob.getDeltaMovement();
                    long controllerTicks = MindHostRegistry.debugMobTickCount(mob);
                    long aiPhases = MindHostRegistry.debugAiPhaseCount(mob);
                    long physicalSteps = MindHostRegistry.debugPhysicalAiStepCount(mob);
                    long goalTicks = MindHostRegistry.debugForwardMovementGoalTicks(mob);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG aiTest uuid=" + mob.getUUID()
                            + " type=" + mob.getType()
                            + " entityTicks=" + mob.tickCount
                            + " worldTick=" + mob.level().getGameTime()
                            + " x=" + mob.getX() + " y=" + mob.getY() + " z=" + mob.getZ()
                            + " yaw=" + mob.getYRot() + " headYaw=" + mob.getYHeadRot()
                            + " bodyYaw=" + mob.yBodyRot
                            + " vx=" + velocity.x + " vy=" + velocity.y + " vz=" + velocity.z
                            + " noGravity=" + mob.isNoGravity()
                            + " onGround=" + mob.onGround()
                            + " horizontalCollision=" + mob.horizontalCollision
                            + " verticalCollision=" + mob.verticalCollision
                            + " moveWanted=" + mob.getMoveControl().hasWanted()
                            + " jumping=" + mob.isJumping()
                            + " lookTarget=" + mob.getLookControl().isLookingAtTarget()
                            + " health=" + mob.getHealth()
                            + " alive=" + mob.isAlive()
                            + " removed=" + mob.isRemoved()
                            + " controllerMobTicks=" + controllerTicks
                            + " aiPhases=" + aiPhases
                            + " physicalAiSteps=" + physicalSteps
                            + " forwardGoalTicks=" + goalTicks
                            + " moveControlFacingValid=" + DebugPlayerPossession.nativeMoveControlFacingValid(mob)
                            + " bodyFacingValid=" + DebugPlayerPossession.nativeBodyFacingValid(mob)
                            + " moveFacingFirstInvalid=" + DebugPlayerPossession.nativeMoveControlFacingFirstInvalidState(mob)
                            + " aiPipeline=" + DebugPlayerPossession.nativeAiPipelineState(mob)
                            + " moveControlTrace=" + DebugPlayerPossession.nativeMoveControlState(mob)
                            + " moveFacingTrace=" + DebugPlayerPossession.nativeMoveControlFacingState(mob)
                            + " lookControlTrace=" + DebugPlayerPossession.nativeLookControlState(mob)
                            + " bodyFacingTrace=" + DebugPlayerPossession.nativeBodyFacingState(mob)
                            + " entityMoveTrace=" + DebugPlayerPossession.nativeEntityMoveTranslationState(mob)), true);
                    return 1;
                })))
            .then(Commands.literal("debug-ai-test-pair-status")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("first", EntityArgument.entity())
                    .then(Commands.argument("second", EntityArgument.entity()).executes(ctx -> {
                        Entity firstEntity = EntityArgument.getEntity(ctx, "first");
                        Entity secondEntity = EntityArgument.getEntity(ctx, "second");
                        if (!(firstEntity instanceof Mob first) || !(secondEntity instanceof Mob second)) {
                            ctx.getSource().sendFailure(Component.literal(
                                "AI test paired status requires two Mob entities."));
                            return 0;
                        }
                        String result = aiTestPairStatus(first) + " || " + aiTestPairStatus(second);
                        ctx.getSource().sendSuccess(() -> Component.literal(result), true);
                        return 1;
                    }))))
            .then(Commands.literal("debug-exchange-zombie-creeper-loaded")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .executes(ctx -> {
                    List<Mob> mobs = nearbyMobs(ctx.getSource());
                    Zombie zombie = mobs.stream().filter(Zombie.class::isInstance).map(Zombie.class::cast).findFirst().orElse(null);
                    Creeper creeper = mobs.stream().filter(Creeper.class::isInstance).map(Creeper.class::cast).findFirst().orElse(null);
                    if (zombie == null || creeper == null) {
                        ctx.getSource().sendFailure(Component.literal(
                            "Debug pair requires the summoned Zombie and Creeper; loaded zombie="
                                + (zombie != null) + ", creeper=" + (creeper != null) + "."));
                        return 0;
                    }
                    try {
                        MindHostRegistry.debugExchangeControllers(zombie, creeper);
                        ctx.getSource().sendSuccess(() -> Component.literal(
                            "DEBUG exchanged the summoned Zombie and Creeper controllers."), true);
                        return 1;
                    } catch (RuntimeException failure) {
                        ctx.getSource().sendFailure(Component.literal("Debug exchange failed: " + failure.getMessage()));
                        return 0;
                    }
                }))
            .then(Commands.literal("debug-prime-creeper-loaded")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .executes(ctx -> {
                    Creeper creeper = nearbyMobs(ctx.getSource()).stream()
                        .filter(Creeper.class::isInstance)
                        .map(Creeper.class::cast)
                        .findFirst().orElse(null);
                    if (creeper == null) {
                        ctx.getSource().sendFailure(Component.literal("Debug prime requires a loaded Creeper near the command source."));
                        return 0;
                    }
                    // Keep this diagnostic target stationary so fall damage cannot
                    // change the Creeper fuse independently of its native tick.
                    creeper.setNoGravity(true);
                    creeper.setDeltaMovement(0.0, 0.0, 0.0);
                    creeper.setOnGround(true);
                    creeper.resetFallDistance();
                    MindHostRegistry.startDebugMobTickCounter(creeper);
                    creeper.ignite();
                    // Set the native direction explicitly as well as the
                    // ignited flag. This isolates the probe from any changes
                    // to the normal fuse-arming path and guarantees that a
                    // concrete Creeper.tick must advance its own fuse state.
                    creeper.setSwellDir(1);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG primed Creeper mind " + creeper.getUUID()
                            + " swellDir=" + creeper.getSwellDir()
                            + " ignited=" + creeper.isIgnited()), true);
                    return 1;
                }))
            .then(Commands.literal("debug-creeper-progress-loaded")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .executes(ctx -> {
                    Creeper creeper = nearbyMobs(ctx.getSource()).stream()
                        .filter(Creeper.class::isInstance)
                        .map(Creeper.class::cast)
                        .findFirst().orElse(null);
                    if (creeper == null) {
                        ctx.getSource().sendFailure(Component.literal("Debug progress requires a loaded Creeper near the command source."));
                        return 0;
                    }
                    float progress = creeper.getSwelling(1.0f);
                    int entityTicks = creeper.tickCount;
                    long worldTick = creeper.level().getGameTime();
                    long nativeTicks = MindHostRegistry.debugMobTickCount(creeper);
                    long controllerDispatches = MindHostRegistry.debugControllerDispatchCount(creeper);
                    UUID assignedControllerId = MindBodyBindings.controllerForBody(creeper.getUUID());
                    Mob assignedController = MindHostRegistry.resolve(assignedControllerId);
                    String assignedControllerType = assignedController == null
                        ? "missing" : assignedController.getType().toString();
                    UUID assignedBodyId = MindBodyBindings.bodyForController(creeper.getUUID());
                    Entity assignedBodyEntity = assignedBodyId == null
                        ? null : ((ServerLevel) creeper.level()).getEntity(assignedBodyId);
                    String assignedBodyType = assignedBodyEntity == null
                        ? "missing" : assignedBodyEntity.getClass().getSimpleName();
                    int assignedBodyTicks = assignedBodyEntity == null
                        ? -1 : assignedBodyEntity.tickCount;
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG creeper progress=" + progress + " mind=" + creeper.getUUID()
                            + " entityTicks=" + entityTicks + " nativeTicks=" + nativeTicks
                            + " worldTick=" + worldTick
                            + " assignedController=" + assignedControllerId
                            + " assignedControllerType=" + assignedControllerType
                            + " assignedBody=" + assignedBodyId
                            + " assignedBodyType=" + assignedBodyType
                            + " assignedBodyTicks=" + assignedBodyTicks
                            + " controllerDispatches=" + controllerDispatches
                            + " lastAssignedBody=" + MindHostRegistry.debugLastAssignedBody(creeper)
                            + " lastDispatchResult=" + MindHostRegistry.debugLastDispatchResult(creeper)), true);
                    return 1;
                }))
            .then(Commands.literal("debug-prime-creeper")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("creeper", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "creeper");
                    if (!(entity instanceof Creeper creeper)) {
                        ctx.getSource().sendFailure(Component.literal("Debug prime requires a Creeper entity selector."));
                        return 0;
                    }
                    // Keep this diagnostic target stationary so fall damage cannot
                    // change the Creeper fuse independently of its native tick.
                    creeper.setNoGravity(true);
                    creeper.setDeltaMovement(0.0, 0.0, 0.0);
                    creeper.setOnGround(true);
                    creeper.resetFallDistance();
                    MindHostRegistry.startDebugMobTickCounter(creeper);
                    creeper.ignite();
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG primed Creeper mind " + creeper.getUUID() + "."), true);
                    return 1;
                })))
            .then(Commands.literal("debug-creeper-progress")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("creeper", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "creeper");
                    if (!(entity instanceof Creeper creeper)) {
                        ctx.getSource().sendFailure(Component.literal("Debug progress requires a Creeper entity selector."));
                        return 0;
                    }
                    float progress = creeper.getSwelling(1.0f);
                    int entityTicks = creeper.tickCount;
                    long worldTick = creeper.level().getGameTime();
                    long nativeTicks = MindHostRegistry.debugMobTickCount(creeper);
                    long controllerDispatches = MindHostRegistry.debugControllerDispatchCount(creeper);
                    UUID assignedBodyId = MindBodyBindings.bodyForController(creeper.getUUID());
                    Entity assignedBodyEntity = assignedBodyId == null
                        ? null : ((ServerLevel) creeper.level()).getEntity(assignedBodyId);
                    int assignedBodyTicks = assignedBodyEntity == null
                        ? -1 : assignedBodyEntity.tickCount;
                    String assignedBodyType = assignedBodyEntity == null
                        ? "missing" : assignedBodyEntity.getClass().getSimpleName();
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG creeperDispatchProbe=0.14.42 progress=" + progress
                            + " mind=" + creeper.getUUID()
                            + " entityTicks=" + entityTicks + " nativeTicks=" + nativeTicks
                            + " worldTick=" + worldTick
                            + " assignedBody=" + assignedBodyId
                            + " assignedBodyType=" + assignedBodyType
                            + " assignedBodyTicks=" + assignedBodyTicks
                            + " controllerDispatches=" + controllerDispatches
                            + " lastAssignedBody=" + MindHostRegistry.debugLastAssignedBody(creeper)
                            + " lastDispatchResult=" + MindHostRegistry.debugLastDispatchResult(creeper)), true);
                    return 1;
                })))
            .then(Commands.literal("debug-tick")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .then(Commands.argument("body", EntityArgument.entity()).executes(ctx -> {
                    Entity entity = EntityArgument.getEntity(ctx, "body");
                    if (!(entity instanceof Mob body)) {
                        ctx.getSource().sendFailure(Component.literal("Debug tick requires a Mob body."));
                        return 0;
                    }
                    try {
                        MindHostRegistry.debugTickBody(body);
                        ctx.getSource().sendSuccess(() -> Component.literal(
                            "DEBUG native controller/body tick invoked for " + body.getType() + "."), true);
                        return 1;
                    } catch (RuntimeException failure) {
                        ctx.getSource().sendFailure(Component.literal("Debug tick failed: " + failure.getMessage()));
                        return 0;
                    }
                })))
            .then(Commands.literal("debug-tick-loaded")
                .requires(source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS)))
                .executes(ctx -> {
                    List<Mob> mobs = nearbyMobs(ctx.getSource());
                    if (mobs.size() < 2) {
                        ctx.getSource().sendFailure(Component.literal(
                            "Debug tick needs at least two loaded Mob bodies near the command source; found " + mobs.size() + "."));
                        return 0;
                    }
                    for (Mob body : mobs.subList(0, 2)) {
                        try {
                            MindHostRegistry.debugTickBody(body);
                        } catch (RuntimeException failure) {
                            ctx.getSource().sendFailure(Component.literal("Debug tick failed: " + failure.getMessage()));
                            return 0;
                        }
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal(
                        "DEBUG ticked the first two loaded Mob bodies through their assigned native controllers."), true);
                    return 1;
                })));
    }
}
