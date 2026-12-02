package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MobGoalSelectorAccess;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the Mob's private original GoalSelectors without moving their ownership. */
@Mixin(Mob.class)
abstract class MobGoalSelectorAccessMixin implements MobGoalSelectorAccess {
    @Accessor("goalSelector")
    @Override
    public abstract GoalSelector freakyfriday$getGoalSelector();

    @Accessor("targetSelector")
    @Override
    public abstract GoalSelector freakyfriday$getTargetSelector();
}
