package dev.freakyfriday.mixin;

import com.mojang.logging.LogUtils;
import com.mojang.realmsclient.client.RealmsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.quickplay.QuickPlay;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CI-only trace for entry into Minecraft's normal Quick Play dispatcher. */
@Mixin(QuickPlay.class)
abstract class QuickPlayConnectProbeMixin {
    private static final Logger FREAKYFRIDAY$LOGGER = LogUtils.getLogger();

    @Inject(method = "connect", at = @At("HEAD"))
    private static void freakyfriday$traceQuickPlayConnect(
            Minecraft minecraft,
            GameConfig.QuickPlayVariant variant,
            RealmsClient realmsClient,
            CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;

        String serverAddress = variant instanceof GameConfig.QuickPlayMultiplayerData multiplayer
            ? multiplayer.serverAddress()
            : "<not-multiplayer>";
        FREAKYFRIDAY$LOGGER.info(
            "[FreakyFriday CI] QuickPlay.connect enabled={} variant={} serverAddress={}",
            variant.isEnabled(), variant.getClass().getName(), serverAddress);
    }
}
