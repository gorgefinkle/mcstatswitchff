package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevent a controller's own receiving body from appearing as a second,
 * nearby entity in native AI perception queries.
 *
 * During a mind tick the native brain/goal objects remain on their original
 * host, while spatial and service access is redirected to the assigned body.
 * Vanilla sensors commonly exclude their owner by object identity. Without
 * this query-boundary correction, those sensors exclude the controller host
 * but still see the different physical-body object as a nearby hostile or
 * interaction target. The current body is the mind's own physical identity,
 * so remove only that exact object from queries made inside the controller
 * context. Queries from every other entity remain unchanged.
 */
@Mixin(LevelReader.class)
abstract class LevelEntityQueryBodyIdentityMixin {
    @Inject(
        method = "getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
        at = @At("RETURN"),
        cancellable = true
    )
    private <T extends Entity> void freakyfriday$excludeCurrentPhysicalBodyFromPerception(
            Class<T> entityClass, AABB bounds, Predicate<? super T> predicate,
            CallbackInfoReturnable<List<T>> callback) {
        Object currentBody = MindBodyContext.currentPhysicalBody();
        if (currentBody == null) return;

        List<T> entities = callback.getReturnValue();
        if (entities == null || entities.isEmpty()) return;

        List<T> filtered = null;
        for (int i = 0; i < entities.size(); i++) {
            if (entities.get(i) == currentBody) {
                if (filtered == null) filtered = new ArrayList<>(entities);
                filtered.removeIf(entity -> entity == currentBody);
                break;
            }
        }
        if (filtered != null) callback.setReturnValue(filtered);
    }
}
