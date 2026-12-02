package dev.freakyfriday.mind;

import java.util.EnumSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * Deterministic, operator-only test goal. It exists solely to prove that a
 * donor's native GoalSelector can issue movement through the recipient's
 * owner-bound MoveControl and that the recipient's own physics moves it.
 */
public final class DebugForwardMovementGoal extends Goal {
    private final Mob controller;
    private long ticks;

    public DebugForwardMovementGoal(Mob controller) {
        this.controller = controller;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return true;
    }

    @Override
    public void tick() {
        Object physical = MindBodyContext.bodyFor(controller);
        if (!(physical instanceof Mob body)) return;

        // Resolve both the coordinates and MoveControl through the active
        // body context. The Goal object remains owned by its original Mob.
        controller.getMoveControl().setWantedPosition(
            body.getX() + 6.0D, body.getY(), body.getZ(), 1.0D);
        ticks++;
    }

    public long ticks() {
        return ticks;
    }
}
