package dev.freakyfriday.mixin;

import com.mojang.logging.LogUtils;
import net.minecraft.client.GameLoadCookie;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CI-only trace for the point at which Minecraft completes its initial resource load. */
@Mixin(Minecraft.class)
abstract class ClientGameLoadProbeMixin {
    private static final Logger FREAKYFRIDAY$LOGGER = LogUtils.getLogger();

    @Inject(method = "onGameLoadFinished", at = @At("HEAD"))
    private void freakyfriday$traceQuickPlayState(GameLoadCookie cookie, CallbackInfo callback) {
        if (!Boolean.getBoolean("freakyfriday.ci.connectedClientTest")) return;

        GameConfig.QuickPlayVariant variant = cookie.quickPlayData().variant();
        String serverAddress = variant instanceof GameConfig.QuickPlayMultiplayerData multiplayer
            ? multiplayer.serverAddress()
            : "<not-multiplayer>";
        FREAKYFRIDAY$LOGGER.info(
            "[FreakyFriday CI] onGameLoadFinished quickPlayEnabled={} variant={} serverAddress={}",
            variant.isEnabled(), variant.getClass().getName(), serverAddress);
    }
}
