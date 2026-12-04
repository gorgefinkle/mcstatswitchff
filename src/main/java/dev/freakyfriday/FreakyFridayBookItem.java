package dev.freakyfriday;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class FreakyFridayBookItem extends Item {
    private static final Logger LOGGER = LogUtils.getLogger();

    public FreakyFridayBookItem(Properties properties) { super(properties); }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (Boolean.getBoolean("freakyfriday.ci.bookInteractionTrace")) {
            LOGGER.info("FFBOOK item.interactLivingEntity side={} player={} playerClass={} target={} targetUuid={} hand={} stack={}",
                player.level().isClientSide() ? "client" : "server",
                player.getGameProfile().getName(), player.getClass().getName(),
                target.getType(), target.getUUID(), hand, stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            dev.freakyfriday.mind.MindSwapSessions.selectFromInteraction(serverPlayer, target);
        }
        return InteractionResult.SUCCESS;
    }
}
