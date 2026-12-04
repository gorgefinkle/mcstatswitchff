package dev.freakyfriday;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Route book selection ahead of ordinary mob-specific right-click actions.
 * Villager trading, animal feeding, and other mob interactions can consume the
 * click before Item#interactLivingEntity is reached. The book is a selector,
 * not an instruction to use the target's vanilla right-click action.
 *
 * The event fires on both physical sides. State changes and cancellation
 * happen ONLY on the logical server. The client leaves the event uncancelled
 * so MultiPlayerGameMode forwards the interaction packet to the server.
 */
public final class BookInteractions {
    private BookInteractions() {}

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof LivingEntity target)) return;
        Player player = event.getEntity();
        boolean holdingMain = player.getMainHandItem().is(FreakyFriday.BOOK.get());
        boolean holdingOff = player.getOffhandItem().is(FreakyFriday.BOOK.get());
        boolean holdingBook = holdingMain || holdingOff;
        if (!holdingBook) return;

        if (Boolean.getBoolean("freakyfriday.ci.bookInteractionTrace")) {
            System.out.println("[FFBOOK] EntityInteract event side="
                + (player.level().isClientSide() ? "client" : "server")
                + " playerUuid=" + player.getUUID()
                + " playerClass=" + player.getClass().getName()
                + " targetUuid=" + target.getUUID()
                + " targetClass=" + target.getClass().getName()
                + " mainBook=" + holdingMain + " offBook=" + holdingOff
                + " canceledBefore=" + event.isCanceled());
        }

        if (player instanceof ServerPlayer serverPlayer) {
            dev.freakyfriday.mind.MindSwapSessions.selectFromInteraction(serverPlayer, target);
        }
        // The event runs on both physical sides. The server records the
        // selection; the client consumes the predicted local interaction so
        // mob-specific vanilla actions (feeding/trading) do not run. The
        // client has already sent ServerboundInteractPacket in
        // MultiPlayerGameMode.interact before this local callback.
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
}
