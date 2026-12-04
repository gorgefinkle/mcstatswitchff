package dev.freakyfriday.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the Mob physically owned by a navigation instance for AI-body diagnostics. */
@Mixin(PathNavigation.class)
public interface PathNavigationOwnerAccessMixin {
    @Accessor("mob")
    Mob freakyfriday$getMob();
}
