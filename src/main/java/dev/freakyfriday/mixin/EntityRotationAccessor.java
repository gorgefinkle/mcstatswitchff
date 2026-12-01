package dev.freakyfriday.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Raw access to Entity's private pitch field for isolated controller rotation. */
@Mixin(Entity.class)
public interface EntityRotationAccessor {
    @Accessor("yRot")
    float freakyfriday$getRawYaw();

    @Accessor("yRot")
    void freakyfriday$setRawYaw(float yaw);

    @Accessor("xRot")
    float freakyfriday$getRawPitch();

    @Accessor("xRot")
    void freakyfriday$setRawPitch(float pitch);
}
