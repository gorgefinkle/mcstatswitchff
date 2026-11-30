package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.PlayerPossessionState;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keep camera placement separate from physical surrogate-body placement.
 *
 * setCamera is allowed to update the actual camera identity and notify the
 * client, but its default teleport of the player entity to the camera Mob is
 * suppressed. The tick redirect returns the surrogate (not the camera Mob) to
 * vanilla's player-body position bookkeeping while explicitly moving the
 * connection's chunk view center to the possessed Mob.
 */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerPossessionCameraMixin {
    @Redirect(
        method = "setCamera",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FFZ)Z")
    )
    private boolean freakyfriday$skipCameraTeleport(ServerPlayer player, ServerLevel level,
            double x, double y, double z, Set<?> relatives,
            float yRot, float xRot, boolean resetCamera) {
        if (PlayerPossessionState.isActive(player)) return true;
        @SuppressWarnings("unchecked")
        Set<Relative> typedRelatives = (Set<Relative>) relatives;
        return player.teleportTo(level, x, y, z, typedRelatives, yRot, xRot, resetCamera);
    }

    @Redirect(
        method = "tick",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;getCamera()Lnet/minecraft/world/entity/Entity;")
    )
    private Entity freakyfriday$keepSurrogateAsPhysicalBody(ServerPlayer surrogate) {
        if (PlayerPossessionState.isSurrogate(surrogate)) {
            PlayerPossessionState.refreshCameraChunkTracking(surrogate);
            return surrogate;
        }
        return surrogate.getCamera();
    }
}
