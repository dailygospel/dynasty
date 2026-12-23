package dev.dynasty.mod.saga;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.net.Line;
import dev.dynasty.rpg.character.Meal;
import java.util.Optional;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** Eating. Hunger does not exist; a meal makes whoever has had one a little hardier for a while. */
public final class Meals {
    private static final Identifier HARDY = DynastyMod.id("meal");

    private Meals() {
    }

    static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> {
            Meal m = of(player.getItemInHand(hand)).orElse(null);
            if (m == null || !(player instanceof ServerPlayer p) || !(Heroes.of(p) instanceof Hero h) || !h.isMade() || h.saga().hungry(Campaign.rules(), m, now(h))) {
                return InteractionResult.PASS;
            }
            return InteractionResult.FAIL;
        });
    }

    /**
     * @param stack anything
     * @return the meal it makes; empty if nobody would eat it
     */
    public static Optional<Meal> of(ItemStack stack) {
        return stack.has(DataComponents.FOOD) ? Optional.of(Campaign.rules().meal(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) : Optional.empty();
    }

    /**
     * @param m a meal
     * @return in a sentence, what it does
     */
    public static Line effect(Meal m) {
        return told("dynasty.meal.effect.", m);
    }

    private static Line told(String where, Meal m) {
        String kind = m.health() > 0 && m.stamina() > 0 ? "both" : m.health() > 0 ? "health" : m.stamina() > 0 ? "stamina" : "mending";
        return Line.of(where + kind, m.minutes(), times(m), Math.round(m.health()), Math.round(m.stamina()));
    }

    /**
     * @param m a meal
     * @return how many times as fast wounds close, without needless digits
     */
    public static String times(Meal m) {
        return m.mending() == Math.rint(m.mending()) ? Integer.toString((int) m.mending()) : Double.toString(m.mending());
    }

    /**
     * Somebody has swallowed the last bite.
     *
     * @param p who
     * @param stack what they ate
     */
    public static void eaten(ServerPlayer p, ItemStack stack) {
        if (Heroes.of(p) instanceof Hero h && h.isMade()) {
            of(stack).ifPresent(m -> {
                h.saga().eat(m, now(h));
                settle(h);
                h.notice("meal_" + m.id(), Line.of("dynasty.notice.meal", "@" + stack.getItem().getDescriptionId()), told("dynasty.notice.meal.", m));
                h.sync();
            });
        }
    }

    /** Brings the body in line with the last meal. What a meal adds is there at once. */
    static void settle(Hero h) {
        ServerPlayer p = h.player();
        var health = p.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) {
            return;
        }
        double more = now(h, m -> m.health() / Combat.POINTS);
        double before = health.getModifier(HARDY) instanceof AttributeModifier old ? old.amount() : 0;
        if (more == before) {
            return;
        }
        if (more > 0) {
            // Saved with the body, or a full bar would be cut down to the ordinary when the world is loaded.
            health.addOrReplacePermanentModifier(new AttributeModifier(HARDY, more, AttributeModifier.Operation.ADD_VALUE));
        } else {
            health.removeModifier(HARDY);
        }
        if (more > before && p.isAlive()) {
            p.heal((float) (more - before));
        }
        p.setHealth(Math.min(p.getHealth(), p.getMaxHealth()));
    }

    /** Lets a tick pass: sooner or later every meal is used up. */
    static void tick(Hero h) {
        if (h.saga().fed(now(h)) == 0 && h.saga().digest()) {
            settle(h);
            h.notice("meal_morsel", Line.of("dynasty.notice.meal.over"), Line.NONE);
        }
    }

    /** Nothing is left of the last meal. */
    static void forget(Hero h) {
        h.saga().digest();
        settle(h);
    }

    static double now(Hero h, java.util.function.ToDoubleFunction<Meal> what) {
        return h.saga().meal(Campaign.rules(), now(h)).map(what::applyAsDouble).orElse(0.0);
    }

    private static long now(Hero h) {
        return h.campaign().level().getGameTime();
    }
}
