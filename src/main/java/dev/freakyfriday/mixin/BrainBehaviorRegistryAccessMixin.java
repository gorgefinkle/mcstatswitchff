package dev.freakyfriday.mixin;

import java.util.Map;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the native Brain's registered behaviors so body-bound transient state can be reset. */
@Mixin(Brain.class)
public interface BrainBehaviorRegistryAccessMixin {
    @Accessor("availableBehaviorsByPriority")
    Map<?, ?> freakyfriday$getAvailableBehaviorsByPriority();
}
