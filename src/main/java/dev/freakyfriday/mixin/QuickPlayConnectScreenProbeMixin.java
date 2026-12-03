package dev.freakyfriday.mixin;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CI-only trace for the actual multiplayer connection-screen handoff. */
@Mixin(ConnectScreen.class)
abstract class QuickPlayConnectScreenProbeMixin {
    private static final Logger FREAKYFRIDAY$LOGGER = LogUtils.getLogger();

    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void freakyfriday$traceStartConnecting(
            Screen parent,
            Minecraft minecraft,
            ServerAddress address,
            ServerData server,
            boolean quickPlay,
            TransferState transferState,
            CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;

        FREAKYFRIDAY$LOGGER.info(
            "[FreakyFriday CI] ConnectScreen.startConnecting address={} quickPlay={}",
            address, quickPlay);
    }
}
