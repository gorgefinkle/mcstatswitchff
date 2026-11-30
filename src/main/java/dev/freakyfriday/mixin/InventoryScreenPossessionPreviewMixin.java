package dev.freakyfriday.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Render the currently controlled Mob in the inventory portrait, not LocalPlayer. */
@Mixin(InventoryScreen.class)
abstract class InventoryScreenPossessionPreviewMixin {
    @ModifyArg(
        method = "extractRenderState",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V"),
        index = 9,
        require = 0
    )
    private LivingEntity freakyfriday$renderControlledMob(LivingEntity original) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return original;
        Entity camera = minecraft.getCameraEntity();
        if (camera instanceof LivingEntity living && camera != minecraft.player)
            return living;
        return original;
    }
}
