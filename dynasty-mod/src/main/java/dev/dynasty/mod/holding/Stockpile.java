package dev.dynasty.mod.holding;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.sim.HoldingCommand;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What a holding keeps for its builders, and what a player can add to it. Nothing comes out again except as a building, and
 * a building never yields more, taken apart, than went into it.
 */
final class Stockpile {
    /** Everything builders use. */
    static final List<String> GOODS = List.of("timber", "stone", "tools", "cloth", "weapons");

    /** How many of an item make up one cartload. */
    private record Rate(String good, int items, Predicate<ItemStack> is) {
    }

    private static final List<Rate> RATES = List.of(new Rate("timber", 16, s -> s.is(ItemTags.LOGS)), new Rate("timber", 64, s -> s.is(ItemTags.PLANKS)),
            new Rate("stone", 32, s -> s.is(Items.COBBLESTONE) || s.is(Items.STONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.ANDESITE) || s.is(Items.GRANITE) || s.is(Items.DIORITE)));

    private Stockpile() {
    }

    private static int count(Hero hero, Rate r, int remove) {
        return hero.player().getInventory().clearOrCountMatchingItems(r.is, remove == 0, remove, hero.player().inventoryMenu.getCraftSlots());
    }

    /** Units in the player's packs that no work on their list is waiting for. */
    private static int packed(Hero hero, String good) {
        int owed = hero.saga().contracts().stream().filter(w -> w.kind() == Contract.Kind.DELIVER && !w.good().isEmpty() && DynastyId.parse(w.good()).path().equals(good)).mapToInt(Contract::units).sum();
        return Math.max(0, hero.saga().pack().getOrDefault(good, 0) - owed);
    }

    static List<Topics.Store> rows(Hero hero, Estate e) {
        var content = hero.campaign().sim().content();
        return GOODS.stream().map(g -> {
            var good = content.good(DynastyId.parse("dynasty:" + g)).orElseThrow();
            int can = packed(hero, g) + RATES.stream().filter(r -> r.good.equals(g)).mapToInt(r -> count(hero, r, 0) / r.items).sum();
            return new Topics.Store(g, e == null ? 0 : (int) e.stores().get(good), can);
        }).toList();
    }

    /**
     * Puts everything of one kind that the player has with them into the stores.
     *
     * @param hero whose
     * @param at holding
     * @param good which
     * @return how many cartloads that made
     */
    static int store(Hero hero, SettlementId at, String good) {
        if (!GOODS.contains(good)) {
            throw new IllegalArgumentException(good);
        }
        int units = packed(hero, good);
        if (units > 0) {
            hero.saga().load(good, -units);
        }
        for (Rate r : RATES) {
            if (r.good.equals(good)) {
                int n = count(hero, r, 0) / r.items;
                if (n > 0) {
                    count(hero, r, n * r.items);
                    units += n;
                }
            }
        }
        if (units > 0) {
            Campaign c = hero.campaign();
            c.sim().apply(new HoldingCommand.Store(at, DynastyId.parse("dynasty:" + good), units));
        }
        return units;
    }
}
