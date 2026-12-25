package dev.dynasty.strategy.diplomacy;

import dev.dynasty.content.Trait;
import dev.dynasty.strategy.holding.HoldingRules;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Road;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** What the head of a house makes of the oath they once swore, when somebody who plays asks them to think about it. */
public final class Allegiance {
    private final ContinentMap map;
    private final HoldingRules rules;

    /**
     * @param map continent
     * @param rules laws that lords may like or not
     */
    public Allegiance(ContinentMap map, HoldingRules rules) {
        this.map = map;
        this.rules = rules;
    }

    /**
     * @param s world
     * @param id a house that is asked to swear to another crown
     * @param to crown of whoever asks
     * @param opinion what its head thinks of them, -100 to 100
     * @return what they make of it
     */
    public Evaluation change(StateView s, ClanId id, KingdomId to, int opinion) {
        Clan c = s.clans().get(id);
        Set<Trait> t = head(s, c).traits();
        KingdomId from = c.kingdom();
        List<Evaluation.Reason> out = new ArrayList<>();
        put(out, Motive.BURDEN, isRoyal(s, c) ? -9 : -1.1);
        put(out, Motive.FEELING, opinion * 0.018);
        put(out, Motive.MIGHT, Math.clamp(StrictMath.log(Statecraft.might(s, to) / Statecraft.might(s, from)), -1.5, 1.5) * 0.35);
        put(out, Motive.TEMPER, (t.contains(Trait.AMBITIOUS) ? 0.3 : 0) - (t.contains(Trait.CAUTIOUS) ? 0.25 : 0));
        put(out, Motive.HONOUR, t.contains(Trait.HONOURABLE) ? -0.5 : 0);
        put(out, Motive.LAW, 0.3 * (pleases(s, to, t) - pleases(s, from, t)));
        put(out, Motive.WEARINESS, 0.4 * s.weariness().getOrDefault(from, 0.0));
        put(out, Motive.DISTANCE, borders(s, id, to) ? 0 : -1.5);
        put(out, Motive.BUSY, isFree(s, id) ? 0 : -5);
        return new Evaluation(out.stream().mapToDouble(Evaluation.Reason::weight).sum(), out);
    }

    /**
     * @param s world
     * @param id a house of the same realm
     * @param opinion what its head thinks of whoever is about to break away
     * @return what they make of going with them
     */
    public Evaluation rebel(StateView s, ClanId id, int opinion) {
        Clan c = s.clans().get(id);
        Set<Trait> t = head(s, c).traits();
        List<Evaluation.Reason> out = new ArrayList<>();
        put(out, Motive.BURDEN, isRoyal(s, c) ? -9 : -1);
        put(out, Motive.FEELING, opinion * 0.02);
        put(out, Motive.TEMPER, (t.contains(Trait.AMBITIOUS) ? 0.25 : 0) + (t.contains(Trait.WRATHFUL) ? 0.1 : 0) - (t.contains(Trait.CAUTIOUS) ? 0.3 : 0));
        put(out, Motive.HONOUR, t.contains(Trait.HONOURABLE) ? -0.4 : 0);
        put(out, Motive.WEARINESS, 0.3 * s.weariness().getOrDefault(c.kingdom(), 0.0));
        put(out, Motive.BUSY, !s.holdings(id).isEmpty() && isFree(s, id) ? 0 : -5);
        return new Evaluation(out.stream().mapToDouble(Evaluation.Reason::weight).sum(), out);
    }

    private static void put(List<Evaluation.Reason> out, Motive m, double w) {
        out.add(new Evaluation.Reason(m, w));
    }

    private static Lord head(StateView s, Clan c) {
        return s.lords().get(c.head());
    }

    private static boolean isRoyal(StateView s, Clan c) {
        return s.kingdoms().get(c.kingdom()).rulingClan().equals(c.id());
    }

    /**
     * @param s world
     * @param k a kingdom
     * @param traits somebody's character
     * @return how they like its laws
     */
    public double pleases(StateView s, KingdomId k, Set<Trait> traits) {
        return s.laws(k).values().stream().mapToDouble(l -> rules.laws().get(l).pleases(traits)).sum();
    }

    private boolean borders(StateView s, ClanId id, KingdomId to) {
        for (Road r : map.roads()) {
            Settlement a = s.settlements().get(r.from());
            Settlement b = s.settlements().get(r.to());
            if (!a.ruined() && !b.ruined() && (a.owner().equals(id) && s.kingdomOf(b).equals(to) || b.owner().equals(id) && s.kingdomOf(a).equals(to))) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param s world
     * @param id a house
     * @return whether it can change sides just now: nobody of it marches with a host, and none of its places is under siege
     */
    public static boolean isFree(StateView s, ClanId id) {
        return s.hosts().values().stream().noneMatch(h -> s.lords().get(h.marshal()).clan().equals(id) || h.contingents().stream().anyMatch(c -> s.lords().get(c.lord()).clan().equals(id)))
                && s.holdings(id).stream().noneMatch(h -> s.sieges().containsKey(h.id())
                || s.battles().values().stream().anyMatch(b -> b.assault() && b.near().equals(h.id())));
    }
}
