package dev.freakyfriday.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Preserve the LocalPlayer-shaped HUD context while viewing a possessed Mob,
 * then source the health and armor values from the actual camera body.
 *
 * In 26.2 Hud.extractPlayerHealth delegates to extractHealthLevel and
 * extractArmorLevel; getCameraPlayer is called inside those methods (and the
 * food, air and hotbar extraction paths), not inside extractPlayerHealth.
 */
@Mixin(targets = "net.minecraft.client.gui.Hud")
abstract class HudPossessionHealthMixin {
    private static LivingEntity freakyfriday$cameraLivingBody() {
        Entity camera = Minecraft.getInstance().getCameraEntity();
        return camera instanceof LivingEntity living ? living : null;
    }

    /**
     * getCameraPlayer() is shared across all 26.2 HUD extraction methods.
     * Returning the authenticated player preserves inventory and other
     * Player-specific UI while the camera is a Mob.
     */
    @Inject(method = "getCameraPlayer", at = @At("RETURN"), cancellable = true)
    private void freakyfriday$keepPlayerHudForMobCamera(
            CallbackInfoReturnable<Player> callback) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity camera = minecraft.getCameraEntity();
        if (camera instanceof LivingEntity && !(camera instanceof Player)
                && minecraft.player != null) {
            callback.setReturnValue(minecraft.player);
        }
    }

    @Redirect(method = "extractHealthLevel",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getHealth()F"))
    private float freakyfriday$cameraPlayerHealth(Player receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getHealth() : receiver.getHealth();
    }

    @Redirect(method = "extractHealthLevel",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double freakyfriday$cameraPlayerAttributes(
            Player receiver, Holder<Attribute> attribute) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        if (cameraBody != null && attribute == Attributes.MAX_HEALTH) {
            return cameraBody.getAttributeValue(attribute);
        }
        return receiver.getAttributeValue(attribute);
    }

    @Redirect(method = "extractHealthLevel",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getAbsorptionAmount()F"))
    private float freakyfriday$cameraPlayerAbsorption(Player receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getAbsorptionAmount() : receiver.getAbsorptionAmount();
    }

    @Redirect(method = {"extractArmorLevel", "extractArmor"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getArmorValue()I"))
    private static int freakyfriday$cameraPlayerArmor(Player receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getArmorValue() : receiver.getArmorValue();
    }
}
