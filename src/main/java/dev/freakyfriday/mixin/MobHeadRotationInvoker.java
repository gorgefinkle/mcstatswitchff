package dev.freakyfriday.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Invokes the native final head/body yaw phase after the controller's AI phase. */
@Mixin(LivingEntity.class)
public interface MobHeadRotationInvoker {
    @Invoker("tickHeadTurn")
    float freakyfriday$invokeTickHeadTurn(float bodyYaw, float walkSpeed);
}
