package dev.dynasty.mod.client.combat;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.hud.Notices;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.saga.Meals;
import dev.dynasty.rpg.character.Meal;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;

/** The last meal, beside the bars it adds to, and what the player is told about food. */
final class Larder {
    private static final int SIZE = 14;
    private static final int SECOND = 20;
    private static final int MINUTE = 60 * SECOND;

    /** One press of the button is one meal, however long it is held. */
    private static boolean held;

    private Larder() {
    }

    static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.FOOD_BAR, DynastyMod.id("meal"), g -> draw(g));
        ClientTickEvents.END_CLIENT_TICK.register(client -> held &= client.options.keyUse.isDown());
        UseItemCallback.EVENT.register((player, level, hand) -> {
            Meal m = player instanceof LocalPlayer && Known.sheet().isPresent() ? Meals.of(player.getItemInHand(hand)).orElse(null) : null;
            if (m == null) {
                return InteractionResult.PASS;
            }
            boolean again = held;
            held = true;
            if (Known.saga().hungry(Campaign.rules(), m, level.getGameTime())) {
                return again ? InteractionResult.FAIL : InteractionResult.PASS;
            }
            if (!again) {
                Known.saga().meal(Campaign.rules(), level.getGameTime()).ifPresent(last ->
                        Notices.add(new Topics.Notice("meal_" + last.id(), Line.of("dynasty.notice.meal.full"), Line.of("dynasty.notice.meal.full.text"))));
                Chimes.refuse();
            }
            return InteractionResult.FAIL;
        });
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> Meals.of(stack).ifPresent(m -> {
            int at = Math.min(1, lines.size());
            if (m.stamina() > 0) {
                lines.add(at, Component.translatable("dynasty.meal.stamina", Math.round(m.stamina())).withStyle(ChatFormatting.DARK_AQUA));
            }
            if (m.health() > 0) {
                lines.add(at, Component.translatable("dynasty.meal.health", Math.round(m.health())).withStyle(ChatFormatting.DARK_AQUA));
            }
            lines.add(at, Component.translatable("dynasty.meal.mending", Meals.times(m)).withStyle(ChatFormatting.DARK_AQUA));
            lines.add(at, Component.translatable("dynasty.meal.lasts", m.minutes()).withStyle(ChatFormatting.GRAY));
        }));
    }

    private static void draw(GuiGraphicsExtractor g) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me == null) {
            return;
        }
        long now = me.level().getGameTime();
        Known.saga().meal(Campaign.rules(), now).ifPresent(m -> {
            long left = Known.saga().fed(now);
            int x = g.guiWidth() / 2 + 91 + 5;
            int y = g.guiHeight() - 43;
            // The last half minute is worth a glance.
            float shown = left < 30 * SECOND ? 0.7F + 0.3F * Mth.sin(left * 0.3F) : 1;
            Skin.emblem(g, "meal_" + m.id(), x, y, SIZE, ARGB.color((int) (255 * shown), 0xFFFFFF));
            Component time = left >= MINUTE ? Component.translatable("dynasty.meal.minutes", Mth.positiveCeilDiv((int) left, MINUTE))
                    : Component.translatable("dynasty.meal.seconds", Mth.positiveCeilDiv((int) left, SECOND));
            Skin.text(g, Lettering.SMALL.of(time), x + SIZE + 2, y + 3, left < 30 * SECOND ? Skin.foul() : Skin.PARCHMENT);
        });
    }
}
