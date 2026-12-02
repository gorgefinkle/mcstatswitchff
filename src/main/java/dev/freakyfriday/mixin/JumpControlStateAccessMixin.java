package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.JumpControlStateAccess;
import net.minecraft.world.entity.ai.control.JumpControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes only the one-tick JumpControl command bit for exchange cleanup. */
@Mixin(JumpControl.class)
abstract class JumpControlStateAccessMixin implements JumpControlStateAccess {
    @Accessor("jump")
    @Override
    public abstract void freakyfriday$setPendingJump(boolean pending);
}
