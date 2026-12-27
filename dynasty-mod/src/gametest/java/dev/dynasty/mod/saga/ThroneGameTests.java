package dev.dynasty.mod.saga;

import dev.dynasty.combat.Grade;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.gametest.Swordsman;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.strategy.diplomacy.Proposal;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.magic.Arcana;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Sovereignty;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.sim.CrownCommand;
import dev.dynasty.strategy.sim.HoldingCommand;
import dev.dynasty.strategy.sim.Invariants;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** From a castle held for somebody else to a crown of one's own, and what it takes to keep it. */
public final class ThroneGameTests {
    @GameTest(maxTicks = 400, environment = "dynasty-gametest:throne")
    public void aLordBecomesSovereign(GameTestHelper helper) {
        Swordsman body = new Swordsman(helper.getLevel(), new Vec3(0, 0, 0), null, null, 78);
        try {
            Hero hero = Heroes.of(body.player);
            hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
            seat(hero);
            crown(helper, hero);
            laws(helper, hero);
            magic(helper, hero);
            lords(helper, hero);
            helper.assertTrue(Invariants.violations(world(hero)).isEmpty(), "the world is broken: " + Invariants.violations(world(hero)));
        } finally {
            body.leave();
        }
        helper.succeed();
    }

    private static StateView world(Hero hero) {
        return hero.campaign().sim().state();
    }

    /** The player gets walls from a crown far from where the stories happen, whether or not it has any to spare. */
    private static void seat(Hero hero) {
        Campaign c = hero.campaign();
        Kingdom home = world(hero).kingdoms().get(world(hero).kingdomOf(c.settlement(c.homeland().home())));
        for (Kingdom k : world(hero).standingKingdoms()) {
            var walls = world(hero).holdings(k.id()).stream().filter(s -> s.type() != SettlementType.VILLAGE && !s.id().equals(k.capital()) && !world(hero).sieges().containsKey(s.id())).findFirst();
            if (!k.id().equals(home.id()) && walls.isPresent()) {
                Court.swear(hero, k.ruler());
                c.sim().apply(new StrategicCommand.TransferHolding(walls.get().id(), Court.own(hero).id()));
                return;
            }
        }
        throw new AssertionError("nobody has walls");
    }

    private static void crown(GameTestHelper helper, Hero hero) {
        Kingdom old = world(hero).kingdoms().get(Court.own(hero).kingdom());
        helper.assertTrue(Throne.page(hero).realm().isEmpty() && hero.value("crowned") == 0 && hero.value("throne:ready") == 1, "a lord is " + hero.saga().rank());
        // One of the lords there would follow them anywhere.
        List<Clan> others = world(hero).clansOf(old.id()).stream().filter(c -> !c.extinct() && !c.player() && !c.id().equals(old.rulingClan()) && Sovereignty.canRealign(world(hero), c.id(),
                world(hero).standingKingdoms().stream().filter(k -> !k.id().equals(old.id())).findFirst().orElseThrow().id()) && !world(hero).holdings(c.id()).isEmpty()).toList();
        others.forEach(c -> hero.saga().standing().regard(c.head().value(), 100));
        int honour = hero.saga().standing().honour();
        Throne.crown(hero);
        Kingdom mine = Throne.own(hero);
        helper.assertTrue(mine != null && hero.saga().rank() == Rank.SOVEREIGN && hero.saga().standing().crown() == mine.id().value(), "is a " + hero.saga().rank());
        helper.assertTrue(hero.saga().standing().honour() < honour, "treason costs nothing");
        helper.assertTrue(world(hero).wars().get(KingdomPair.of(old.id(), mine.id())).open(), "the old crown does not mind");
        helper.assertTrue(others.isEmpty() || !Throne.page(hero).vassals().isEmpty(), "none of " + others.size() + " friends came along");
        // Nobody can make a sovereign kneel by talking to a lord.
        Court.swear(hero, old.ruler());
        helper.assertTrue(Throne.own(hero) != null, "a sovereign swore an oath");
    }

    private static void laws(GameTestHelper helper, Hero hero) {
        Topics.Throne page = Throne.page(hero);
        helper.assertTrue(page.laws().size() == 5 && page.laws().values().stream().allMatch(l -> l.size() == 2), "the book of laws has " + page.laws().keySet());
        Topics.Bill bill = page.laws().get("soil").getFirst();
        hero.saga().standing().influence(-hero.saga().standing().influence());
        Throne.order(hero, "law soil " + bill.id());
        helper.assertTrue(!Throne.page(hero).laws().get("soil").getFirst().on(), "a law for nothing");
        hero.saga().standing().influence(500);
        Throne.order(hero, "law roads " + bill.id());
        Throne.order(hero, "law soil");
        Throne.order(hero, "law soil no_such_law");
        Throne.order(hero, "envoy x y z");
        helper.assertTrue(world(hero).laws().isEmpty() && hero.saga().standing().influence() == 500, "nonsense became law");
        Throne.order(hero, "law soil " + bill.id());
        helper.assertTrue(Throne.page(hero).laws().get("soil").getFirst().on() && hero.saga().standing().influence() == 500 - bill.cost(), "it cost " + (500 - hero.saga().standing().influence()) + " instead of " + bill.cost());
        for (Topics.Crown c : Council.page(hero).crowns()) {
            helper.assertTrue(c.offers().size() <= 5 && (c.offers().isEmpty() || c.offers().stream().anyMatch(o -> o.kind().equals(Proposal.HOMAGE.key()))), "to the " + c.name() + ": " + c.offers());
        }
    }

    private static Topics.Ritual ritual(Hero hero, String id) {
        return Throne.page(hero).arcane().rituals().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
    }

    /** No tower, no ritual; with one it takes aether and influence, one at a time, and a curse costs a good name. */
    private static void magic(GameTestHelper helper, Hero hero) {
        Kingdom mine = Throne.own(hero);
        var sim = hero.campaign().sim();
        hero.saga().standing().influence(500 - hero.saga().standing().influence());
        helper.assertTrue(ritual(hero, "ward").no().equals("tower"), "without a tower: " + ritual(hero, "ward"));
        Throne.order(hero, "rite ward -");
        helper.assertTrue(world(hero).rituals().isEmpty(), "a ritual in the open");
        var at = hero.campaign().plan(mine.capital()).info().site();
        helper.assertTrue(sim.apply(new HoldingCommand.Register(mine.capital(), Arcana.TOWER, new Box(at.x(), 250, at.z(), at.x() + 8, 275, at.z() + 8))).accepted(), "no tower");
        helper.assertTrue(ritual(hero, "ward").no().equals("aether"), "without aether: " + ritual(hero, "ward"));
        sim.apply(new StrategicCommand.ShiftAether(mine.rulingClan(), 95));
        double had = Rites.aether(hero);
        // A magister of one's own takes aether instead of crystals.
        hero.sheet().practise(Skill.ENCHANTING, 1e6);
        hero.sheet().pay(5_000_000);
        hero.player().setItemSlot(EquipmentSlot.MAINHAND, Make.set(new ItemStack(DynastyItems.get("arming_sword")), Grade.MASTERWORK));
        helper.assertTrue(Crafts.lay(hero, "emberbrand", mine.capital()) && Rites.aether(hero) < had, "had " + had + " and has " + Rites.aether(hero));
        sim.apply(new StrategicCommand.ShiftAether(mine.rulingClan(), 95));
        List<Topics.Land> fields = Throne.page(hero).arcane().fields();
        helper.assertTrue(!fields.isEmpty() && ritual(hero, "blight").no().isEmpty(), "nobody to curse: " + ritual(hero, "blight") + " in " + fields);
        Throne.order(hero, "rite blight");
        Throne.order(hero, "rite blight x");
        Throne.order(hero, "rite blight " + mine.capital().value());
        Throne.order(hero, "rite nonsense -");
        helper.assertTrue(world(hero).rituals().isEmpty() && hero.saga().standing().influence() == 500, "nonsense was held");
        int honour = hero.saga().standing().honour();
        Throne.order(hero, "rite blight " + fields.getFirst().id());
        helper.assertTrue(ritual(hero, "blight").stage().equals("gathers") && hero.saga().standing().influence() == 500 - ritual(hero, "blight").influence() && hero.saga().standing().honour() < honour, "is " + ritual(hero, "blight"));
        helper.assertTrue(ritual(hero, "ward").no().equals("busy"), "two at once");
    }

    /** A new house is grateful; one that is badly treated leaves. */
    private static void lords(GameTestHelper helper, Hero hero) {
        Kingdom mine = Throne.own(hero);
        if (Throne.page(hero).gifts().isEmpty()) {
            Clan friend = world(hero).clansOf(mine.id()).stream().filter(c -> !c.player() && !world(hero).holdings(c.id()).isEmpty()).findFirst().orElse(null);
            if (friend == null) {
                return;
            }
            hero.campaign().sim().apply(new StrategicCommand.TransferHolding(world(hero).holdings(friend.id()).getFirst().id(), mine.rulingClan()));
        }
        Topics.Land gift = Throne.page(hero).gifts().getFirst();
        int houses = Throne.page(hero).vassals().size();
        Throne.order(hero, "raise " + mine.capital().value());
        helper.assertTrue(Throne.page(hero).vassals().size() == houses, "somebody was given the capital");
        Throne.order(hero, "raise " + gift.id());
        Topics.Vassal raised = Throne.page(hero).vassals().stream().filter(v -> v.land().contains(gift.name())).findFirst().orElse(null);
        helper.assertTrue(raised != null && raised.opinion() > 20, "the new house is " + raised);
        LordId head = world(hero).clans().get(new dev.dynasty.strategy.id.ClanId(raised.id())).head();
        helper.assertTrue(!Throne.stance(hero, head).equals(dev.dynasty.mod.net.Line.NONE), "a vassal has nothing to say");
        hero.saga().standing().regard(head.value(), -200);
        // They only go to a crown next door, and not from under a siege.
        boolean could = world(hero).standingKingdoms().stream().anyMatch(k -> !k.id().equals(mine.id()) && Sovereignty.canRealign(world(hero), world(hero).lords().get(head).clan(), k.id())
                && hero.campaign().sim().allegiance().change(world(hero), world(hero).lords().get(head).clan(), k.id(), 60).accepts());
        for (int day = 0; day < 200 && world(hero).clans().get(world(hero).lords().get(head).clan()).kingdom().equals(mine.id()); day++) {
            Throne.daily(hero);
        }
        helper.assertTrue(!could || !world(hero).clans().get(world(hero).lords().get(head).clan()).kingdom().equals(mine.id()), "they grumble for ever");
        // A wedding, if there is anybody to wed.
        for (Clan c : world(hero).clans().values()) {
            if (!c.extinct() && !c.player() && Throne.match(hero, c.head()) != null) {
                String near = Throne.matches(hero).nested();
                helper.assertTrue(world(hero).clans().values().stream().filter(o -> !o.extinct() && !o.player()).map(o -> Throne.match(hero, o.head()))
                        .anyMatch(m -> m != null && near.contains(m.name())) && !Throne.isMatchmaker(hero, c.head()), "nobody knows who is looking for a match: " + near);
                Throne.wed(hero, c.head());
                helper.assertTrue(!Throne.isMatchmaker(hero, c.head()), "somebody married is still told whom to marry");
                helper.assertTrue(!Throne.page(hero).spouse().isEmpty() && Throne.match(hero, c.head()) == null, "nobody came to the wedding");
                break;
            }
        }
        helper.assertTrue(!hero.campaign().sim().apply(new CrownCommand.Declare(mine.rulingClan(), List.of())).accepted(), "two crowns");
    }
}
