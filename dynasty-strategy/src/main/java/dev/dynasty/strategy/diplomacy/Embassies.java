package dev.dynasty.strategy.diplomacy;

import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.war.War;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** Envoys ride between the courts: treaties are offered, sealed, kept and allowed to lapse. */
public final class Embassies {
    /** Days a treaty holds, by kind; an ally is an ally for a year. */
    private static final int ALLIANCE = 112;
    private static final int PACT = 56;
    private static final int TRADE = 84;
    /** Chance that an envoy sets out between two neighbours on a given day. */
    private static final double ENVOY = 0.005;
    private static final double FORGETTING = 0.996;
    private static final double REST = 0.94;
    private static final double CAMPAIGN = 0.012;

    private final Statecraft statecraft;
    private final RandomStreams streams;

    /**
     * @param statecraft how crowns decide
     * @param streams campaign randomness
     */
    public Embassies(Statecraft statecraft, RandomStreams streams) {
        this.statecraft = statecraft;
        this.streams = streams;
    }

    /**
     * Midnight: treaties are paid for and lapse, tempers cool, envoys arrive.
     *
     * @param state world
     */
    public void day(WorldState state) {
        for (Treaty t : List.copyOf(state.treaties())) {
            boolean stands = !state.kingdoms().get(t.pair().a()).fallen() && !state.kingdoms().get(t.pair().b()).fallen();
            if (!stands || state.day() >= t.until() || state.wars().containsKey(t.pair()) && state.wars().get(t.pair()).open()) {
                state.tear(t);
            } else {
                keep(state, t);
            }
        }
        state.easeRelations(FORGETTING);
        for (KingdomId k : List.copyOf(state.weariness().keySet())) {
            if (state.kingdoms().get(k).fallen()) {
                state.tire(k, 0);
            }
        }
        for (Kingdom k : state.standingKingdoms()) {
            double tired = state.weariness().getOrDefault(k.id(), 0.0);
            state.tire(k.id(), state.warsOf(k.id()).isEmpty() ? tired * REST : tired + CAMPAIGN);
        }
        for (Envoy e : List.copyOf(state.envoys())) {
            // They ride home when nobody answers, and when there is nothing left to talk about.
            boolean war = state.wars().get(KingdomPair.of(e.from(), e.to())) instanceof War w && w.open();
            if (state.day() >= e.until() || state.kingdoms().get(e.from()).fallen() || state.kingdoms().get(e.to()).fallen() || !state.isPlayed(e.to()) || war != (e.what() == Proposal.PEACE)) {
                state.dismiss(e);
            }
        }
        SplittableRandom rng = streams.stream("diplomacy/envoys", state.day());
        for (KingdomPair p : statecraft.borders(state)) {
            if (rng.nextDouble() < ENVOY) {
                if (state.isPlayed(p.a()) || state.isPlayed(p.b())) {
                    call(state, state.isPlayed(p.a()) ? p.b() : p.a(), state.isPlayed(p.a()) ? p.a() : p.b());
                    continue;
                }
                for (Proposal what : List.of(Proposal.ALLIANCE, Proposal.PACT, Proposal.TRADE)) {
                    if (weigh(state, p.a(), p.b(), what).accepts() && weigh(state, p.b(), p.a(), what).accepts()) {
                        seal(state, p.a(), p.b(), what);
                        break;
                    }
                }
            }
        }
    }

    /** An envoy rides to somebody who plays, with the best their own crown would agree to. */
    private void call(WorldState state, KingdomId from, KingdomId to) {
        if (!state.isPlayed(from) && state.envoys().stream().noneMatch(e -> e.from().equals(from) && e.to().equals(to))) {
            for (Proposal what : List.of(Proposal.ALLIANCE, Proposal.PACT, Proposal.TRADE)) {
                if (weigh(state, from, to, what).accepts()) {
                    state.send(new Envoy(from, to, what, state.day() + Envoy.PATIENCE));
                    return;
                }
            }
        }
    }

    private Evaluation weigh(WorldState state, KingdomId a, KingdomId b, Proposal what) {
        return statecraft.weigh(state, a, b, what);
    }

    private static void keep(WorldState state, Treaty t) {
        switch (t.kind()) {
            case ALLIANCE -> state.changeRelation(t.pair(), 0.12);
            case PACT -> state.changeRelation(t.pair(), 0.04);
            case TRADE -> {
                state.changeRelation(t.pair(), 0.08);
                toll(state, t.pair().a());
                toll(state, t.pair().b());
            }
            case TRIBUTE -> {
                Kingdom from = state.kingdoms().get(t.payer());
                Kingdom to = state.kingdoms().get(t.other(t.payer()));
                long pence = Math.min(from.treasury(), t.pence());
                state.put(from.withTreasury(from.treasury() - pence));
                state.put(to.withTreasury(to.treasury() + pence));
            }
        }
    }

    /** Foreign merchants pay at the gate of the richest town, and the crown has its share of that. */
    private static void toll(WorldState state, KingdomId k) {
        state.holdings(k).stream().filter(s -> s.type() == SettlementType.TOWN).max(Comparator.comparingLong(Settlement::purse).thenComparing(Settlement::id)).ifPresent(s -> {
            long pence = Math.min(24, s.purse() / 200);
            Kingdom crown = state.kingdoms().get(k);
            state.put(s.withTrade(s.purse() - pence, s.market()));
            state.put(crown.withTreasury(crown.treasury() + pence));
        });
    }

    /**
     * Two crowns put their seals to something.
     *
     * @param state world
     * @param a who proposed it
     * @param b who agreed
     * @param what a treaty; not war or peace
     */
    public void seal(WorldState state, KingdomId a, KingdomId b, Proposal what) {
        KingdomPair pair = KingdomPair.of(a, b);
        ChronicleKind kind = switch (what) {
            case ALLIANCE -> {
                state.seal(new Treaty(pair, Treaty.Kind.ALLIANCE, state.day(), state.day() + ALLIANCE, a, 0));
                yield ChronicleKind.ALLIANCE_SEALED;
            }
            case PACT -> {
                state.seal(new Treaty(pair, Treaty.Kind.PACT, state.day(), state.day() + PACT, a, 0));
                yield ChronicleKind.PACT_SEALED;
            }
            case TRADE -> {
                state.seal(new Treaty(pair, Treaty.Kind.TRADE, state.day(), state.day() + TRADE, a, 0));
                yield ChronicleKind.TRADE_AGREED;
            }
            case WAR, PEACE, HOMAGE -> throw new IllegalArgumentException(what + " is not a treaty");
        };
        state.changeRelation(pair, 6);
        state.record(new ChronicleEntry(state.day(), kind, List.of(state.kingdoms().get(a).name(), state.kingdoms().get(b).name())));
    }
}
