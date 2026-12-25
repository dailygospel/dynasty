package dev.dynasty.strategy.realm;

import dev.dynasty.content.GameContent;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.worldgen.Road;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** Overgrown realms crack: a strong vassal house walks out with its lands and its nearest allies. */
public final class Secession {
    private final GameContent content;
    private final WorldState state;
    private final Houses houses;
    private final List<Road> roads;
    private final int maxKingdoms;

    /**
     * @param content content
     * @param state world to change
     * @param houses houses of that world
     * @param roads road links; a revolt spreads along them
     * @param maxKingdoms number of realms beyond which none is founded
     */
    public Secession(GameContent content, WorldState state, Houses houses, List<Road> roads, int maxKingdoms) {
        this.content = content;
        this.state = state;
        this.houses = houses;
        this.roads = roads;
        this.maxKingdoms = maxKingdoms;
    }

    /**
     * Lets the most discontented realm crack, if there is one.
     *
     * @param scale how much time passes, in years
     * @param rng dice
     * @return whether a new realm was founded
     */
    public boolean attempt(double scale, SplittableRandom rng) {
        List<Kingdom> standing = state.standingKingdoms();
        if (standing.size() >= maxKingdoms) {
            return false;
        }
        double average = standing.stream().mapToInt(k -> Houses.weight(state.holdings(k.id()))).average().orElse(0);
        for (Kingdom k : standing) {
            if (state.isPlayed(k.id())) {
                continue;
            }
            int w = Houses.weight(state.holdings(k.id()));
            boolean weak = state.lords().get(k.ruler()).ageOn(state.day()) < Lord.ADULT;
            double overgrown = w / (1.35 * average);
            if (overgrown < 1 || rng.nextDouble() > (weak ? 0.25 : 0.07) * overgrown * scale) {
                continue;
            }
            Clan leader = state.clansOf(k.id()).stream()
                    .filter(c -> !c.player() && !c.id().equals(k.rulingClan()) && !state.holdings(c.id()).isEmpty())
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
                return true;
            }
        }
        return false;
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
                if (!s.ruined() && state.kingdomOf(s).equals(k.id()) && !s.id().equals(k.capital()) && !state.clans().get(s.owner()).player() && !land.contains(s)) {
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
        // Whoever leaves takes their part of the crown's silver along.
        long share = old.treasury() * Houses.weight(land) / Math.max(1, Houses.weight(state.holdings(old.id())) + Houses.weight(land));
        state.put(old.withTreasury(old.treasury() - share));
        Lord ruler = state.lords().get(leader.head());
        state.put(ruler.withRegnal(1));
        state.put(new Kingdom(kid, name, leader.culture(), leader.id(), ruler.id(), seat.id(), share, state.day(), false));
        houses.reseat(old.id());
        state.changeRelation(KingdomPair.of(old.id(), kid), -45);
        houses.record(ChronicleKind.KINGDOM_SECEDED, name, leader.name(), old.name());
        houses.grantToNewHouse(kid, rng);
        houses.grantToNewHouse(old.id(), rng);
    }
}
