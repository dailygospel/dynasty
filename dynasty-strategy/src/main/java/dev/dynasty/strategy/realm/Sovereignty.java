package dev.dynasty.strategy.realm;

import dev.dynasty.content.GameContent;
import dev.dynasty.strategy.diplomacy.Allegiance;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** Crowns that somebody plays: how one comes to have a crown, whom it raises, who comes over to it and who leaves. */
public final class Sovereignty {
    /** How much of what others feel about the old crown a rebel is given credit for. */
    private static final double SHARED = -0.4;
    private static final double TREASON = -55;
    private static final double SCORN = -14;
    /** What marriage does for two houses. */
    private static final int MATCH = 20;

    private final GameContent content;
    private final WorldState state;
    private final Houses houses;

    /**
     * @param content content
     * @param state world to change
     * @param houses houses of that world
     */
    public Sovereignty(GameContent content, WorldState state, Houses houses) {
        this.content = content;
        this.state = state;
        this.houses = houses;
    }

    /**
     * @param s world
     * @param id a house that is played
     * @return why it cannot put on a crown just now; empty if it can
     */
    public static String refusal(StateView s, ClanId id) {
        Clan c = s.clans().get(id);
        if (c == null || !c.player() || c.extinct()) {
            return "nobody";
        }
        if (s.kingdoms().get(c.kingdom()).rulingClan().equals(id)) {
            return "crowned";
        }
        if (s.holdings(id).stream().noneMatch(h -> h.type() != SettlementType.VILLAGE)) {
            return "walls";
        }
        return Allegiance.isFree(s, id) ? "" : "siege";
    }

    /**
     * @param id house that is played; {@link #refusal} has nothing against it
     * @param followers houses that would go with it
     * @param rng dice for the name
     * @return the new realm
     */
    public Kingdom declare(ClanId id, List<ClanId> followers, SplittableRandom rng) {
        Clan leader = state.clans().get(id);
        Kingdom old = state.kingdoms().get(leader.kingdom());
        Settlement seat = state.holdings(id).stream().min(Comparator.comparingInt((Settlement s) -> -s.type().weight()).thenComparing(Settlement::id)).orElseThrow();
        List<ClanId> rebels = new ArrayList<>(List.of(id));
        for (ClanId f : followers) {
            Clan c = state.clans().get(f);
            if (c != null && !c.extinct() && !c.player() && c.kingdom().equals(old.id()) && !old.rulingClan().equals(f) && !rebels.contains(f) && !state.holdings(f).isEmpty() && Allegiance.isFree(state, f)) {
                rebels.add(f);
            }
        }
        KingdomId kid = state.nextKingdom();
        String name = Names.realm(content.culture(leader.culture()), seat.name(), leader.name(), state.kingdoms().values().stream().map(Kingdom::name).toList(), rng);
        for (Kingdom k : state.standingKingdoms()) {
            // Whoever dislikes the old crown is glad to see it shrink.
            state.changeRelation(KingdomPair.of(k.id(), kid), k.id().equals(old.id()) ? TREASON : SHARED * state.relations().getOrDefault(KingdomPair.of(k.id(), old.id()), 0.0));
        }
        Lord ruler = state.lords().get(leader.head()).withRegnal(1);
        state.put(ruler);
        state.put(new Kingdom(kid, name, leader.culture(), id, ruler.id(), seat.id(), 0, state.day(), false));
        rebels.forEach(c -> state.put(state.clans().get(c).withKingdom(kid)));
        if (state.holdings(old.id()).isEmpty()) {
            throw new IllegalStateException("Nothing is left of " + old.name());
        }
        houses.reseat(old.id());
        houses.record(ChronicleKind.KINGDOM_SECEDED, name, leader.name(), old.name());
        return state.kingdoms().get(kid);
    }

    /**
     * @param s world
     * @param id a house
     * @param to a crown
     * @return whether it could take its land there: it is nobody's royal house, free to go, and its old crown would still have land
     */
    public static boolean canRealign(StateView s, ClanId id, KingdomId to) {
        Clan c = s.clans().get(id);
        Kingdom k = s.kingdoms().get(to);
        return c != null && !c.extinct() && !c.player() && k != null && !k.fallen() && !c.kingdom().equals(to) && !s.kingdoms().get(c.kingdom()).rulingClan().equals(id)
                && s.holdings(c.kingdom()).size() > s.holdings(id).size() && Allegiance.isFree(s, id);
    }

    /**
     * A house takes its land over to another crown.
     *
     * @param id house
     * @param to crown
     */
    public void realign(ClanId id, KingdomId to) {
        Clan c = state.clans().get(id);
        Kingdom old = state.kingdoms().get(c.kingdom());
        state.put(c.withKingdom(to));
        houses.reseat(old.id());
        state.changeRelation(KingdomPair.of(old.id(), to), SCORN);
        houses.record(ChronicleKind.FEALTY_BROKEN, c.name(), old.name());
        houses.record(ChronicleKind.FEALTY_SWORN, state.lords().get(c.head()).name(), c.name(), state.kingdoms().get(to).name());
    }

    /**
     * Makes somebody noble.
     *
     * @param at holding of the crown they are given
     * @param rng dice
     * @return the new house
     */
    public Clan raise(SettlementId at, SplittableRandom rng) {
        Kingdom k = state.kingdoms().get(state.kingdomOf(state.settlements().get(at)));
        Clan c = houses.raise(k.id(), rng);
        houses.enfeoff(at, c.id());
        return c;
    }

    /**
     * @param s world
     * @param id a house
     * @return the youngest of its people who could be married to somebody who plays: grown up, unmarried, and head of no house; null if there is nobody
     */
    public static Lord match(StateView s, ClanId id) {
        return s.members(id).stream().filter(l -> isFree(s, l)).max(Comparator.comparingLong(Lord::birthDay).thenComparing(Lord::id)).orElse(null);
    }

    private static boolean isFree(StateView s, Lord l) {
        int age = l.ageOn(s.day());
        return l.alive() && age >= Lord.ADULT + 2 && age <= 45 && (l.spouse().isEmpty() || !s.lords().get(l.spouse().get()).alive()) && !s.clans().get(l.clan()).head().equals(l.id());
    }

    /**
     * @param s world
     * @param id house that is played
     * @param to whom its head would marry
     * @return whether nothing stands in the way
     */
    public static boolean canWed(StateView s, ClanId id, LordId to) {
        Clan c = s.clans().get(id);
        Lord l = s.lords().get(to);
        return c != null && c.player() && l != null && !l.clan().equals(id) && isFree(s, l) && s.lords().get(c.head()).spouse().isEmpty();
    }

    /**
     * Somebody who plays marries.
     *
     * @param id their house
     * @param to whom
     */
    public void wed(ClanId id, LordId to) {
        Clan c = state.clans().get(id);
        Lord me = state.lords().get(c.head());
        Lord l = state.lords().get(to);
        Clan kin = state.clans().get(l.clan());
        long dowry = kin.treasury() / 10;
        state.put(me.withSpouse(to));
        state.put(l.withSpouse(me.id()).withClan(id));
        state.put(kin.withTreasury(kin.treasury() - dowry));
        state.put(c.withTreasury(c.treasury() + dowry).withRenown(c.renown() + MATCH));
        if (!c.kingdom().equals(kin.kingdom())) {
            boolean royal = state.kingdoms().get(kin.kingdom()).rulingClan().equals(kin.id());
            state.changeRelation(KingdomPair.of(c.kingdom(), kin.kingdom()), royal ? 25 : 6);
        }
        houses.record(ChronicleKind.LORD_WED, me.name(), c.name(), l.name(), kin.name());
    }

    /**
     * @param k a kingdom that is played
     * @param subject what the law is about
     * @param law which; empty for none
     * @param title how people call it
     */
    public void enact(KingdomId k, String subject, String law, String title) {
        state.enact(k, subject, law);
        houses.record(law.isEmpty() ? ChronicleKind.LAW_REPEALED : ChronicleKind.LAW_MADE, state.kingdoms().get(k).name(), title);
    }
}
