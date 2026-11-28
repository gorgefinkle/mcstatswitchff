package dev.freakyfriday.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The 26.2 HUD asks for a camera Player and returns early when the camera is a
 * Mob, which removes the entire health row. Keep a valid LocalPlayer for the
 * HUD's Player-typed layout methods, but source the health values from the
 * actual camera LivingEntity while Freaky Friday has placed the camera there.
 */
@Mixin(InGameHud.class)
abstract class HudPossessionHealthMixin {
    private static LivingEntity freakyfriday$cameraLivingBody() {
        Entity camera = Minecraft.getInstance().getCameraEntity();
        return camera instanceof LivingEntity living ? living : null;
    }

    @Redirect(method = "extractPlayerHealth",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/hud/InGameHud;getCameraPlayer()Lnet/minecraft/world/entity/player/Player;"))
    private Player freakyfriday$keepHealthHudForMobCamera(InGameHud hud) {
        Minecraft minecraft = Minecraft.getInstance();
        Entity camera = minecraft.getCameraEntity();
        if (camera instanceof Player cameraPlayer) return cameraPlayer;
        if (camera instanceof LivingEntity && minecraft.player != null) return minecraft.player;
        return null;
    }

    @Redirect(method = {"extractPlayerHealth", "extractHearts"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getHealth()F"),
        require = 0)
    private float freakyfriday$cameraBodyHealth(LivingEntity receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getHealth() : receiver.getHealth();
    }

    @Redirect(method = {"extractPlayerHealth", "extractHearts"},
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getHealth()F"),
        require = 0)
    private float freakyfriday$cameraPlayerHealth(Player receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getHealth() : receiver.getHealth();
    }

    @Redirect(method = "extractPlayerHealth",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getAttributeValue(Lnet/minecraft/core/Holder;)D"),
        require = 0)
    private double freakyfriday$cameraBodyAttributes(
            LivingEntity receiver, Holder<Attribute> attribute) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        if (cameraBody != null && attribute == Attributes.MAX_HEALTH)
            return cameraBody.getAttributeValue(attribute);
        return receiver.getAttributeValue(attribute);
    }

    @Redirect(method = "extractPlayerHealth",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getAttributeValue(Lnet/minecraft/core/Holder;)D"),
        require = 0)
    private double freakyfriday$cameraPlayerAttributes(
            Player receiver, Holder<Attribute> attribute) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        if (cameraBody != null && attribute == Attributes.MAX_HEALTH)
            return cameraBody.getAttributeValue(attribute);
        return receiver.getAttributeValue(attribute);
    }

    @Redirect(method = "extractPlayerHealth",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getAbsorptionAmount()F"),
        require = 0)
    private float freakyfriday$cameraBodyAbsorption(LivingEntity receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getAbsorptionAmount() : receiver.getAbsorptionAmount();
    }

    @Redirect(method = "extractPlayerHealth",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getAbsorptionAmount()F"),
        require = 0)
    private float freakyfriday$cameraPlayerAbsorption(Player receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getAbsorptionAmount() : receiver.getAbsorptionAmount();
    }

    @Redirect(method = "extractArmor",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getArmorValue()I"),
        require = 0)
    private static int freakyfriday$cameraBodyArmor(LivingEntity receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getArmorValue() : receiver.getArmorValue();
    }

    @Redirect(method = "extractArmor",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getArmorValue()I"),
        require = 0)
    private static int freakyfriday$cameraPlayerArmor(Player receiver) {
        LivingEntity cameraBody = freakyfriday$cameraLivingBody();
        return cameraBody != null ? cameraBody.getArmorValue() : receiver.getArmorValue();
    }
}
