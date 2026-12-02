package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.LookControlStateAccess;
import net.minecraft.world.entity.ai.control.LookControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes only LookControl's cached-target cooldown for exchange cleanup. */
@Mixin(LookControl.class)
abstract class LookControlStateAccessMixin implements LookControlStateAccess {
    @Accessor("lookAtCooldown")
    @Override
    public abstract void freakyfriday$setLookAtCooldown(int ticks);
}
