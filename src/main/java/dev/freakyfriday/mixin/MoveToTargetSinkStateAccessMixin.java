package dev.freakyfriday.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes per-body path/cooldown state retained by the native Brain navigation behavior. */
@Mixin(MoveToTargetSink.class)
public interface MoveToTargetSinkStateAccessMixin {
    @Accessor("remainingCooldown")
    int freakyfriday$getRemainingCooldown();

    @Accessor("remainingCooldown")
    void freakyfriday$setRemainingCooldown(int value);

    @Accessor("path")
    void freakyfriday$setPath(Path path);

    @Accessor("lastTargetPos")
    void freakyfriday$setLastTargetPos(BlockPos position);
}
