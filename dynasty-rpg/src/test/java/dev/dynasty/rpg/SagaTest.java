package dev.dynasty.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.TroopKind;
import dev.dynasty.content.Good;
import dev.dynasty.core.event.SimpleEventBus;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.persistence.CampaignStore;
import dev.dynasty.rpg.character.Meal;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.company.Company;
import dev.dynasty.rpg.company.Follower;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.work.Board;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.rpg.work.Errands;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.save.CampaignSaves;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.Difficulty;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SagaTest {
    private static final RpgContent RULES = SheetTest.RULES;
    private static final GameContent CONTENT = GameContent.loadBundled();

    private static Simulation world(long seed) {
        return Simulation.create(new CampaignSettings(seed, CampaignSettings.MIN_SIZE, 4, 40, Difficulty.STANDARD), CONTENT, new SimpleEventBus());
    }

    private static Saga lived() {
        Saga s = new Saga();
        s.begin(SheetTest.squire());
        Sheet sheet = s.sheet().orElseThrow();
        sheet.practise(Skill.ONE_HANDED, 300);
        sheet.take(RULES.perks(Skill.ONE_HANDED).get(1));
        sheet.learn("mend");
        s.quests().start(RULES.quests().get("bell"));
        s.quests().hear(RULES.quests(), "take:journal", 1);
        s.flags().add("met_maud");
        s.load("cloth", 3);
        sheet.pay(5000);
        s.company().hire(RULES.troops().get("ostrane_levy"), "Odo", 2, 450, sheet, 4);
        s.accept(new Contract("clear/1/2", Contract.Kind.CLEAR, 1, 7, "", 4, "", 2000, 5, 9));
        s.mana(s.mana() - 20);
        return s;
    }

    @Test
    void aSagaSurvivesSavingWithTheWorld(@TempDir Path dir) throws Exception {
        Simulation sim = world(3);
        Sagas all = new Sagas();
        lived();
        CampaignSaves saves = new CampaignSaves(new CampaignStore(dir), CONTENT, "test", List.of(Sagas.CODEC));
        Saga mine = all.of("me");
        mine.begin(SheetTest.squire());
        mine.sheet().orElseThrow().practise(Skill.SHIELD, 77);
        mine.quests().start(RULES.quests().get("bell"));
        mine.accept(new Contract("escort/1/2", Contract.Kind.ESCORT, 1, 7, "", 1, "Cecily", 2000, 5, 9));
        saves.write(saves.snapshot(sim, Map.of("sagas", all.write())));
        // What happens after the snapshot is not in it.
        mine.flags().add("later");
        CampaignSaves.Loaded back = saves.loadAll(new SimpleEventBus());
        Saga again = Sagas.read((com.google.gson.JsonElement) back.extras().get("sagas")).of("me");
        assertFalse(again.flags().contains("later"));
        mine.flags().clear();
        assertEquals(all.write(), wrap(again));
        assertEquals(1, again.quests().value(RULES.quests(), "quest", "bell"));
    }

    private static com.google.gson.JsonElement wrap(Saga s) {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.add("me", new com.google.gson.Gson().toJsonTree(s));
        return Sagas.read(o).write();
    }

    @Test
    void everythingASagaKnowsIsSaved() {
        com.google.gson.JsonElement once = wrap(lived());
        assertEquals(once, Sagas.read(once).write());
        Saga s = Sagas.read(once).of("me");
        assertTrue(s.sheet().orElseThrow().level() > 1);
        assertEquals(1, s.sheet().orElseThrow().perks().size());
        assertEquals(Set.of("mend"), Set.copyOf(s.sheet().orElseThrow().spells()));
        assertEquals("Odo", s.company().people().get(0).name());
        assertEquals(4, s.contracts().get(0).left());
        assertTrue(s.took("clear/1/2"));
    }

    @Test
    void aMealIsFeltForAWhileAndSurvivesSaving() {
        Saga s = new Saga();
        Meal bread = RULES.meal("minecraft:bread");
        Meal pie = RULES.meal("dynasty:game_pie");
        assertEquals("morsel", RULES.meal("minecraft:apple").id(), "any food is good for something");
        assertTrue(s.hungry(RULES, bread, 100));
        s.eat(bread, 100);
        assertFalse(s.hungry(RULES, bread, 100 + bread.ticks() / 4), "the same again would be wasted");
        assertTrue(s.hungry(RULES, bread, 100 + bread.ticks() * 3 / 4));
        assertTrue(s.hungry(RULES, pie, 101), "there is always room for something better");
        s.eat(pie, 101);
        assertFalse(s.hungry(RULES, bread, 100 + pie.ticks()), "a lesser meal must not spoil a better one");
        com.google.gson.JsonElement saved = wrap(s);
        assertEquals(saved, Sagas.read(saved).write());
        Saga again = Sagas.read(saved).of("me");
        assertEquals(pie, again.meal(RULES, 100 + pie.ticks()).orElseThrow());
        assertTrue(again.meal(RULES, 101 + pie.ticks()).isEmpty());
        assertTrue(again.digest());
        assertFalse(again.digest());
    }

    @Test
    void sagasSavedBeforeThereWereMealsOrAChronicleStillLoad() {
        com.google.gson.JsonElement old = wrap(lived());
        old.getAsJsonObject().getAsJsonObject("me").remove("meal");
        old.getAsJsonObject().getAsJsonObject("me").remove("mealEnds");
        old.getAsJsonObject().getAsJsonObject("me").remove("chronicle");
        Saga s = Sagas.read(old).of("me");
        assertEquals(0, s.fed(0));
        assertTrue(s.chronicle().stashes().isEmpty());
        assertTrue(s.chronicle().visit("vault"));
        assertTrue(s.meal(RULES, 0).isEmpty());
        assertTrue(s.hungry(RULES, RULES.meal("minecraft:bread"), 0));
    }

    /** Whatever costs more must do more, and nothing may replace levels, armour or tonics. */
    @Test
    void mealsAreWorthTheirPriceAndNoMore() {
        double[] last = new double[2];
        RULES.shops().get("inn").stream().filter(w -> RULES.meals().values().stream().anyMatch(m -> m.items().contains(w.item().replaceAll("\\*.*", "")))).forEach(w -> {
            int star = w.item().indexOf('*');
            double each = (double) w.price() / (star < 0 ? 1 : Integer.parseInt(w.item().substring(star + 1)));
            Meal m = RULES.meal(star < 0 ? w.item() : w.item().substring(0, star));
            assertTrue(each > last[0] && m.place() > last[1], m.id() + " is out of order");
            assertTrue(m.health() <= 25 && m.stamina() <= 20 && m.mending() <= 3, m.id() + " is too strong");
            last[0] = each;
            last[1] = m.place();
        });
        assertEquals(RULES.meals().size() - 1, (int) last[1], "the best meal is for sale");
    }

    @Test
    void worldsSavedBeforeSagasStillLoad(@TempDir Path dir) throws Exception {
        CampaignSaves old = new CampaignSaves(new CampaignStore(dir), CONTENT, "test");
        old.write(old.snapshot(world(3)));
        CampaignSaves now = new CampaignSaves(new CampaignStore(dir), CONTENT, "test", List.of(Sagas.CODEC));
        Saga s = Sagas.read((com.google.gson.JsonElement) now.loadAll(new SimpleEventBus()).extras().get("sagas")).of("me");
        assertTrue(s.sheet().isEmpty());
    }

    @Test
    void soldiersFollowCoinAndRiseWithPractice() {
        Saga s = new Saga();
        s.begin(SheetTest.squire());
        Sheet purse = s.sheet().orElseThrow();
        Troop levy = RULES.troops().get("ostrane_levy");
        purse.pay(-purse.purse());
        assertTrue(s.company().hire(levy, "Hugh", 0, 450, purse, Rank.WANDERER.soldiers()).isEmpty(), "no coin, no soldier");
        purse.pay(10_000);
        for (int i = 0; i < 6; i++) {
            s.company().hire(levy, "Hugh", 0, 450, purse, Rank.WANDERER.soldiers());
        }
        assertEquals(Rank.WANDERER.soldiers(), s.company().soldiers());
        assertEquals(4 * levy.wage(), s.company().wages(RULES.troops()));
        Follower f = s.company().people().get(0);
        assertFalse(s.company().promote(f, "ostrane_footman", RULES.troops(), purse));
        f.learn(levy.experience());
        assertTrue(s.company().promote(f, "ostrane_footman", RULES.troops(), purse));
        assertEquals("ostrane_footman", f.kind());
        s.company().join("isolde", "Isolde Marrek", 0);
        purse.pay(-purse.purse());
        int gone = 0;
        for (int day = 0; day < Company.PATIENCE; day++) {
            gone += s.company().payday(RULES.troops(), purse).size();
        }
        assertEquals(4, gone);
        assertEquals(1, s.company().people().size(), "a companion stays");
    }

    @Test
    void boardsOfferEveryKindOfWorkForFairPay() {
        List<Good> goods = RULES.goods().keySet().stream().map(g -> CONTENT.good(DynastyId.of(g)).orElseThrow()).toList();
        assertEquals(10, goods.size());
        Set<Contract.Kind> kinds = EnumSet.noneOf(Contract.Kind.class);
        for (long seed = 1; seed <= 3; seed++) {
            Simulation sim = world(seed);
            sim.advance(3 * CampaignDate.HOURS_PER_DAY);
            for (var s : sim.state().settlements().values()) {
                if (s.ruined()) {
                    continue;
                }
                List<Contract> offers = Board.offers(sim, s.id(), goods, Set.of(), RULES.tales(), Rank.WANDERER);
                assertEquals(offers.stream().map(Contract::id).toList(), Board.offers(sim, s.id(), goods, Set.of(), RULES.tales(), Rank.WANDERER).stream().map(Contract::id).toList());
                assertTrue(offers.size() >= 3, "only " + offers.size() + " notices in " + s.name());
                assertEquals(offers.size(), offers.stream().map(Contract::kind).distinct().count(), "the same work twice");
                for (Contract c : offers) {
                    kinds.add(c.kind());
                    assertTrue(RULES.tales().of(c).isPresent(), c.id() + " tells nothing");
                    assertTrue(c.pay() >= 1000 && c.pay() < 20_000, c.kind() + " pays " + c.pay());
                    assertTrue(c.due() > sim.state().day());
                }
            }
        }
        assertEquals(EnumSet.allOf(Contract.Kind.class), kinds);
    }

    /** Whoever comes back to a board finds other work on it, and hears no tale again until all others have been told. */
    @Test
    void boardsDoNotRepeatThemselves() {
        List<Good> goods = RULES.goods().keySet().stream().map(g -> CONTENT.good(DynastyId.of(g)).orElseThrow()).toList();
        Simulation sim = world(4);
        Map<String, String> last = new java.util.HashMap<>();
        Map<String, Integer> since = new java.util.HashMap<>();
        Map<Integer, Set<Contract.Kind>> before = new java.util.HashMap<>();
        int same = 0;
        int all = 0;
        for (int round = 0; round < 12; round++) {
            for (var s : sim.state().settlements().values()) {
                if (s.ruined()) {
                    continue;
                }
                List<Contract> offers = Board.offers(sim, s.id(), goods, Set.of(), RULES.tales(), Rank.WANDERER);
                Set<Contract.Kind> now = offers.stream().map(Contract::kind).collect(Collectors.toSet());
                Set<Contract.Kind> then = before.getOrDefault(s.id().value(), Set.of());
                same += (int) now.stream().filter(then::contains).count();
                all += now.size();
                before.put(s.id().value(), now);
                for (Contract c : offers) {
                    String told = last.put(s.id().value() + "/" + c.kind(), c.tale());
                    Integer when = since.put(s.id().value() + "/" + c.kind(), round);
                    // Which tale of a delivery fits depends on what is wanted just now. And where there was nothing to clear out for a long time, an old tale is news.
                    assertTrue(c.kind() == Contract.Kind.DELIVER || !c.tale().equals(told) || round - when > 5, c.id() + " tells of " + told + " again after " + (round - (when == null ? 0 : when)));
                }
            }
            sim.advance((long) Board.LASTS * CampaignDate.HOURS_PER_DAY);
        }
        assertTrue(same < all / 6, same + " of " + all + " notices ask for what the last ones did");
    }

    /** People ask more of somebody with a name, and pay for it. */
    @Test
    void harderWorkComesWithRenown() {
        List<Good> goods = RULES.goods().keySet().stream().map(g -> CONTENT.good(DynastyId.of(g)).orElseThrow()).toList();
        Simulation sim = world(1);
        int harder = 0;
        for (var s : sim.state().settlements().values()) {
            List<Contract> low = Board.offers(sim, s.id(), goods, Set.of(), RULES.tales(), Rank.WANDERER);
            List<Contract> high = Board.offers(sim, s.id(), goods, Set.of(), RULES.tales(), Rank.VASSAL);
            assertEquals(low.stream().map(Contract::id).toList(), high.stream().map(Contract::id).toList());
            for (int i = 0; i < low.size(); i++) {
                assertTrue(high.get(i).pay() >= low.get(i).pay());
                if (high.get(i).band() + high.get(i).units() > low.get(i).band() + low.get(i).units()) {
                    harder++;
                    assertTrue(high.get(i).pay() > low.get(i).pay());
                }
            }
        }
        assertTrue(harder > 5, "only " + harder + " jobs grow with renown");
    }

    @Test
    void aPrisonerIsFreedBeforeTheyAreHome() {
        Contract c = new Contract("rescue/1/2", Contract.Kind.RESCUE, 1, 1, "", 1, "Cecily", 2000, 5, 9);
        assertFalse(c.hasGuest());
        assertFalse(c.fallen(), "a dead guard frees nobody");
        c.halfway();
        assertTrue(c.hasGuest());
        assertFalse(c.isReady());
        c.done();
        assertFalse(c.hasGuest());
        assertEquals(1, c.payer());
    }

    @Test
    void aQuickLetterPaysHalfAsMuchAgain() {
        Contract c = new Contract("letter/1/2", Contract.Kind.LETTER, 1, 7, "", 1, "", 1000, 2, 14);
        assertEquals(1500, c.pay(10));
        assertEquals(1500, c.pay(11));
        assertEquals(1000, c.pay(12));
        assertEquals(7, c.payer());
        assertFalse(c.fallen(), "a letter has to be handed over");
    }

    @Test
    void nobodyIsSentAgainstOutlawsOfAStory() {
        List<Good> goods = RULES.goods().keySet().stream().map(g -> CONTENT.good(DynastyId.of(g)).orElseThrow()).toList();
        Simulation sim = world(2);
        int hunts = 0;
        for (int round = 0; round < 6; round++) {
            sim.advance(6 * CampaignDate.HOURS_PER_DAY);
            for (Clan clan : sim.state().clans().values()) {
                Contract c = Errands.of(sim, clan.id(), goods, Set.of()).filter(w -> w.kind() == Contract.Kind.CLEAR).orElse(null);
                if (c != null) {
                    hunts++;
                    assertTrue(Errands.of(sim, clan.id(), goods, Set.of(c.to())).filter(w -> w.kind() == Contract.Kind.CLEAR && w.to() == c.to()).isEmpty());
                }
            }
            for (var s : sim.state().settlements().values()) {
                Set<Integer> named = Board.offers(sim, s.id(), goods, Set.of(), RULES.tales(), Rank.WANDERER).stream().filter(w -> w.kind() == Contract.Kind.CLEAR).map(Contract::to).collect(Collectors.toSet());
                hunts += named.size();
                assertTrue(Board.offers(sim, s.id(), goods, named, RULES.tales(), Rank.WANDERER).stream().noneMatch(w -> w.kind() == Contract.Kind.CLEAR && named.contains(w.to())));
            }
        }
        assertTrue(hunts > 20, "only " + hunts + " hunts to compare");
    }

    @Test
    void aContractIsTakenOnceAndDoneWhenTheLastOutlawFalls() {
        Saga s = new Saga();
        Contract c = new Contract("clear/1/2", Contract.Kind.CLEAR, 1, 7, "", 3, "", 2000, 5, 9);
        assertTrue(s.accept(c));
        assertFalse(s.accept(c));
        assertFalse(c.fallen());
        assertFalse(c.fallen());
        assertTrue(c.fallen());
        assertFalse(c.fallen());
        assertTrue(c.isReady());
        assertEquals(1, c.payer());
        s.close(c);
        assertFalse(s.accept(c), "the notice is gone");
    }

    @Test
    void theOwnersPackHasLimits() {
        Saga s = new Saga();
        s.begin(SheetTest.squire());
        assertTrue(s.load("ale", 4));
        assertFalse(s.load("ale", -5));
        assertEquals(12, s.weight(RULES));
        assertTrue(s.capacity() > Saga.CARRY);
        assertTrue(s.load("ale", -4));
        assertTrue(s.pack().isEmpty());
        assertFalse(s.payday(5));
        assertFalse(s.payday(5));
        assertTrue(s.payday(6));
    }

    /** Everything M5 added is missing from older saves and must begin as if nothing had happened. */
    @Test
    void sagasFromBeforeThereWereOathsStillLoad() {
        com.google.gson.JsonObject old = wrap(lived()).getAsJsonObject();
        for (String later : List.of("standing", "approval", "tried")) {
            assertTrue(old.getAsJsonObject("me").has(later), later);
            old.getAsJsonObject("me").remove(later);
        }
        Saga s = Sagas.read(old).of("me");
        assertEquals(0, s.standing().honour());
        assertFalse(s.standing().isHired() || s.standing().isSworn());
        assertEquals(10, s.approval("isolde"));
        assertFalse(s.isSpent("lord/3/court/0", 4));
        assertEquals(Rank.WANDERER, s.rank());
    }

    @Test
    void everyCultureRaisesSoldiersOfThreeRanks() {
        assertEquals(6, CONTENT.cultures().size());
        for (var c : CONTENT.cultures()) {
            List<Troop> tree = RULES.troops(c.id().toString());
            assertEquals(java.util.Set.of(TroopKind.values()), tree.stream().map(Troop::kind).collect(java.util.stream.Collectors.toSet()), c.name());
            assertEquals(List.of(1, 2, 2, 2, 3, 3, 3), tree.stream().map(Troop::tier).toList());
            assertEquals(2, tree.get(0).next().size(), "a recruit can take up shield or bow");
            for (Troop t : tree) {
                for (String n : t.next()) {
                    Troop up = RULES.troops().get(n);
                    assertTrue(up.wage() > t.wage() && up.bounty() > t.bounty() + t.promotion(), n + " is cheaper to buy than to raise");
                }
            }
        }
    }

    /** Six loads of ale are not ten, however many people wait for them. */
    @Test
    void goodsArePromisedOnlyOnce() {
        Saga s = new Saga();
        Contract six = new Contract("a", Contract.Kind.DELIVER, 1, 7, "dynasty:ale", 6, "", 2000, 5, 9);
        Contract four = new Contract("b", Contract.Kind.DELIVER, 1, 8, "dynasty:ale", 4, "", 1500, 5, 9);
        s.accept(six);
        s.accept(four);
        s.load("ale", 6);
        assertEquals(0, s.lacking(six, -1));
        assertEquals(4, s.lacking(four, -1));
        assertEquals(0, s.lacking(four, 8), "whoever stands in front of the player is served first");
        assertEquals(4, s.lacking(six, 8));
        assertEquals(java.util.List.of(six), s.payable(java.util.List.of(six, four)), "both are paid only once there is enough for both");
        s.load("ale", 4);
        assertEquals(java.util.List.of(six, four), s.payable(java.util.List.of(six, four)));
    }
}
