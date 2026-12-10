package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CI-only trace of the real Brain.tick owner and active mind/body scope.
 * This distinguishes a Brain that is not being ticked from a Behavior whose
 * preconditions erase its WALK_TARGET before pathfinding begins.
 */
@Mixin(Brain.class)
abstract class BrainTickContextProbeMixin {
    @Inject(
        method = "tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V",
        at = @At("HEAD")
    )
    private void freakyfriday$traceBrainTickEnter(
            ServerLevel level, LivingEntity owner, CallbackInfo callback) {
        freakyfriday$traceBrainTick("enter", level, owner);
    }

    @Inject(
        method = "tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V",
        at = @At("RETURN")
    )
    private void freakyfriday$traceBrainTickReturn(
            ServerLevel level, LivingEntity owner, CallbackInfo callback) {
        freakyfriday$traceBrainTick("return", level, owner);
    }

    private static void freakyfriday$traceBrainTick(
            String stage, ServerLevel level, LivingEntity owner) {
        if (!Boolean.getBoolean("freakyfriday.ci.brainNavigationTrace")
                || !(owner instanceof Villager villager)) return;
        Brain<?> brain = villager.getBrain();
        String walkTarget = brain.getMemory(MemoryModuleType.WALK_TARGET)
            .map(target -> target.getTarget().currentBlockPosition().toString())
            .orElse("empty");
        Object controller = MindBodyContext.currentController();
        Object physicalBody = MindBodyContext.currentPhysicalBody();
        System.out.println("[FFBRAINTICK] stage=" + stage
            + " owner=" + owner.getClass().getSimpleName() + "/" + owner.getUUID()
            + " ownerPos=" + owner.blockPosition()
            + " controller=" + (controller == null ? "null" : controller.getClass().getSimpleName())
            + " physicalBody=" + (physicalBody == null ? "null" : physicalBody.getClass().getSimpleName())
            + " walkTarget=" + walkTarget
            + " activities=" + brain.getActiveActivities()
            + " worldTick=" + level.getGameTime());
    }
}
