package dev.dynasty.mod.saga;

import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Gear;
import dev.dynasty.combat.Grade;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.ArmourItem;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.holding.Ledger;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.work.Smithing;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.sim.StrategicCommand;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Where gear is made better, and where pieces with a history come from. */
public final class Forge {
    /** Remembered as long as the splinters of the crown lie on Corvane's table. */
    static final String OWED = "forge_owed";
    private static final String SLOT = "slot:";
    /** Share of the usual price in a smithy of one's own. */
    private static final double OWN = 0.6;
    /** Share of the price that a master saves by doing half of the work themselves. */
    private static final double HELP = 0.3;
    /** How much practice it is to make something Fine, Superb and a Masterwork, for each piece of metal in it. */
    private static final double[] TEACHES = {0, 20, 90, 120};
    /** What is worn and held comes first: helmet, suit, shield; then everything in the bags. */
    private static final int[] ORDER = IntStream.concat(IntStream.of(39, 38, Inventory.SLOT_OFFHAND), IntStream.range(0, Inventory.INVENTORY_SIZE)).toArray();

    private Forge() {
    }

    // ---- pieces with a history

    /**
     * @param id name in {@code smithing.json}
     * @return the piece
     */
    public static ItemStack storied(String id) {
        Smithing.Storied s = Campaign.rules().smithing().storied().get(id);
        ItemStack stack = Make.set(Hero.stack(s.item()), s.grade());
        stack.set(DataComponents.ITEM_NAME, Component.translatableWithFallback("dynasty.storied." + id, s.title()));
        stack.set(DataComponents.LORE, new ItemLore(List.of(Component.translatableWithFallback("dynasty.storied." + id + ".text", s.text()))));
        return stack;
    }

    static void award(Hero hero, String id) {
        Smithing.Storied s = Campaign.rules().smithing().storied().get(id);
        ItemStack stack = storied(id);
        Line name = name(stack);
        hero.give(stack);
        hero.notice("triumph", name, Line.fill("dynasty.storied." + id + ".text", s.text(), Map.of()));
    }

    // ---- the counter

    static Line name(ItemStack stack) {
        if (Make.isStoried(stack) && stack.getItemName().getContents() instanceof TranslatableContents t) {
            return Line.fill(t.getKey(), t.getFallback() == null ? "" : t.getFallback(), Map.of());
        }
        String plain = stack.getItem().getDescriptionId();
        Grade g = Make.of(stack);
        return g == Grade.PLAIN ? Line.of(plain) : Line.of("dynasty.grade." + g.key() + ".name", "@" + plain);
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** What the next grade of a piece takes. Whoever has a smithy of their own pays for the work alone, and nothing is lost on the way to the anvil. */
    private static Optional<Smithing.Work> work(Hero hero, SettlementId town, ItemStack stack) {
        boolean own = Ledger.hasSmithy(hero, town);
        var rules = Campaign.rules();
        int less = (own ? 1 : 0) + (int) hero.sheet().boon(rules, Boon.SPARING, Skill.SMITHING);
        double share = (own ? OWN : 1) * (1 - hero.sheet().boon(rules, Boon.BARGAIN, Skill.SMITHING)) * (1 - HELP * hero.sheet().get(Skill.SMITHING) / Skill.MOST);
        int trust = (int) hero.sheet().boon(rules, Boon.TRUST);
        return rules.smithing().work(id(stack), Make.of(stack)).map(x -> new Smithing.Work(x.to(), x.material(), Math.max(1, x.count() - less),
                Rank.values()[Math.max(0, x.rank().ordinal() - trust)], Math.round(x.price() * share)));
    }

    /** @return one row for each piece they carry that a smith can work on */
    static List<Topics.Row> rows(Hero hero, SettlementId town) {
        List<Topics.Row> rows = new ArrayList<>();
        for (int slot : ORDER) {
            ItemStack stack = hero.player().getInventory().getItem(slot);
            if (stack.isEmpty() || !Campaign.rules().smithing().pieces().containsKey(id(stack))) {
                continue;
            }
            Smithing.Work w = work(hero, town, stack).orElse(null);
            if (w == null) {
                rows.add(new Topics.Row(SLOT + slot, name(stack), Line.of("dynasty.forge.best"), 1, 0, 0, 100, false));
                continue;
            }
            int metal = hero.count(w.material(), 0);
            long price = Counters.charmed(hero, w.price());
            String no = w.refusal(hero.saga().rank(), metal, Long.MAX_VALUE);
            Line needs = no.equals("rank") ? Line.of("dynasty.forge.rank", "@dynasty.rank." + w.rank().key())
                    : Line.of("dynasty.forge.metal", w.count(), "@" + Hero.stack(w.material()).getItem().getDescriptionId(), metal);
            rows.add(new Topics.Row(SLOT + slot, name(stack), Line.of("dynasty.forge.text", "@dynasty.grade." + w.to().key(), gain(stack, w.to()).nested(), needs.nested()),
                    1, price, 0, 100, no.isEmpty()));
        }
        return rows;
    }

    /** @return one row for each piece they carry that is as good as hands can make it */
    static List<Topics.Row> masterworks(Hero hero) {
        List<Topics.Row> rows = new ArrayList<>();
        boolean owed = hero.saga().flags().contains(OWED);
        for (int slot : ORDER) {
            ItemStack stack = hero.player().getInventory().getItem(slot);
            if (!stack.isEmpty() && Campaign.rules().smithing().pieces().containsKey(id(stack)) && Make.of(stack) == (owed ? Grade.MASTERWORK : Grade.CROWNFORGED)) {
                rows.add(new Topics.Row(SLOT + slot, name(stack), owed ? Line.of("dynasty.crownforge.text", gain(stack, Grade.CROWNFORGED).nested()) : Line.of("dynasty.crownforge.done"), 1, 0, 0, 100, owed));
            }
        }
        return rows;
    }

    /**
     * Works the splinters of the Crown of Ley into a Masterwork. There are enough of them for one piece and no other.
     *
     * @param hero whose piece
     * @param what row of the counter
     * @return whether it was done
     */
    static boolean crown(Hero hero, String what) {
        Inventory bags = hero.player().getInventory();
        if (masterworks(hero).stream().noneMatch(r -> r.open() && r.id().equals(what)) || !hero.saga().flags().remove(OWED)) {
            return false;
        }
        ItemStack stack = bags.getItem(Integer.parseInt(what.substring(SLOT.length())));
        Make.set(stack, Grade.CROWNFORGED);
        bags.setChanged();
        ServerPlayer p = hero.player();
        Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.INSCRIBE, "star", p.getId(), p.position().add(p.getLookAngle().scale(1.6)).add(0, 1.2, 0), 2));
        Magic.sound(hero.campaign().level(), p.position(), DynastySounds.CROWN, 1);
        hero.notice("triumph", name(stack), Line.of("dynasty.notice.forged.crownforged"));
        return true;
    }

    /** What a piece does now, and what it will do. */
    private static Line gain(ItemStack stack, Grade to) {
        ItemStack next = Make.set(stack.copy(), to);
        return switch (stack.getItem()) {
            case WeaponItem w -> Line.of("dynasty.forge.blows", Math.round(w.weapon(stack).damage().total()), Math.round(w.weapon(next).damage().total()));
            case ShieldItem s -> Line.of("dynasty.forge.stability", Math.round(s.guard(stack).stability() * 100), Math.round(s.guard(next).stability() * 100));
            case ArmourItem a -> Line.of("dynasty.forge.cuts", cuts(a, stack), cuts(a, next));
            default -> Line.NONE;
        };
    }

    private static long cuts(ArmourItem a, ItemStack stack) {
        Optional<Gear.Piece> p = Optional.of(a.piece(stack));
        return Math.round(100 * Gear.worn(Combat.content().armour("none"), a.isHelmet() ? Optional.empty() : p, a.isHelmet() ? p : Optional.empty()).resistance(DamageType.SLASH));
    }

    /**
     * Makes a piece one grade better, if the smith is willing.
     *
     * @param hero whose piece
     * @param what row of the counter
     * @param town where
     * @return whether it was done
     */
    static boolean better(Hero hero, String what, SettlementId town) {
        Inventory bags = hero.player().getInventory();
        int slot = what.matches(SLOT + "\\d{1,2}") ? Integer.parseInt(what.substring(SLOT.length())) : -1;
        if (IntStream.of(ORDER).noneMatch(s -> s == slot)) {
            return false;
        }
        ItemStack stack = bags.getItem(slot);
        Smithing.Work w = stack.isEmpty() ? null : work(hero, town, stack).orElse(null);
        if (w == null) {
            return false;
        }
        long price = Counters.charmed(hero, w.price());
        if (!w.refusal(hero.saga().rank(), hero.count(w.material(), 0), Long.MAX_VALUE).isEmpty() || !hero.sheet().pay(-price)) {
            return false;
        }
        hero.count(w.material(), w.count());
        hero.campaign().sim().apply(new StrategicCommand.Spend(town, price));
        Make.set(stack, w.to());
        bags.setChanged();
        hero.practise(Skill.SMITHING, TEACHES[w.to().ordinal()] * w.count());
        hero.notice("forged", name(stack), Line.of("dynasty.notice.forged." + w.to().key()));
        return true;
    }
}
