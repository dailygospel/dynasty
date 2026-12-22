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
    private final int maxKingdoms;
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
        this.maxKingdoms = kingdoms + 1;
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
            secede(rng);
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
        houses.transfer(t.id(), leastLanded(winner));
        houses.record(ChronicleKind.HOLDING_TAKEN, t.name(), name(loser), name(winner));
        if (last) {
            annex(loser, winner);
        }
        houses.grantToNewHouse(winner, rng);
    }

    private ClanId leastLanded(KingdomId k) {
        return state.clansOf(k).stream().min(Comparator.comparingInt((Clan c) -> Houses.weight(state.holdings(c.id())))
                .thenComparing(Clan::renown, Comparator.reverseOrder()).thenComparing(Clan::id)).orElseThrow().id();
    }

    /** The conqueror takes the last lands and the surviving houses bend the knee. */
    private void annex(KingdomId loser, KingdomId winner) {
        state.clansOf(loser).forEach(c -> state.put(c.withKingdom(winner).withRenown(c.renown() - 60)));
        state.put(state.kingdoms().get(loser).ended());
        houses.record(ChronicleKind.KINGDOM_DESTROYED, name(loser), name(winner));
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

    /** Overgrown realms crack: a strong vassal house walks out with its lands and its nearest allies. */
    private void secede(SplittableRandom rng) {
        List<Kingdom> standing = state.standingKingdoms();
        if (standing.size() >= maxKingdoms) {
            return;
        }
        double average = standing.stream().mapToInt(k -> Houses.weight(state.holdings(k.id()))).average().orElse(0);
        for (Kingdom k : standing) {
            int w = Houses.weight(state.holdings(k.id()));
            boolean weak = ruler(k.id()).ageOn(state.day()) < Lord.ADULT;
            double overgrown = w / (1.35 * average);
            if (overgrown < 1 || rng.nextDouble() > (weak ? 0.25 : 0.07) * overgrown) {
                continue;
            }
            Clan leader = state.clansOf(k.id()).stream()
                    .filter(c -> !c.id().equals(k.rulingClan()) && !state.holdings(c.id()).isEmpty())
                    .min(Comparator.comparingInt((Clan c) -> -Houses.weight(state.holdings(c.id()))).thenComparing(Clan::id))
                    .orElse(null);
            if (leader == null) {
                continue;
            }
            Settlement seat = state.holdings(leader.id()).stream()
                    .filter(s -> !s.id().equals(k.capital()))
                    .min(Comparator.comparingInt((Settlement s) -> -s.type().weight()).thenComparing(Settlement::id)).orElse(null);
            List<Settlement> land = seat == null ? List.of() : uprising(k, seat, (int) (0.42 * w));
            int taken = Houses.weight(land);
            if (taken >= 9 && w - taken >= 9) {
                found(k, leader, seat, land, rng);
                return;
            }
        }
    }

    /** Spreads from the rebel seat along the roads, so a new realm is one piece of land. */
    private List<Settlement> uprising(Kingdom k, Settlement seat, int weight) {
        List<Settlement> land = new ArrayList<>(List.of(seat));
        for (int i = 0; i < land.size() && Houses.weight(land) < weight; i++) {
            for (Road r : roads) {
                boolean out = r.from().equals(land.get(i).id());
                if (!out && !r.to().equals(land.get(i).id()) || Houses.weight(land) >= weight) {
                    continue;
                }
                Settlement s = state.settlements().get(out ? r.to() : r.from());
                if (!s.ruined() && state.kingdomOf(s).equals(k.id()) && !s.id().equals(k.capital()) && !land.contains(s)) {
                    land.add(s);
                }
            }
        }
        return land;
    }

    /** Houses with most of their land in revolt join it. Everyone keeps only what lies on their own side. */
    private void found(Kingdom old, Clan leader, Settlement seat, List<Settlement> land, SplittableRandom rng) {
        KingdomId kid = state.nextKingdom();
        List<ClanId> rebels = new ArrayList<>();
        for (Clan c : state.clansOf(old.id())) {
            int all = Houses.weight(state.holdings(c.id()));
            int rising = Houses.weight(land.stream().filter(s -> s.owner().equals(c.id())).toList());
            if (c.id().equals(leader.id()) || !c.id().equals(old.rulingClan()) && rising * 2 > all) {
                rebels.add(c.id());
            }
        }
        for (Settlement s : state.holdings(old.id())) {
            boolean rising = land.contains(s);
            if (rising && !rebels.contains(s.owner())) {
                state.put(s.withOwner(leader.id()));
            } else if (!rising && rebels.contains(s.owner())) {
                state.put(s.withOwner(old.rulingClan()));
            }
        }
        rebels.forEach(c -> state.put(state.clans().get(c).withKingdom(kid)));
        List<String> taken = state.kingdoms().values().stream().map(Kingdom::name).toList();
        String name = Names.realm(content.culture(leader.culture()), seat.name(), leader.name(), taken, rng);
        Lord ruler = state.lords().get(leader.head());
        state.put(ruler.withRegnal(1));
        state.put(new Kingdom(kid, name, leader.culture(), leader.id(), ruler.id(), seat.id(), 0, state.day(), false));
        houses.reseat(old.id());
        state.changeRelation(KingdomPair.of(old.id(), kid), -45);
        houses.record(ChronicleKind.KINGDOM_SECEDED, name, leader.name(), old.name());
        houses.grantToNewHouse(kid, rng);
        houses.grantToNewHouse(old.id(), rng);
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
