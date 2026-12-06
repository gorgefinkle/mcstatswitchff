package dev.freakyfriday.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Allows the off-camera LocalPlayer proxy to clear stale vanilla jump state. */
@Mixin(LivingEntity.class)
public interface LivingEntityJumpingAccessor {
    @Accessor("jumping")
    void freakyfriday$setJumping(boolean jumping);
}
