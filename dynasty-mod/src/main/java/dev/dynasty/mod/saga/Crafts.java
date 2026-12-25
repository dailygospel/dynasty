package dev.dynasty.mod.saga;

import dev.dynasty.combat.Grade;
import dev.dynasty.content.Good;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.Enchanted;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.holding.Ledger;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.work.Enchantment;
import dev.dynasty.rpg.work.Smithing;
import dev.dynasty.rpg.work.Toil;
import dev.dynasty.strategy.economy.Counter;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.sim.StrategicCommand;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Work with one's own hands: a day at an anvil or at an enchanter's table, and magic laid on Masterwork gear. */
final class Crafts {
    static final String TOIL = "toil:";
    static final String LAY = "enchant:";
    /** What somebody has to be before a magister puts such things into their hands. */
    private static final Rank RANK = Rank.LORD;
    /** Share of the usual price at a table of one's own. */
    private static final double OWN = 0.6;
    /** Share of the gain that whoever owns the workshop keeps. */
    private static final double RENT = 0.5;
    /** How much practice an enchantment is, apart from what it needs. */
    private static final double LAID = 60;
    private static final String CRYSTAL = "ley_crystal";
    /** What a magister asks for a crystal out of their own drawer, as a share of the usual price. Few markets ever see one. */
    private static final double DRAWER = 1.25;
    /** Aether that does the work of one crystal in a tower of one's own. */
    private static final int AETHER = 5;

    private Crafts() {
    }

    private static double boon(Hero hero, Boon b, Skill s) {
        return hero.sheet().boon(Campaign.rules(), b, s);
    }

    private static Good good(Hero hero, String path) {
        return hero.campaign().sim().content().good(DynastyId.parse("dynasty:" + path)).orElseThrow();
    }

    /** Whether the workshop is the player's own, so that nobody else takes a share. */
    private static boolean own(Hero hero, Skill skill, SettlementId town) {
        return skill == Skill.SMITHING ? Ledger.hasSmithy(hero, town) : Ledger.hasTower(hero, town);
    }

    /**
     * What a town can give for a piece of work.
     *
     * @param market units out of the market
     * @param pence what all of it costs
     * @param enough whether that is all it takes
     */
    private record Supply(int market, long pence, boolean enough) {
    }

    private static Supply supply(Hero hero, SettlementId town, String good, int units) {
        Good g = good(hero, good);
        Counter.Deal d = Counter.buy(hero.campaign().settlement(town), g, units);
        int rest = units - d.units();
        return new Supply(d.units(), d.pence() + (good.equals(CRYSTAL) ? Math.round(rest * g.basePrice() * DRAWER) : 0), rest == 0 || good.equals(CRYSTAL));
    }

    /** Takes from the market what it has of it. The drawer never runs dry, but its coin leaves the town with the next crate. */
    private static void take(Hero hero, SettlementId town, String good, int units) {
        int market = supply(hero, town, good, units).market();
        if (market > 0) {
            hero.campaign().sim().apply(new StrategicCommand.Buy(town, good(hero, good).id(), market, Long.MAX_VALUE));
        }
    }

    // ---- a day's work

    /**
     * What a piece of work comes to just now.
     *
     * @param pay pence for the player
     * @param no why it cannot be done; {@link Line#NONE} if it can
     */
    private record Bargain(long pay, Line no) {
    }

    private static int left(Hero hero, Skill skill) {
        return (int) (Toil.DAILY + boon(hero, Boon.HOURS, skill)) - hero.saga().toiled(skill, hero.campaign().day());
    }

    private static Bargain bargain(Hero hero, Toil t, SettlementId town) {
        double skill = hero.sheet().get(t.skill());
        if (skill < t.needs()) {
            return new Bargain(0, Line.of("dynasty.toil.skill", "@dynasty.skill." + t.skill().key(), t.needs()));
        }
        long pay = t.pay();
        if (!t.gives().isEmpty()) {
            Settlement s = hero.campaign().settlement(town);
            long cost = 0;
            for (Map.Entry<String, Integer> e : t.takes().entrySet()) {
                Supply d = supply(hero, town, e.getKey(), e.getValue());
                if (!d.enough()) {
                    return new Bargain(0, Line.of("dynasty.toil.goods", "@dynasty.good." + e.getKey()));
                }
                cost += d.pence();
            }
            long price = Counter.sell(s, good(hero, t.gives()), 1).pence();
            pay = Math.round((price - cost) * (own(hero, t.skill(), town) ? 1 : 1 - RENT));
        }
        if (pay <= 0) {
            return new Bargain(0, Line.of("dynasty.toil.poor"));
        }
        return new Bargain(Math.round(pay * Toil.worth(skill)), left(hero, t.skill()) > 0 ? Line.NONE : Line.of("dynasty.toil.spent"));
    }

    /** @return one row for each piece of work that this skill knows */
    static List<Topics.Row> toils(Hero hero, Skill skill, SettlementId town) {
        List<Topics.Row> rows = new ArrayList<>();
        for (Toil t : Campaign.rules().toils().values()) {
            if (t.skill() == skill) {
                Bargain b = bargain(hero, t, town);
                boolean open = b.no == Line.NONE;
                rows.add(new Topics.Row(TOIL + t.id(), Line.of("dynasty.toil." + t.id()),
                        open ? Line.of("dynasty.toil.left", Line.of("dynasty.toil." + t.id() + ".text").nested(), left(hero, skill)) : b.no, 1, 0, b.pay, 100, open));
            }
        }
        return rows;
    }

    /**
     * @param hero who sets to work
     * @param id which work
     * @param skill what the workshop is for
     * @param town where
     * @return whether it was done
     */
    static boolean toil(Hero hero, String id, Skill skill, SettlementId town) {
        Toil t = Campaign.rules().toils().get(id);
        if (t == null || t.skill() != skill) {
            return false;
        }
        Bargain b = bargain(hero, t, town);
        if (b.no != Line.NONE) {
            return false;
        }
        var sim = hero.campaign().sim();
        if (!t.gives().isEmpty()) {
            for (Map.Entry<String, Integer> e : t.takes().entrySet()) {
                take(hero, town, e.getKey(), e.getValue());
            }
            sim.apply(new StrategicCommand.Sell(town, good(hero, t.gives()).id(), 1, 0));
        }
        hero.saga().toil(skill, hero.campaign().day());
        boolean lucky = hero.player().getRandom().nextDouble() < boon(hero, Boon.YIELD, skill);
        hero.sheet().pay(lucky ? 2 * b.pay : b.pay);
        hero.practise(skill, t.teaches());
        hero.notice(skill == Skill.SMITHING ? "forged" : "enchanted", Line.of("dynasty.notice.toil", "@dynasty.toil." + id), Line.of("dynasty.notice.coin.gain", Gossip.money(lucky ? 2 * b.pay : b.pay)));
        return true;
    }

    // ---- enchanting

    /** The piece an enchantment would be laid on: what is held or worn where it belongs, if it is a Masterwork. */
    private static ItemStack piece(Hero hero, Enchantment e) {
        ItemStack stack = hero.player().getItemBySlot(switch (e.place()) {
            case WEAPON -> EquipmentSlot.MAINHAND;
            case SHIELD -> EquipmentSlot.OFFHAND;
            case SUIT -> EquipmentSlot.CHEST;
            case HELMET -> EquipmentSlot.HEAD;
        });
        return Enchanted.place(stack) == e.place() && Make.of(stack).compareTo(Grade.MASTERWORK) >= 0 ? stack : ItemStack.EMPTY;
    }

    /**
     * What an enchantment costs here.
     *
     * @param stack on which piece; empty if there is none
     * @param crystals how many crystals it takes
     * @param price pence for the crystals and the use of the table
     * @param no why it cannot be laid; {@link Line#NONE} if it can
     */
    private record Quote(ItemStack stack, int crystals, long price, Line no) {
    }

    /** Whether a tower of one's own has enough aether to do without crystals. */
    private static boolean brims(Hero hero, SettlementId town, int crystals) {
        return own(hero, Skill.ENCHANTING, town) && Rites.aether(hero) >= crystals * AETHER;
    }

    /** What the crystals come to. */
    private static long crystals(Hero hero, SettlementId town, int crystals) {
        return brims(hero, town, crystals) ? 0 : supply(hero, town, CRYSTAL, crystals).pence();
    }

    /** Nobody works at a table while such people are burnt next door. */
    private static boolean isHunted(Hero hero, SettlementId town) {
        var s = hero.campaign().sim().state();
        return s.laws(s.kingdomOf(s.settlements().get(town))).containsValue("witch_hunts") && !own(hero, Skill.ENCHANTING, town);
    }

    private static Quote quote(Hero hero, Enchantment e, SettlementId town) {
        if (!e.isWithin(hero.sheet())) {
            return new Quote(ItemStack.EMPTY, 0, 0, Line.of("dynasty.toil.skill", "@dynasty.skill.enchanting", e.needs()));
        }
        if (hero.saga().rank().compareTo(RANK) < 0) {
            return new Quote(ItemStack.EMPTY, 0, 0, Line.of("dynasty.enchant.rank", "@dynasty.rank." + RANK.key()));
        }
        if (isHunted(hero, town)) {
            return new Quote(ItemStack.EMPTY, 0, 0, Line.of("dynasty.enchant.hunted"));
        }
        ItemStack stack = piece(hero, e);
        Smithing.Piece p = stack.isEmpty() ? null : Campaign.rules().smithing().pieces().get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (p == null) {
            return new Quote(ItemStack.EMPTY, 0, 0, Line.of("dynasty.enchant.none." + e.place().key()));
        }
        int crystals = Math.max(1, e.crystals() - (int) boon(hero, Boon.SPARING, Skill.ENCHANTING));
        double work = p.worth() * e.price() * (1 - boon(hero, Boon.BARGAIN, Skill.ENCHANTING)) * (own(hero, Skill.ENCHANTING, town) ? OWN : 1);
        return new Quote(stack, crystals, crystals(hero, town, crystals) + Counters.charmed(hero, Math.round(work)), Line.NONE);
    }

    /** @return one row for each enchantment */
    static List<Topics.Row> enchantments(Hero hero, SettlementId town) {
        List<Topics.Row> rows = new ArrayList<>();
        for (Enchantment e : Campaign.rules().enchantments().values()) {
            Quote q = quote(hero, e, town);
            Line does = Enchanted.text(new Enchanted.Mark(e.id(), (float) e.power(hero.sheet(), Campaign.rules())));
            rows.add(new Topics.Row(LAY + e.id(), Line.of("dynasty.enchantment." + e.id()), q.no != Line.NONE ? Line.of("dynasty.enchant.not", does.nested(), q.no.nested())
                    : brims(hero, town, q.crystals) ? Line.of("dynasty.enchant.aether", does.nested(), Forge.name(q.stack).nested(), q.crystals * AETHER, (int) Rites.aether(hero))
                    : Line.of("dynasty.enchant.text", does.nested(), Forge.name(q.stack).nested(), q.crystals), 1, q.price, 0, 100, q.no == Line.NONE));
        }
        return rows;
    }

    /**
     * Lays an enchantment on the piece it is meant for.
     *
     * @param hero whose piece
     * @param id which
     * @param town where
     * @return whether it was done
     */
    static boolean lay(Hero hero, String id, SettlementId town) {
        Enchantment e = Campaign.rules().enchantments().get(id);
        Quote q = e == null ? null : quote(hero, e, town);
        if (q == null || q.no != Line.NONE || !hero.sheet().pay(-q.price)) {
            return false;
        }
        long crystals = crystals(hero, town, q.crystals);
        if (brims(hero, town, q.crystals)) {
            hero.campaign().sim().apply(new StrategicCommand.ShiftAether(Court.own(hero).id(), -q.crystals * AETHER));
        } else {
            take(hero, town, CRYSTAL, q.crystals);
        }
        hero.campaign().sim().apply(new StrategicCommand.Spend(town, q.price - crystals));
        Enchanted.lay(q.stack, id, e.power(hero.sheet(), Campaign.rules()), 1 + (int) boon(hero, Boon.TWOFOLD, Skill.ENCHANTING));
        hero.player().getInventory().setChanged();
        hero.practise(Skill.ENCHANTING, LAID + e.needs());
        var p = hero.player();
        Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.INSCRIBE, id, p.getId(), p.position(), 1));
        hero.campaign().level().playSound(null, p, DynastySounds.INSCRIBE, SoundSource.PLAYERS, 1, 1);
        hero.notice("triumph", Line.of("dynasty.notice.enchanted", Forge.name(q.stack).nested(), "@dynasty.enchantment." + id), Enchanted.text(Enchanted.of(q.stack).getLast()));
        return true;
    }
}
