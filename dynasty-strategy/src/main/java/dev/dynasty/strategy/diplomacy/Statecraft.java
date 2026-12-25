package dev.dynasty.strategy.diplomacy;

import dev.dynasty.content.Trait;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.war.Cause;
import dev.dynasty.strategy.war.Siege;
import dev.dynasty.strategy.war.War;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.Road;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * How crowns make up their minds. Every decision is a sum of named reasons, and the same sum that moves a crown is what
 * its chancellor tells whoever asks: nobody is ever refused without learning why.
 */
public final class Statecraft {
    /** Share of all land from which on a realm makes everybody uneasy, its own lords included. */
    public static final double GREAT = 0.27;

    private final ContinentMap map;

    /** @param map continent */
    public Statecraft(ContinentMap map) {
        this.map = map;
    }

    /** Collects reasons. */
    private static final class Scale {
        private final List<Evaluation.Reason> reasons = new ArrayList<>();
        private double sum;

        Scale put(Motive m, double w) {
            sum += w;
            reasons.add(new Evaluation.Reason(m, w));
            return this;
        }

        Evaluation weigh() {
            return new Evaluation(sum, reasons);
        }
    }

    /**
     * @param s world
     * @param who a crown
     * @param other another
     * @param what what is proposed between them
     * @return what the first makes of it
     */
    public Evaluation weigh(StateView s, KingdomId who, KingdomId other, Proposal what) {
        double feeling = s.relations().getOrDefault(KingdomPair.of(who, other), 0.0);
        double odds = StrictMath.log(might(s, who) / might(s, other));
        double temper = temper(s, who);
        double tired = s.weariness().getOrDefault(who, 0.0);
        boolean honest = ruler(s, who).traits().contains(Trait.HONOURABLE);
        Scale out = new Scale();
        War war = s.wars().get(KingdomPair.of(who, other));
        boolean fighting = war != null && war.open();
        switch (what) {
            case WAR -> {
                out.put(Motive.BURDEN, -0.75).put(Motive.FEELING, -feeling * 0.012).put(Motive.MIGHT, Math.clamp(odds, -1.5, 1.5) * 0.5).put(Motive.TEMPER, temper * 0.28)
                        .put(Motive.CLAIM, Math.min(0.6, 0.2 * claims(s, who, other))).put(Motive.OVERGROWN, Math.max(0, s.share(other) - GREAT) * 6)
                        .put(Motive.STRETCHED, -Math.max(0, s.share(who) - GREAT) * 8).put(Motive.WEARINESS, -tired * 0.8)
                        .put(Motive.COIN, s.kingdoms().get(who).treasury() < 2000 ? -0.3 : 0)
                        .put(Motive.TREATY, bond(s, who, other) * (honest ? -1.4 : -1)).put(Motive.BUSY, s.warsOf(who).isEmpty() ? 0 : -1.2)
                        .put(Motive.DISTANCE, neighbours(s, who, other) ? 0 : -3);
            }
            case PEACE -> {
                if (!fighting) {
                    return out.put(Motive.BUSY, -5).weigh();
                }
                out.put(Motive.FEELING, -0.45 + feeling * 0.003).put(Motive.WEARINESS, tired).put(Motive.FORTUNE, -0.14 * Math.clamp(war.score(who), -5, 5))
                        .put(Motive.MIGHT, -Math.clamp(odds, -1.5, 1.5) * 0.3).put(Motive.TEMPER, -temper * 0.12).put(Motive.STRETCHED, Math.max(0, s.share(who) - GREAT) * 4)
                        .put(Motive.SIEGE, sieges(s, who, other)).put(Motive.BUSY, s.warsOf(who).size() > 1 ? 0.35 : 0);
            }
            case ALLIANCE -> out.put(Motive.BURDEN, -0.85).put(Motive.FEELING, feeling * 0.018).put(Motive.COMMON_FOE, foes(s, who, other) ? 0.6 : 0)
                    .put(Motive.OVERGROWN, s.standingKingdoms().stream().map(Kingdom::id).anyMatch(k -> !k.equals(who) && !k.equals(other) && s.share(k) > GREAT + 0.03) ? 0.45 : 0)
                    .put(Motive.MIGHT, -Math.clamp(odds, -1.5, 1.5) * 0.25).put(Motive.HONOUR, honest ? 0.1 : 0).put(Motive.BUSY, fighting ? -5 : 0)
                    .put(Motive.TREATY, bound(s, who, other, Treaty.Kind.ALLIANCE) || allied(s, who) || allied(s, other) ? -5 : bond(s, who, other) * 0.2);
            case PACT -> out.put(Motive.BURDEN, -0.15).put(Motive.FEELING, feeling * 0.015).put(Motive.MIGHT, -Math.clamp(odds, -1.5, 1.5) * 0.4)
                    .put(Motive.TEMPER, -temper * 0.2).put(Motive.COMMON_FOE, foes(s, who, other) ? 0.4 : 0).put(Motive.WEARINESS, tired * 0.4)
                    .put(Motive.BUSY, fighting ? -5 : s.warsOf(who).isEmpty() ? 0 : 0.3)
                    .put(Motive.TREATY, bound(s, who, other, Treaty.Kind.PACT) || bound(s, who, other, Treaty.Kind.ALLIANCE) ? -5 : 0);
            // It is the first who would bend the knee.
            case HOMAGE -> out.put(Motive.BURDEN, -1.75).put(Motive.MIGHT, Math.clamp(-odds, -1, 2.2) * 0.8).put(Motive.FEELING, feeling * 0.013).put(Motive.TEMPER, -temper * 0.3)
                    .put(Motive.WEARINESS, tired * 0.5).put(Motive.HONOUR, honest ? -0.15 : 0).put(Motive.SIEGE, s.sieges().keySet().stream().anyMatch(at -> s.kingdomOf(s.settlements().get(at)).equals(who)) ? 0.35 : 0)
                    .put(Motive.BUSY, fighting ? -5 : s.warsOf(who).isEmpty() ? 0 : 0.35).put(Motive.DISTANCE, neighbours(s, who, other) ? 0 : -3)
                    .put(Motive.TREATY, bound(s, who, other, Treaty.Kind.ALLIANCE) ? 0.25 : 0);
            case TRADE -> out.put(Motive.COIN, 0.35).put(Motive.FEELING, feeling * 0.015).put(Motive.TEMPER, -temper * 0.06)
                    .put(Motive.OVERGROWN, -Math.max(0, s.share(other) - GREAT) * 2).put(Motive.BUSY, fighting ? -5 : 0)
                    .put(Motive.DISTANCE, neighbours(s, who, other) ? 0 : -0.3).put(Motive.TREATY, bound(s, who, other, Treaty.Kind.TRADE) ? -5 : 0);
        }
        return out.weigh();
    }

    /**
     * @param s world
     * @param who crown that attacks
     * @param other crown that is attacked
     * @return what its heralds will say it is about
     */
    public Cause cause(StateView s, KingdomId who, KingdomId other) {
        Motive first = weigh(s, who, other, Proposal.WAR).reasons().stream().filter(r -> r.weight() > 0).map(Evaluation.Reason::motive).findFirst().orElse(Motive.FEELING);
        return switch (first) {
            case CLAIM -> Cause.CLAIM;
            case OVERGROWN -> Cause.OVERGROWN;
            case MIGHT, TEMPER -> Cause.AMBITION;
            default -> Cause.GRUDGE;
        };
    }

    /**
     * @param s world
     * @param k a kingdom
     * @return how many people it could put into the field, roughly
     */
    public static double might(StateView s, KingdomId k) {
        double n = 20;
        for (Settlement h : s.holdings(k)) {
            n += h.militia() * 0.4 + h.garrison() * 0.5;
        }
        return n * (0.85 + ruler(s, k).skills().martial() / 60.0);
    }

    private static Lord ruler(StateView s, KingdomId k) {
        return s.lords().get(s.kingdoms().get(k).ruler());
    }

    /**
     * @param s world
     * @param k a kingdom
     * @return how much its ruler likes a fight; negative for those who do not
     */
    public static double temper(StateView s, KingdomId k) {
        Set<Trait> t = ruler(s, k).traits();
        return (t.contains(Trait.AMBITIOUS) ? 1 : 0) + (t.contains(Trait.WRATHFUL) ? 1 : 0) + (t.contains(Trait.CRUEL) ? 0.5 : 0)
                - (t.contains(Trait.CAUTIOUS) ? 1 : 0) - (t.contains(Trait.PATIENT) ? 0.5 : 0);
    }

    private static long claims(StateView s, KingdomId who, KingdomId other) {
        var mine = s.kingdoms().get(who).culture();
        return s.kingdoms().get(other).culture().equals(mine) ? 0 : s.holdings(other).stream().filter(h -> h.culture().equals(mine)).count();
    }

    private static boolean bound(StateView s, KingdomId a, KingdomId b, Treaty.Kind kind) {
        return s.treaty(a, b, kind).isPresent();
    }

    private static boolean allied(StateView s, KingdomId k) {
        return s.treaties().stream().anyMatch(t -> t.kind() == Treaty.Kind.ALLIANCE && t.binds(k));
    }

    private static double bond(StateView s, KingdomId a, KingdomId b) {
        return s.treaties().stream().filter(t -> t.binds(a) && t.binds(b)).mapToDouble(t -> switch (t.kind()) {
            case ALLIANCE -> 2;
            case PACT -> 1.5;
            case TRIBUTE -> 0.8;
            case TRADE -> 0.3;
        }).sum();
    }

    private static boolean foes(StateView s, KingdomId a, KingdomId b) {
        return s.warsOf(a).stream().map(w -> w.other(a)).anyMatch(k -> s.warsOf(b).stream().anyMatch(w -> w.involves(k)));
    }

    private static double sieges(StateView s, KingdomId who, KingdomId other) {
        double x = 0;
        for (Siege g : s.sieges().values()) {
            KingdomId by = s.hosts().get(g.host()).crown();
            KingdomId of = s.kingdomOf(s.settlements().get(g.at()));
            x += by.equals(who) && of.equals(other) ? -0.45 : by.equals(other) && of.equals(who) ? 0.25 : 0;
        }
        return x;
    }

    /**
     * @param s world
     * @param a a kingdom
     * @param b another
     * @return whether a road leads from one straight into the other
     */
    public boolean neighbours(StateView s, KingdomId a, KingdomId b) {
        return borders(s).contains(KingdomPair.of(a, b));
    }

    /**
     * @param state world
     * @return all kingdoms that share a border
     */
    public Set<KingdomPair> borders(StateView state) {
        TreeSet<KingdomPair> out = new TreeSet<>();
        for (Road r : map.roads()) {
            Settlement a = state.settlements().get(r.from());
            Settlement b = state.settlements().get(r.to());
            if (!a.ruined() && !b.ruined() && !state.kingdomOf(a).equals(state.kingdomOf(b))) {
                out.add(KingdomPair.of(state.kingdomOf(a), state.kingdomOf(b)));
            }
        }
        return out;
    }

    /**
     * @param s world
     * @param k a kingdom
     * @return its neighbours, those it likes least first
     */
    public List<KingdomId> around(StateView s, KingdomId k) {
        return borders(s).stream().filter(p -> p.a().equals(k) || p.b().equals(k))
                .sorted(Comparator.comparingDouble((KingdomPair p) -> s.relations().getOrDefault(p, 0.0)).thenComparing(Comparator.naturalOrder()))
                .map(p -> p.a().equals(k) ? p.b() : p.a()).toList();
    }
}
