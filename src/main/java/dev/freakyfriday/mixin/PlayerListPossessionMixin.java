package dev.freakyfriday.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.freakyfriday.mind.PlayerPossessionState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The authenticated account remains the PlayerList entry while its physical
 * entity is removed from ServerLevel. Before logout or respawn, reverse the
 * body exchange and reinsert the account entity so vanilla lifecycle handling
 * never saves or removes the unregistered surrogate as the account.
 */
@Mixin(PlayerList.class)
abstract class PlayerListPossessionMixin {
    @WrapMethod(method = "remove")
    private void freakyfriday$restoreAccountBeforePlayerRemoval(
            ServerPlayer player, Operation<Void> original) {
        ServerPlayer account = PlayerPossessionState.preparePlayerListRemoval(player);
        original.call(account);
    }

    @WrapMethod(method = "respawn")
    private ServerPlayer freakyfriday$restoreAccountBeforeRespawn(
            ServerPlayer player, boolean keepAllPlayerData,
            net.minecraft.world.entity.Entity.RemovalReason reason,
            Operation<ServerPlayer> original) {
        ServerPlayer account = PlayerPossessionState.preparePlayerListRemoval(player);
        return original.call(account, keepAllPlayerData, reason);
    }
}
