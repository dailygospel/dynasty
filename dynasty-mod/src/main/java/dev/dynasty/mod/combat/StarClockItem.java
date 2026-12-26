package dev.dynasty.mod.combat;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Shows where sun and moon stand, also under the ground. Whoever studies it learns how long the light or the dark will last. */
public final class StarClockItem extends Item {
    private static final int PAUSE = 60;
    private static final int HOUR = 60;

    /** @param properties item properties */
    public StarClockItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("dynasty.item.star_clock").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer p && Heroes.of(p) instanceof Hero h && h.isMade()) {
            Campaign c = h.campaign();
            boolean night = c.isNight();
            int left = Math.floorMod((night ? Campaign.DAWN : Campaign.DUSK) - c.minute(), Campaign.MINUTES);
            String when = "dynasty.clock." + (night ? "dawn" : "dusk");
            h.notice("clock", Line.of("dynasty.clock." + (night ? "night" : "day")),
                    left < HOUR * 3 / 2 ? Line.of(when + ".soon") : Line.of(when, Math.round((float) left / HOUR)));
        }
        player.getCooldowns().addCooldown(stack, PAUSE);
        return InteractionResult.SUCCESS;
    }
}
