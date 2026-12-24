package dev.dynasty.strategy.realm;

import dev.dynasty.content.GameContent;
import dev.dynasty.content.Trait;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.economy.GoodVector;
import dev.dynasty.strategy.economy.Market;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Fast-forwards the world year by year before the campaign begins. Realms fight over border holdings, split and fall;
 * castles are razed; dynasties marry, feud and die out. Everything is written to the chronicle.
 */
public final class History {
    private static final int MAX_RUINS = 5;

    private final WorldState state;
    private final Houses houses;
    private final GameContent content;
    private final RandomStreams streams;
    private final List<Road> roads;
    private final List<String> regions;
    private final int minKingdoms;
    private final Secession secession;
    private final List<War> wars = new ArrayList<>();

    private static final class War {
        final KingdomId attacker;
        final KingdomId defender;
        int years;

        War(KingdomId attacker, KingdomId defender) {
            this.attacker = attacker;
            this.defender = defender;
        }

        boolean involves(KingdomId k) {
            return attacker.equals(k) || defender.equals(k);
        }
    }

    /**
     * @param content content
     * @param state state to age
     * @param streams campaign randomness
     * @param roads road links; realms fight along them
     * @param regions region names, for calamities
     * @param kingdoms founding kingdom count; the number standing stays within one of it
     */
    public History(GameContent content, WorldState state, RandomStreams streams, List<Road> roads, List<String> regions,
                   int kingdoms) {
        this.content = content;
        this.state = state;
        this.houses = new Houses(content, state);
        this.streams = streams;
        this.roads = roads;
        this.regions = regions;
        this.minKingdoms = Math.max(3, kingdoms - 1);
        this.secession = new Secession(content, state, houses, roads, kingdoms + 1);
    }

    /** Advances to day 0, then ends any war still being fought. */
    public void run() {
        while (state.day() < 0) {
            long year = Math.floorDiv(state.day(), (long) CampaignDate.DAYS_PER_YEAR);
            SplittableRandom rng = streams.stream("history/year", year);
            for (LordId id : List.copyOf(state.living())) {
                houses.liveYear(id, rng);
            }
            fight(rng);
            declare(rng);
            secession.attempt(1, rng);
            calamity(rng);
            state.easeRelations(0.97);
            state.setDay(state.day() + CampaignDate.DAYS_PER_YEAR);
        }
        state.setDay(-1);
        for (War w : List.copyOf(wars)) {
            peace(w);
        }
        state.setDay(0);
    }

    private void fight(SplittableRandom rng) {
        for (War w : List.copyOf(wars)) {
            if (!wars.contains(w)) {
                continue;
            }
            w.years++;
            double a = strength(w.attacker) * (0.7 + 0.6 * rng.nextDouble());
            double d = strength(w.defender) * (0.8 + 0.6 * rng.nextDouble());
            KingdomId winner = a > d ? w.attacker : w.defender;
            KingdomId loser = a > d ? w.defender : w.attacker;
            double edge = Math.max(a, d) / Math.max(1, Math.min(a, d));
            Clan victors = state.clans().get(state.kingdoms().get(winner).rulingClan());
            state.put(victors.withRenown(victors.renown() + 8));
            if (rng.nextDouble() < Math.min(0.85, 0.3 + 0.25 * (edge - 1))) {
                conquer(winner, loser, edge, rng);
            }
            if (state.kingdoms().get(loser).fallen()) {
                wars.removeIf(x -> x.involves(loser));
            } else if (rng.nextDouble() < 0.12 + 0.16 * w.years) {
                peace(w);
            }
        }
    }

    private void peace(War w) {
        wars.remove(w);
        houses.record(ChronicleKind.PEACE_MADE, name(w.attacker), name(w.defender), Integer.toString(Math.max(1, w.years)));
    }

    private double strength(KingdomId k) {
        double w = Houses.weight(state.holdings(k));
        int total = Houses.weight(state.settlements().values().stream().filter(s -> !s.ruined()).toList());
        double share = w / total;
        // Everyone fears a hegemon: its neighbours sell arms to its enemies and its vassals drag their feet.
        double fear = share > 0.3 ? Math.max(0.35, 1 - 3 * (share - 0.3)) : 1;
        return w * fear * (0.7 + ruler(k).skills().martial() / 30.0);
    }

    private Lord ruler(KingdomId k) {
        return state.lords().get(state.kingdoms().get(k).ruler());
    }

    private String name(KingdomId k) {
        return state.kingdoms().get(k).name();
    }

    private void conquer(KingdomId winner, KingdomId loser, double edge, SplittableRandom rng) {
        List<Settlement> targets = new ArrayList<>();
        for (Road r : roads) {
            Settlement a = state.settlements().get(r.from());
            Settlement b = state.settlements().get(r.to());
            if (a.ruined() || b.ruined()) {
                continue;
            }
            if (state.kingdomOf(a).equals(winner) && state.kingdomOf(b).equals(loser)) {
                targets.add(b);
            } else if (state.kingdomOf(b).equals(winner) && state.kingdomOf(a).equals(loser)) {
                targets.add(a);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        Settlement t = Names.pick(targets, rng);
        double chance = switch (t.type()) {
            case VILLAGE -> 0.9;
            case CASTLE -> 0.5 * edge;
            case TOWN -> 0.22 * edge;
        };
        if (rng.nextDouble() > chance) {
            return;
        }
        List<Settlement> land = state.holdings(loser);
        long strongholds = land.stream().filter(s -> s.type() != SettlementType.VILLAGE).count();
        boolean last = t.type() != SettlementType.VILLAGE && strongholds == 1 || land.size() == 1;
        if (last && (state.standingKingdoms().size() <= minKingdoms || land.size() > 4)) {
            return;
        }
        state.changeRelation(KingdomPair.of(winner, loser), -14);
        long ruins = state.settlements().values().stream().filter(Settlement::ruined).count();
        if (!last && t.type() != SettlementType.TOWN && land.size() > 3 && ruins < MAX_RUINS && rng.nextDouble() < 0.10) {
            int n = content.goods().size();
            state.put(t.razed(new Market(GoodVector.zero(n), GoodVector.zero(n), GoodVector.zero(n))));
            houses.record(ChronicleKind.SETTLEMENT_RUINED, t.name());
            houses.reseat(loser);
            return;
        }
        houses.transfer(t.id(), houses.leastLanded(winner));
        houses.record(ChronicleKind.HOLDING_TAKEN, t.name(), name(loser), name(winner));
        if (last) {
            houses.annex(loser, winner);
        }
        houses.grantToNewHouse(winner, rng);
    }

    private void declare(SplittableRandom rng) {
        for (Kingdom k : state.standingKingdoms()) {
            if (atWar(k.id())) {
                continue;
            }
            Lord r = ruler(k.id());
            double will = 0.03 + trait(r, Trait.AMBITIOUS, 0.03) + trait(r, Trait.WRATHFUL, 0.025)
                    - trait(r, Trait.CAUTIOUS, 0.02) - trait(r, Trait.HONOURABLE, 0.01);
            if (r.ageOn(state.day()) < Lord.ADULT) {
                will *= 0.3;
            }
            for (KingdomId n : neighbours(k.id())) {
                double feeling = state.relations().getOrDefault(KingdomPair.of(k.id(), n), 0.0);
                double odds = strength(k.id()) / Math.max(1, strength(n));
                if (!atWar(n) && rng.nextDouble() < (will - feeling * 0.0006) * Math.clamp(odds, 0.3, 1.8)) {
                    wars.add(new War(k.id(), n));
                    state.changeRelation(KingdomPair.of(k.id(), n), -20);
                    houses.record(ChronicleKind.WAR_DECLARED, k.name(), name(n));
                    break;
                }
            }
        }
    }

    private static double trait(Lord l, Trait t, double value) {
        return l.traits().contains(t) ? value : 0;
    }

    private boolean atWar(KingdomId k) {
        return wars.stream().anyMatch(w -> w.involves(k));
    }

    private List<KingdomId> neighbours(KingdomId k) {
        java.util.TreeSet<KingdomId> out = new java.util.TreeSet<>();
        for (Road r : roads) {
            Settlement a = state.settlements().get(r.from());
            Settlement b = state.settlements().get(r.to());
            if (!a.ruined() && !b.ruined()) {
                KingdomId ka = state.kingdomOf(a);
                KingdomId kb = state.kingdomOf(b);
                if (ka.equals(k) && !kb.equals(k)) {
                    out.add(kb);
                } else if (kb.equals(k) && !ka.equals(k)) {
                    out.add(ka);
                }
            }
        }
        return List.copyOf(out);
    }

    private void calamity(SplittableRandom rng) {
        if (rng.nextDouble() < 0.02) {
            houses.record(ChronicleKind.PLAGUE, Names.pick(regions, rng));
            for (LordId id : List.copyOf(state.living())) {
                if (rng.nextDouble() < 0.05 && state.lords().get(id).alive()) {
                    houses.die(id, rng);
                }
            }
        }
    }
}
