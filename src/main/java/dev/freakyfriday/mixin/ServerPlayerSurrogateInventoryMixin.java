package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.PlayerPossessionState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The independent surrogate owns the displaced Player inventory, but that
 * inventory is not the account's open client menu while the player controls a
 * Mob. Do not let the surrogate's default container broadcast its retained
 * former-player slots over the shared connection; BodyInventoryRegistry owns
 * the authenticated account's Mob-facing inventory projection instead.
 */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerSurrogateInventoryMixin {
    @Redirect(
        method = "tick",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;broadcastChanges()V")
    )
    private void freakyfriday$suppressSurrogateInventoryBroadcast(AbstractContainerMenu menu) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (PlayerPossessionState.isSurrogate(player)) return;
        menu.broadcastChanges();
    }
}
