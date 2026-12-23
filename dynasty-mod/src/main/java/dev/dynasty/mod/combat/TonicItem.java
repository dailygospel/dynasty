package dev.dynasty.mod.combat;

import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** A small flask, emptied in one draught. */
public final class TonicItem extends Item {
    private static final double HEALTH = 45;
    private static final double MANA = 30;
    private static final int PAUSE = 160;

    /** @param properties item properties */
    public TonicItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("dynasty.item.tonic").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.FAIL;
        }
        if (level instanceof ServerLevel s && player instanceof ServerPlayer p) {
            p.heal((float) (HEALTH / Combat.POINTS));
            if (Heroes.of(p) instanceof Hero h && h.isMade()) {
                h.saga().mana(Math.min(h.sheet().maxMana(), h.saga().mana() + MANA));
            }
            Magic.show(s, new SpellFx(SpellFx.Kind.HEAL, "mend", p.getId(), p.position(), 0.6F));
            Magic.sound(s, p.position(), DynastySounds.DRINK, 0.8F);
        }
        player.getCooldowns().addCooldown(stack, PAUSE);
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }
}
