package dev.freakyfriday.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.MindHostRegistry;
import dev.freakyfriday.mind.PlayerPossessionState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Runs the displaced Mob mind on the separate surrogate Player body.
 * The authenticated ServerPlayer object is not in the world while this runs.
 */
@Mixin(Player.class)
abstract class PlayerPossessionTickMixin {
    @WrapMethod(method = "tick")
    private void freakyfriday$runNpcMindOnSurrogateBody(Operation<Void> original) {
        Player physicalBody = (Player) (Object) this;
        if (!(physicalBody instanceof ServerPlayer serverPlayer)) {
            original.call();
            return;
        }

        PlayerPossessionState.validateOrEnd(serverPlayer);
        Mob controller = PlayerPossessionState.controllerForPlayerBody(serverPlayer);
        if (controller == null) {
            original.call();
            return;
        }

        MindHostRegistry.prepareControllerTick(controller, serverPlayer);
        try (MindBodyContext.Scope ignored = MindBodyContext.bind(controller, serverPlayer)) {
            // The NPC host retains its own concrete Mob tick/goal state.
            // Its LivingEntity superclass tick is bridged to this new body.
            controller.tick();

            // The surrogate now owns the real physical Player tick, inventory
            // menu, health and connection packet baseline.
            original.call();
        }

        // These operations must run after the controller -> surrogate context
        // closes. BodyInventoryRegistry reads the Mob's native equipment;
        // inside the context, LivingEntity#getItemBySlot intentionally resolves
        // the controller's equipment to the surrogate (which retains the
        // displaced Player's original inventory).
        if (serverPlayer.connection != null) {
            // The connection remains bound to the off-world account shell;
            // resetting its movement baseline from the surrogate would
            // reintroduce the account/surrogate position coupling.
            PlayerPossessionState.refreshCameraChunkTracking(serverPlayer);
            PlayerPossessionState.syncInventoryToAccount(serverPlayer);
        }
    }
}
