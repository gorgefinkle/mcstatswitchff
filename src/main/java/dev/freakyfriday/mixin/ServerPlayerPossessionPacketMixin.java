package dev.freakyfriday.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.freakyfriday.mind.MindBodyContext;
import dev.freakyfriday.mind.PlayerInputBridge;
import dev.freakyfriday.mind.PlayerPossessionState;
import dev.freakyfriday.mind.PlayerBodyActions;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Split account packet authentication from controls sent to the possessed NPC. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerPlayerPossessionPacketMixin {
    @Shadow public ServerPlayer player;
    @Invoker("hasClientLoaded") protected abstract boolean freakyfriday$hasClientLoaded();

    /**
     * The connection's second-phase player tick normally calls
     * ServerPlayer.doTick() on the authenticated account. The account is
     * intentionally absent from the world during possession, so simulate the
     * displaced NPC mind's independent surrogate body instead.
     *
     * Only the doTick invocation is redirected. tickPlayer keeps its normal
     * connection-side reset/validation bracket on the off-world account; the
     * Player/ LivingEntity physics, inventory item ticks, hunger and NPC
     * controller dispatch run on the surrogate.
     */
    @Redirect(
        method = "tickPlayer",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;doTick()V")
    )
    private void freakyfriday$simulateSurrogateBody(ServerPlayer account) {
        if (!PlayerPossessionState.isActive(account)) {
            account.doTick();
            return;
        }

        ServerPlayer surrogate = PlayerPossessionState.bodyForPlayer(account.getUUID());
        if (surrogate == null) {
            account.doTick();
            return;
        }

        PlayerPossessionState.validateOrEnd(surrogate);
        if (!PlayerPossessionState.isActive(account)
                || PlayerPossessionState.bodyForPlayer(account.getUUID()) != surrogate) {
            account.doTick();
            return;
        }
        if (surrogate.isRemoved() || !surrogate.isAlive()) return;

        surrogate.doTick();
    }


    private void freakyfriday$runActionAtNpcBody(Object packet, Operation<Void> original) {
        Mob physicalNpcBody = PlayerPossessionState.npcBodyForPlayer(this.player);
        if (physicalNpcBody == null) {
            original.call(packet);
            return;
        }
        PlayerPossessionState.syncInventoryToAccount(this.player);
        try (MindBodyContext.Scope ignored = MindBodyContext.bind(this.player, physicalNpcBody)) {
            original.call(packet);
        } finally {
            PlayerPossessionState.syncInventoryFromAccount(this.player);
            PlayerPossessionState.syncInventoryToAccount(this.player);
        }
    }



    // Keep account identity and inventory on ServerPlayer, but perform native
    // packet validation and positional work from the NPC physical body.
    @WrapMethod(method = "handleAttack")
    private void freakyfriday$attackWithNpcBody(ServerboundAttackPacket packet, Operation<Void> original) {
        if (!PlayerPossessionState.isActive(this.player)) { original.call(packet); return; }
        Mob body = PlayerPossessionState.npcBodyForPlayer(this.player);
        if (body == null) return;
        PacketUtils.ensureRunningOnSameThread(packet,
            (ServerGamePacketListenerImpl) (Object) this, this.player.level());
        if (!this.freakyfriday$hasClientLoaded()) return;
        this.player.resetLastActionTime();
        net.minecraft.world.entity.Entity target =
            ((ServerLevel) body.level()).getEntityOrPart(packet.entityId());
        if (target == null || !((ServerLevel) body.level()).getWorldBorder()
                .isWithinBounds(target.blockPosition())) return;
        PlayerPossessionState.syncInventoryFromAccount(this.player);
        PlayerBodyActions.attack(body, target);
        PlayerPossessionState.syncInventoryToAccount(this.player);
    }

    @WrapMethod(method = "handleContainerClick")
    private void freakyfriday$containerClickAtMobBody(
            ServerboundContainerClickPacket packet, Operation<Void> original) {
        if (!PlayerPossessionState.isActive(this.player)) { original.call(packet); return; }
        freakyfriday$runActionAtNpcBody(packet, original);
    }

    @WrapMethod(method = "handleInteract")
    private void freakyfriday$interactAtNpcBody(ServerboundInteractPacket packet, Operation<Void> original) {
        if (!PlayerPossessionState.isActive(this.player)) {
            PacketUtils.ensureRunningOnSameThread(packet,
                (ServerGamePacketListenerImpl) (Object) this, this.player.level());
            if (!this.freakyfriday$hasClientLoaded()) {
                original.call(packet);
                return;
            }

            ServerLevel serverLevel = (ServerLevel) this.player.level();
            net.minecraft.world.entity.Entity target =
                serverLevel.getEntityOrPart(packet.entityId());
            boolean holdingBook = this.player.getItemInHand(packet.hand())
                .is(dev.freakyfriday.FreakyFriday.BOOK.get());
            if (Boolean.getBoolean("freakyfriday.ci.bookInteractionTrace")) {
                System.out.println("[FFBOOK] handleInteract packet player=" + this.player.getUUID()
                    + " entityId=" + packet.entityId()
                    + " targetUuid=" + (target == null ? "null" : target.getUUID())
                    + " targetClass=" + (target == null ? "null" : target.getClass().getName())
                    + " hand=" + packet.hand()
                    + " heldBook=" + holdingBook
                    + " position=" + this.player.position()
                    + " targetPosition=" + (target == null ? "null" : target.position())
                    + " distance=" + (target == null ? -1 : this.player.distanceToSqr(target)));
            }

            // In 26.2 the vanilla server packet reaches handleInteract, but the
            // NeoForge EntityInteract event and Item#interactLivingEntity callback
            // are not guaranteed to run for this packet path. Consume book
            // selection here, after vanilla's exact entity, world-border and
            // interaction-range validation, so the authenticated server account
            // is always the authority and vanilla mob interactions cannot win.
            if (holdingBook && target instanceof net.minecraft.world.entity.LivingEntity living
                    && serverLevel.getWorldBorder().isWithinBounds(target.blockPosition())
                    && this.player.isWithinEntityInteractionRange(target.getBoundingBox(), 3.0D)) {
                this.player.resetLastActionTime();
                dev.freakyfriday.mind.MindSwapSessions.selectFromInteraction(this.player, living);
                if (Boolean.getBoolean("freakyfriday.ci.bookInteractionTrace")) {
                    System.out.println("[FFBOOK] handleInteract selected target="
                        + target.getType() + "/" + target.getUUID()
                        + " account=" + this.player.getUUID());
                }
                return;
            }
            original.call(packet);
            return;
        }
        freakyfriday$runActionAtNpcBody(packet, original);
    }

    @WrapMethod(method = "handlePlayerAction")
    private void freakyfriday$playerActionAtNpcBody(ServerboundPlayerActionPacket packet, Operation<Void> original) {
        if (!PlayerPossessionState.isActive(this.player)) { original.call(packet); return; }
        Mob body = PlayerPossessionState.npcBodyForPlayer(this.player);
        if (body == null) return;
        PacketUtils.ensureRunningOnSameThread(packet, (ServerGamePacketListenerImpl) (Object) this, this.player.level());
        if (!this.freakyfriday$hasClientLoaded()) return;

        ServerboundPlayerActionPacket.Action action = packet.getAction();
        if (action == ServerboundPlayerActionPacket.Action.DROP_ITEM
                || action == ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS) {
            this.player.resetLastActionTime();
            PlayerPossessionState.syncInventoryFromAccount(this.player);
            PlayerBodyActions.dropMainHand(body,
                action == ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS);
            PlayerPossessionState.syncInventoryToAccount(this.player);
            return;
        }

        try (MindBodyContext.Scope ignored = MindBodyContext.bind(this.player, body)) {
            original.call(packet);
        }
    }

    @WrapMethod(method = "handleUseItemOn")
    private void freakyfriday$useItemOnAtNpcBody(ServerboundUseItemOnPacket packet, Operation<Void> original) {
        if (!PlayerPossessionState.isActive(this.player)) { original.call(packet); return; }
        freakyfriday$runActionAtNpcBody(packet, original);
    }

    @WrapMethod(method = "handleUseItem")
    private void freakyfriday$useItemAtNpcBody(ServerboundUseItemPacket packet, Operation<Void> original) {
        if (!PlayerPossessionState.isActive(this.player)) { original.call(packet); return; }
        freakyfriday$runActionAtNpcBody(packet, original);
    }

    @WrapMethod(method = "handlePlayerCommand")
    private void freakyfriday$playerCommandAtNpcBody(ServerboundPlayerCommandPacket packet, Operation<Void> original) {
        if (!PlayerPossessionState.isActive(this.player)) { original.call(packet); return; }
        freakyfriday$runActionAtNpcBody(packet, original);
    }

    @WrapMethod(method = "handleAnimate")
    private void freakyfriday$swingAtNpcBody(ServerboundSwingPacket packet, Operation<Void> original) {
        if (!PlayerPossessionState.isActive(this.player)) { original.call(packet); return; }
        freakyfriday$runActionAtNpcBody(packet, original);
    }

    @Inject(method = "handlePlayerInput", at = @At("TAIL"))
    private void freakyfriday$captureNpcInput(ServerboundPlayerInputPacket packet, CallbackInfo callback) {
        if (!PlayerPossessionState.isActive(this.player)) return;
        PlayerInputBridge.capture(this.player, packet.input());
        // The account's physical body must not also consume the same WASD input.
        this.player.setLastClientInput(Input.EMPTY);
        this.player.setShiftKeyDown(false);
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void freakyfriday$routeLookOnly(ServerboundMovePlayerPacket packet, CallbackInfo callback) {
        if (!PlayerPossessionState.isActive(this.player)) return;

        // Preserve normal thread affinity before taking over the packet. Client
        // position coordinates are deliberately ignored; they describe the
        // camera target, not the player's separate physical body.
        PacketUtils.ensureRunningOnSameThread(packet,
            (ServerGamePacketListenerImpl) (Object) this, this.player.level());

        if (packet.hasRotation()) {
            float yaw = packet.getYRot(this.player.getYRot());
            float pitch = packet.getXRot(this.player.getXRot());
            if (Float.isFinite(yaw) && Float.isFinite(pitch)) {
                PlayerInputBridge.captureLook(this.player, yaw, pitch);
            }
        }
        this.player.resetLastActionTime();
        callback.cancel();
    }
}
