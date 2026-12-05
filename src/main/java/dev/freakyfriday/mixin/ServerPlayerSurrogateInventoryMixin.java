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
        method = "tick",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;broadcastChanges()V")
    )
    private void freakyfriday$suppressSurrogateInventoryBroadcast(AbstractContainerMenu menu) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        boolean trace = Boolean.getBoolean("freakyfriday.ci.bookInteractionTrace");
        if (PlayerPossessionState.isSurrogate(player)) {
            if (trace) {
                System.out.println("[FFINV-TICK] suppress surrogate entity=" + player.getId()
                    + " uuid=" + player.getUUID()
                    + " mainHand=" + player.getMainHandItem()
                    + " menuSlot36=" + (menu.slots.size() > 36 ? menu.getSlot(36).getItem() : "missing")
                    + " connectionPlayer=" + (player.connection == null ? "null"
                        : player.connection.player.getUUID()));
            }
            return;
        }
        if (trace && PlayerPossessionState.isActive(player)) {
            Mob body = PlayerPossessionState.npcBodyForPlayer(player);
            System.out.println("[FFINV-TICK] account broadcast entity=" + player.getId()
                + " uuid=" + player.getUUID()
                + " mainHand=" + player.getMainHandItem()
                + " menuSlot36=" + (menu.slots.size() > 36 ? menu.getSlot(36).getItem() : "missing")
                + " menuIsInventory=" + (menu == player.inventoryMenu)
                + " mobMainHand=" + (body == null ? "missing"
                    : body.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND))
                + " connectionPlayer=" + (player.connection == null ? "null"
                    : player.connection.player.getUUID()));
        }
        menu.broadcastChanges();
    }
}
