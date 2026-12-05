package dev.freakyfriday.mixin;

import dev.freakyfriday.mind.PlayerPossessionState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.entity.Mob;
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
        method = {"tick", "take", "openItemGui"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;broadcastChanges()V")
    )
    private void freakyfriday$suppressSurrogateInventoryBroadcast(AbstractContainerMenu menu) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        boolean trace = Boolean.getBoolean("freakyfriday.ci.bookInteractionTrace");
        if (PlayerPossessionState.isActive(player)) {
            if (trace) {
                String endpoint = PlayerPossessionState.isSurrogate(player) ? "surrogate" : "account";
                System.out.println("[FFINV-TICK] suppress active-possession endpoint=" + endpoint
                    + " entity=" + player.getId()
                    + " uuid=" + player.getUUID()
                    + " inventorySlot0=" + player.getInventory().getItem(0)
                    + " mainHand=" + player.getMainHandItem()
                    + " menuSlot36=" + (menu.slots.size() > 36 ? menu.getSlot(36).getItem() : "missing")
                    + " menuIsInventory=" + (menu == player.inventoryMenu)
                    + " connectionPlayer=" + (player.connection == null ? "null"
                        : player.connection.player.getUUID()));
            }
            // The account menu is a projection of the controlled Mob inventory,
            // not either ServerPlayer endpoint's retained native inventory.
            // Its contents are sent explicitly by BodyInventoryRegistry after
            // possession setup and every routed inventory action. Suppressing
            // both automatic ticks prevents the account and surrogate menus
            // from racing those authoritative projection packets.
            return;
        }
        menu.broadcastChanges();
    }
}
