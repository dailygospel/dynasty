package dev.dynasty.strategy.magic;

import dev.dynasty.strategy.holding.Boon;
import dev.dynasty.strategy.holding.Boons;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.holding.Stewardship;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.RegionId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.ChronicleKind;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Aether and what it is burnt for. Land over a ley line gives some to whoever plays and holds it, a mage tower draws more,
 * and a crown that has a tower can hold a {@link Rite}. Houses that nobody plays leave it in the ground.
 */
public final class Arcana {
    /** Name of the building that draws aether. */
    public static final String TOWER = "mage_tower";
    /** Aether a house can keep in crystals and jars, and how much more with each tower. */
    private static final int JARS = 40;
    private static final int VAULT = 60;
    /** Ley below which nothing comes up by itself, and what comes up a day above that. */
    private static final double FAINT = 0.1;
    private static final double FLOW = 8;
    /** How many times as much a tower brings up from the same line. */
    private static final double DRAWN = 2;
    /** What a curse does to the feelings between two crowns, and what everybody else makes of it. */
    private static final double HATRED = -30;
    private static final double DREAD = -8;

    private final ContinentMap map;
    private final Stewardship stewardship;

    /**
     * @param map continent
     * @param stewardship what stands in each holding
     */
    public Arcana(ContinentMap map, Stewardship stewardship) {
        this.map = map;
        this.stewardship = stewardship;
    }

    /** @return rituals there are, by id, in the order they are shown */
    public Map<String, Rite> rites() {
        return stewardship.rules().rites();
    }

    /**
     * @param s world
     * @param at a holding
     * @return aether it gives in a day to a house that is played
     */
    public double flow(StateView s, SettlementId at) {
        SettlementSite site = map.site(at);
        double ley = Math.max(0, map.leyAt(site.x(), site.z()) - FAINT) * FLOW;
        return Math.max(0, ley * (hasTower(s, at) ? DRAWN : 1) + stewardship.boons(s, at).get(Boon.AETHER));
    }

    /**
     * @param s world
     * @param id a house
     * @return aether all its land gives in a day
     */
    public double flow(StateView s, ClanId id) {
        return s.holdings(id).stream().filter(h -> !h.ruined()).mapToDouble(h -> flow(s, h.id())).sum();
    }

    /**
     * @param s world
     * @param id a house
     * @return the most aether it can keep
     */
    public int room(StateView s, ClanId id) {
        return JARS + VAULT * (int) s.holdings(id).stream().filter(h -> hasTower(s, h.id())).count();
    }

    private static boolean hasTower(StateView s, SettlementId at) {
        Estate e = s.estates().get(at);
        return e != null && e.has(TOWER);
    }

    /**
     * @param s world
     * @param id a house
     * @return its first holding with a tower in good order, where rituals are held
     */
    public static Optional<SettlementId> seat(StateView s, ClanId id) {
        return s.holdings(id).stream().map(Settlement::id).filter(h -> hasTower(s, h)).sorted().findFirst();
    }

    /**
     * @param s world
     * @param by a crown
     * @param id a ritual
     * @param at a holding in the land to be cursed; ignored for rituals that are no curse
     * @return why it cannot be held: {@code nobody}, {@code tower}, {@code busy}, {@code twice}, {@code target}, {@code peace} or {@code aether}; empty if it can
     */
    public String refusal(StateView s, KingdomId by, String id, Optional<SettlementId> at) {
        Rite r = rites().get(id);
        Kingdom k = s.kingdoms().get(by);
        if (r == null || k == null || k.fallen() || !s.isPlayed(by)) {
            return "nobody";
        }
        if (seat(s, k.rulingClan()).isEmpty()) {
            return "tower";
        }
        List<Ritual> own = s.rituals().stream().filter(o -> o.by().equals(by)).toList();
        if (own.stream().anyMatch(o -> o.rite().equals(id))) {
            return "twice";
        }
        if (own.stream().anyMatch(o -> s.day() < o.wakes())) {
            return "busy";
        }
        if (r.curse()) {
            Settlement land = at.map(s.settlements()::get).orElse(null);
            if (land == null || land.ruined() || s.kingdomOf(land).equals(by)) {
                return "target";
            }
            if (!s.wars().containsKey(KingdomPair.of(by, s.kingdomOf(land)))) {
                return "peace";
            }
        }
        return s.aether().getOrDefault(k.rulingClan(), 0.0) < r.aether() ? "aether" : "";
    }

    /**
     * Has the magisters begin.
     *
     * @param state world
     * @param by a crown; {@link #refusal} has nothing against it
     * @param id which ritual
     * @param at a holding in the land to be cursed
     */
    public void begin(WorldState state, KingdomId by, String id, Optional<SettlementId> at) {
        Rite r = rites().get(id);
        ClanId house = state.kingdoms().get(by).rulingClan();
        KingdomId on = r.curse() ? state.kingdomOf(state.settlements().get(at.orElseThrow())) : by;
        Optional<RegionId> region = r.curse() ? at.map(x -> map.site(x).region()) : Optional.empty();
        state.keepAether(house, state.aether().getOrDefault(house, 0.0) - r.aether());
        state.hold(new Ritual(by, id, on, region, state.day() + r.gathers(), state.day() + r.gathers() + r.lasts()));
    }

    /**
     * @param s world
     * @param rites rituals there are
     * @param map continent
     * @param at a holding
     * @return everything that rituals change there today
     */
    public static Boons boons(StateView s, Map<String, Rite> rites, ContinentMap map, SettlementId at) {
        Boons sum = Boons.NONE;
        for (Ritual o : s.rituals()) {
            if (o.works(s.day()) && touches(s, map, o, at)) {
                sum = sum.plus(rites.get(o.rite()).boons(), 1);
            }
        }
        return sum;
    }

    private static boolean touches(StateView s, ContinentMap map, Ritual o, SettlementId at) {
        return s.kingdomOf(s.settlements().get(at)).equals(o.on()) && o.region().map(x -> map.site(at).region().equals(x)).orElse(true);
    }

    /**
     * @param s world
     * @param at a holding
     * @return whether a ward keeps strangers out of its barns
     */
    public boolean isWarded(StateView s, SettlementId at) {
        return s.rituals().stream().anyMatch(o -> o.works(s.day()) && rites().get(o.rite()).wards() && touches(s, map, o, at));
    }

    /**
     * Runs one day: aether rises, rituals begin to work and fade.
     *
     * @param state world
     */
    public void day(WorldState state) {
        for (Clan c : List.copyOf(state.clans().values())) {
            if (c.player() && !c.extinct()) {
                double now = state.aether().getOrDefault(c.id(), 0.0);
                double next = Math.max(Math.min(now, room(state, c.id())), Math.min(room(state, c.id()), now + flow(state, c.id())));
                if (next != now) {
                    state.keepAether(c.id(), next);
                }
            }
        }
        for (Ritual o : List.copyOf(state.rituals())) {
            Kingdom by = state.kingdoms().get(o.by());
            Rite r = rites().get(o.rite());
            boolean over = r == null || state.day() >= o.ends() || by.fallen() || state.kingdoms().get(o.on()).fallen();
            // Whoever loses the last tower before the last word is spoken has burnt the aether for nothing.
            boolean broken = !over && state.day() <= o.wakes() && seat(state, by.rulingClan()).isEmpty();
            if (over || broken) {
                state.release(o);
                if (broken) {
                    state.record(new ChronicleEntry(state.day(), ChronicleKind.RITUAL_BROKEN, List.of(by.name(), r.title())));
                }
            } else if (state.day() == o.wakes()) {
                wake(state, o, by, r);
            }
        }
    }

    private void wake(WorldState state, Ritual o, Kingdom by, Rite r) {
        if (!r.curse()) {
            state.record(new ChronicleEntry(state.day(), ChronicleKind.RITUAL_HELD, List.of(by.name(), r.title())));
            return;
        }
        for (Kingdom k : state.standingKingdoms()) {
            if (!k.id().equals(by.id())) {
                state.changeRelation(KingdomPair.of(k.id(), by.id()), k.id().equals(o.on()) ? HATRED : DREAD);
            }
        }
        state.record(new ChronicleEntry(state.day(), ChronicleKind.LAND_CURSED, List.of(by.name(), state.kingdoms().get(o.on()).name(), r.title())));
    }
}
