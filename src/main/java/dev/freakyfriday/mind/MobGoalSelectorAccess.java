package dev.freakyfriday.mind;

import net.minecraft.world.entity.ai.goal.GoalSelector;

/** Runtime access to a Mob's original owner-bound GoalSelectors for diagnostics. */
public interface MobGoalSelectorAccess {
    GoalSelector freakyfriday$getGoalSelector();
    GoalSelector freakyfriday$getTargetSelector();
}
