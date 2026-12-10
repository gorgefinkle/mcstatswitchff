package dev.freakyfriday.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

/**
 * CI-only trace of the real native Brain path request. It records the Mob
 * attached to the returned PathNavigation and whether that navigation can
 * actually create a reachable path to the requested WALK_TARGET.
 */
@Mixin(MoveToTargetSink.class)
abstract class MoveToTargetSinkPathProbeMixin {
    @Inject(
        method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;)Z",
        at = @At("HEAD")
    )
    private void freakyfriday$traceBehaviorStart(
            ServerLevel level, Mob mob, CallbackInfoReturnable<Boolean> callback) {
        freakyfriday$traceBehavior("check-head", mob, "pending");
    }

    @Inject(
        method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;)Z",
        at = @At("RETURN")
    )
    private void freakyfriday$traceBehaviorEnd(
            ServerLevel level, Mob mob, CallbackInfoReturnable<Boolean> callback) {
        freakyfriday$traceBehavior("check-return", mob, Boolean.toString(callback.getReturnValue()));
    }

    private static void freakyfriday$traceBehavior(String stage, Mob mob, String result) {
        if (!Boolean.getBoolean("freakyfriday.ci.brainNavigationTrace")
                || !(mob instanceof Villager villager)) return;
        var brain = villager.getBrain();
        String walkTarget = brain.getMemory(MemoryModuleType.WALK_TARGET)
            .map(target -> target.getTarget().currentBlockPosition().toString())
            .orElse("empty");
        Object controller = MindBodyContext.currentController();
        Object physicalBody = MindBodyContext.currentPhysicalBody();
        PathNavigation navigation = mob.getNavigation();
        Mob navigationOwner =
            ((PathNavigationOwnerAccessMixin) (Object) navigation).freakyfriday$getMob();
        System.out.println("[FFBRAINSTART] stage=" + stage
            + " result=" + result
            + " owner=" + mob.getClass().getSimpleName() + "/" + mob.getUUID()
            + " ownerPos=" + mob.blockPosition()
            + " controller=" + (controller == null ? "null" : controller.getClass().getSimpleName())
            + " physicalBody=" + (physicalBody == null ? "null" : physicalBody.getClass().getSimpleName())
            + " walkTarget=" + walkTarget
            + " activities=" + brain.getActiveActivities()
            + " navigationOwner=" + navigationOwner.getClass().getSimpleName()
            + "/" + navigationOwner.getUUID()
            + " navigationOwnerPos=" + navigationOwner.blockPosition()
            + " navigationDone=" + navigation.isDone()
            + " worldTick=" + levelTime(mob));
    }

    private static long levelTime(Mob mob) {
        return mob.level().getGameTime();
    }

    @WrapOperation(
        method = "tryComputePath",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;createPath(Lnet/minecraft/core/BlockPos;I)Lnet/minecraft/world/level/pathfinder/Path;")
    )
    private Path freakyfriday$traceBlockTargetPath(
            PathNavigation navigation, BlockPos target, int accuracy, Operation<Path> original) {
        Path path = original.call(navigation, target, accuracy);
        freakyfriday$trace(navigation, target, path, "block");
        return path;
    }

    @WrapOperation(
        method = "tryComputePath",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;createPath(DDDI)Lnet/minecraft/world/level/pathfinder/Path;")
    )
    private Path freakyfriday$traceRandomFallbackPath(
            PathNavigation navigation, double x, double y, double z, int accuracy, Operation<Path> original) {
        Path path = original.call(navigation, x, y, z, accuracy);
        freakyfriday$trace(navigation, BlockPos.containing(x, y, z), path, "random");
        return path;
    }

    private static void freakyfriday$trace(
            PathNavigation navigation, BlockPos target, Path path, String kind) {
        if (!Boolean.getBoolean("freakyfriday.ci.brainNavigationTrace")) return;
        Object controller = MindBodyContext.currentController();
        Object physicalBody = MindBodyContext.currentPhysicalBody();
        Mob navigationOwner =
            ((PathNavigationOwnerAccessMixin) (Object) navigation).freakyfriday$getMob();
        System.out.println("[FFBRAINPATH] kind=" + kind
            + " controller=" + describe(controller)
            + " physicalBody=" + describe(physicalBody)
            + " navigationClass=" + navigation.getClass().getName()
            + " navigationOwner=" + describe(navigationOwner)
            + " navigationOwnerIsPhysicalBody=" + (navigationOwner == physicalBody)
            + " navigationIsPhysicalBodyNavigation="
                + (physicalBody instanceof Mob bodyMob && navigation == bodyMob.getNavigation())
            + " target=" + target
            + " path=" + (path == null ? "null"
                : "canReach=" + path.canReach() + ",nodes=" + path.getNodeCount())
            + " navigationDone=" + navigation.isDone());
    }

    private static String describe(Object value) {
        if (value instanceof Mob mob) {
            return mob.getType() + "/" + mob.getUUID()
                + "@" + String.format(java.util.Locale.ROOT, "%.2f,%.2f,%.2f",
                    mob.getX(), mob.getY(), mob.getZ());
        }
        return value == null ? "null" : value.getClass().getName();
    }
}
