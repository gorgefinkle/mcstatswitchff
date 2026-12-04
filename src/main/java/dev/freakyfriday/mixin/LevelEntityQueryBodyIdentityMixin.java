package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.MindBodyContext;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevent a controller's own receiving body from appearing as a second,
 * nearby entity in native AI perception queries.
 *
 * Native goal/Brain objects remain on their original controller host, while
 * spatial and service access is redirected to the assigned physical body.
 * Sensors often exclude their owner by object identity. Without this shared
 * query-boundary correction, they exclude the controller host but still see
 * the different physical-body object as a nearby hostile or interaction
 * target. The current body is the mind's own physical identity, so remove only
 * that exact object from queries made inside the controller context.
 *
 * Filter both Level.getEntities overloads used by LevelReader's typed query
 * helpers and direct entity queries. Other entities and unbound world queries
 * are unchanged.
 */
@Mixin(Level.class)
abstract class LevelEntityQueryBodyIdentityMixin {
    @Inject(
        method = "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
        at = @At("RETURN"),
        cancellable = true
    )
    private <T extends Entity> void freakyfriday$filterTypedEntityQuery(
            EntityTypeTest<Entity, T> entityTypeTest, AABB bounds,
            Predicate<? super T> predicate, CallbackInfoReturnable<List<T>> callback) {
        freakyfriday$excludeCurrentPhysicalBody(callback);
    }

    @Inject(
        method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
        at = @At("RETURN"),
        cancellable = true
    )
    private void freakyfriday$filterEntityQuery(
            Entity except, AABB bounds, Predicate<? super Entity> predicate,
            CallbackInfoReturnable<List<Entity>> callback) {
        freakyfriday$excludeCurrentPhysicalBody(callback);
    }

    @Unique
    private <T> void freakyfriday$excludeCurrentPhysicalBody(
            CallbackInfoReturnable<List<T>> callback) {
        Object currentBody = MindBodyContext.currentPhysicalBody();
        if (currentBody == null) return;

        List<T> entities = callback.getReturnValue();
        if (entities == null || entities.isEmpty()) return;

        List<T> filtered = null;
        for (T entity : entities) {
            if (entity == currentBody) {
                if (filtered == null) filtered = new ArrayList<>(entities);
                break;
            }
        }
        if (filtered != null) {
            filtered.removeIf(entity -> entity == currentBody);
            callback.setReturnValue(filtered);
        }
    }
}
