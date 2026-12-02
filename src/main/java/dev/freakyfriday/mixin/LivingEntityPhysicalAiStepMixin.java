package dev.freakyfriday.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.MindHostRegistry;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * During the recipient-specific AI phase, retain its concrete/subclass aiStep
 * code while suppressing only the shared LivingEntity base movement phase.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityPhysicalAiStepMixin {
    @WrapMethod(method = "aiStep")
    private void freakyfriday$runAndAuditCompletePhysicalAiStep(Operation<Void> original) {
        LivingEntity physicalBody = (LivingEntity) (Object) this;
        boolean physicalPhase = MindBodyContext.isExecutingPhysicalBodyAiStep(physicalBody);
        // Do not suppress this phase. It owns the recipient's real grounding,
        // jump cooldown, movement axes, travel, collision and velocity updates.
        original.call();
        if (physicalPhase) MindHostRegistry.countDebugPhysicalAiStep(physicalBody);
    }
}
