package dev.freakyfriday.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Exposes Entity's protected removal reset for the reversible player-body exchange. */
@Mixin(Entity.class)
public interface EntityRemovalInvoker {
    @Invoker("unsetRemoved")
    void freakyfriday$unsetRemoved();
}
