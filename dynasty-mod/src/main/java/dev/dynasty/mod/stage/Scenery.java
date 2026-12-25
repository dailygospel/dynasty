package dev.dynasty.mod.stage;

import dev.dynasty.mod.band.Raid;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.vault.Crown;
import dev.dynasty.mod.vault.DelveDirector;
import dev.dynasty.rpg.story.Scenes;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.Sundered;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Finds room in this land for the stories of the six peoples as {@code scenes.json} tells them, puts their people and things there,
 * and begins their fights. Where a story takes place is decided once and kept with the campaign.
 */
public final class Scenery {
    private static final String PLACE = "scene/";
    private static final String SET = "set/";
    private static final int CHECK = 20;
    /** How near somebody has to be for a place to be made ready. */
    private static final double SEEN = 90;
    private static final int ROOM = 16;
    private static final double THERE = 20;
    /** Ticks after a fight was lost until being there is enough to begin it again. */
    private static final int BREATH = 1200;
    private static final Map<String, Long> LOST = new HashMap<>();

    private static Campaign known;
    private static final Map<String, Integer> FOUND = new HashMap<>();

    private Scenery() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Scenery::tick);
    }

    private static Scenes rules() {
        return Campaign.rules().scenes();
    }

    // ---- where

    /** The number of the settlement or the place under the land that was given to a place in a story; -1 if there is none for it. */
    private static int number(Campaign c, Scenes.Place p) {
        if (known != c) {
            known = c;
            FOUND.clear();
            LOST.clear();
            String start = PLACE;
            c.marks().stream().filter(m -> m.startsWith(start)).forEach(m -> {
                String[] w = m.substring(start.length()).split("/");
                FOUND.put(w[0], Integer.parseInt(w[1]));
            });
        }
        Integer at = FOUND.get(p.id());
        if (at == null || at >= 0 && isLost(c, p, at)) {
            int now = p.kind() == Scenes.Kind.DELVE ? delve(c, p) : settlement(c, p);
            c.marks().removeIf(m -> m.startsWith(PLACE + p.id() + "/"));
            if (now >= 0) {
                c.marks().add(PLACE + p.id() + "/" + now);
            }
            FOUND.put(p.id(), now);
            return now;
        }
        return at;
    }

    private static boolean isLost(Campaign c, Scenes.Place p, int at) {
        return p.kind() == Scenes.Kind.DELVE ? DelveDirector.isForsaken(c, at) : c.settlement(new SettlementId(at)).ruined();
    }

    /** The settlement of that people nearest to where everything began, of the right sort if they have one, with all the rooms their stories need there. */
    private static int settlement(Campaign c, Scenes.Place p) {
        SettlementSite home = c.sim().map().site(c.homeland().home());
        return c.sim().state().settlements().values().stream().filter(s -> !s.ruined() && s.culture().path().equals(p.culture()))
                .min(Comparator.<Settlement>comparingInt(s -> s.type().name().equalsIgnoreCase(p.site()) ? 0 : 1).thenComparingInt(s -> lacks(c, p, s)).thenComparingDouble(s -> {
                    SettlementSite at = c.sim().map().site(s.id());
                    return Math.hypot(at.x() - home.x(), at.z() - home.z());
                })).map(s -> s.id().value()).orElse(-1);
    }

    /** How many of the rooms that stories want in one place are not there. All places of one sort among one people are in the same settlement, so they are asked for together. */
    private static int lacks(Campaign c, Scenes.Place p, Settlement s) {
        SitePlan plan = c.plan(s.id());
        return (int) rules().places().values().stream().filter(o -> isBeside(o, p) && wanted(plan, o.spots()) == null).count();
    }

    /** Whether a place is in the same settlement as another one, or is that place. */
    private static boolean isBeside(Scenes.Place o, Scenes.Place p) {
        return o.kind() == Scenes.Kind.INDOORS && o.culture().equals(p.culture()) && o.site().equals(p.site());
    }

    private static int delve(Campaign c, Scenes.Place p) {
        int near = number(c, rules().places().get(p.near()));
        if (near < 0) {
            return -1;
        }
        Set<Integer> taken = new HashSet<>();
        for (Sundered part : Sundered.values()) {
            Delve d = Crown.place(c, part);
            if (d != null) {
                taken.add(d.place());
            }
        }
        rules().places().values().stream().filter(o -> o.kind() == Scenes.Kind.DELVE && !o.id().equals(p.id())).forEach(o -> taken.add(FOUND.getOrDefault(o.id(), -1)));
        SettlementSite s = c.sim().map().site(new SettlementId(near));
        return c.land().delves().stream().filter(d -> !taken.contains(d.place()) && !DelveDirector.isForsaken(c, d.place()))
                // One of the right kind that nobody has been to; then any other that will do.
                .min(Comparator.<Delve>comparingInt(d -> (d.kind().equals(p.delve()) ? 0 : 2) + (DelveDirector.isCleared(c, d.place()) ? 1 : 0)).thenComparingDouble(d -> Math.hypot(d.x() - s.x(), d.z() - s.z())))
                .map(Delve::place).orElse(-1);
    }

    private static Optional<Delve> under(Campaign c, Scenes.Place p) {
        int n = number(c, p);
        return c.land().delves().stream().filter(d -> d.place() == n).findFirst();
    }

    /**
     * @param c campaign
     * @param id a place in a story
     * @return whether this land has it
     */
    public static boolean has(Campaign c, String id) {
        Scenes.Place p = rules().places().get(id);
        return p != null && number(c, p.kind() == Scenes.Kind.OPEN ? rules().places().get(p.near()) : p) >= 0;
    }

    /**
     * @param c campaign
     * @return what the places are called, by the names that stand for them in texts
     */
    public static Map<String, String> names(Campaign c) {
        Map<String, String> out = new HashMap<>();
        for (Scenes.Place p : rules().places().values()) {
            Scenes.Place by = p.kind() == Scenes.Kind.OPEN ? rules().places().get(p.near()) : p;
            int n = number(c, by);
            out.put(p.id(), n < 0 ? "" : by.kind() == Scenes.Kind.DELVE ? c.sim().map().pointsOfInterest().get(n).name() : c.settlement(new SettlementId(n)).name());
        }
        return out;
    }

    /** The exact spot; null if this land has no such place. */
    private static Spot spot(Campaign c, String at) {
        Scenes.Place p = rules().place(at);
        if (!has(c, p.id())) {
            return null;
        }
        return switch (p.kind()) {
            case INDOORS -> indoors(c.plan(new SettlementId(number(c, p))), p);
            case OPEN -> {
                BlockPos b = Grounds.work(c, PLACE + p.id(), new SettlementId(number(c, rules().places().get(p.near()))));
                yield new Spot(b.getX(), b.getY(), b.getZ(), 0);
            }
            case DELVE -> under(c, p).map(d -> at.endsWith(Scenes.END) ? d.last().spots("lord").getFirst() : d.step()).orElse(null);
        };
    }

    /** The first of these spots that a settlement has; null if it has none of them. */
    private static Spot wanted(SitePlan plan, List<String> wanted) {
        for (String w : wanted) {
            String[] x = w.split("/");
            List<Spot> all = new ArrayList<>();
            for (SitePlan.Piece piece : plan.pieces()) {
                String id = piece.blueprint().id();
                // People, sort of settlement, building.
                if (id.substring(id.lastIndexOf('/') + 1).startsWith(x[0])) {
                    piece.blueprint().anchors().stream().filter(a -> a.kind().equals(x[1])).forEach(a -> all.add(piece.spot(a)));
                }
            }
            if (!all.isEmpty()) {
                return all.get(Integer.parseInt(x[2]) % all.size());
            }
        }
        return null;
    }

    /**
     * @param c campaign
     * @param p a place inside a house
     * @return whether the settlement it was given has the room that its story speaks of, not only some floor to stand on
     */
    static boolean hasRoom(Campaign c, Scenes.Place p) {
        return wanted(c.plan(new SettlementId(number(c, p))), p.spots()) != null;
    }

    private static Spot indoors(SitePlan plan, Scenes.Place p) {
        Spot there = wanted(plan, p.spots());
        if (there != null) {
            return there;
        }
        // Every settlement has somewhere to stand, and what belongs into different houses does not lie in one.
        List<Spot> floors = new ArrayList<>();
        for (SitePlan.Piece piece : plan.pieces()) {
            piece.blueprint().anchors().stream().filter(a -> a.kind().equals("floor")).findFirst().ifPresent(a -> floors.add(piece.spot(a)));
        }
        if (!floors.isEmpty()) {
            List<String> homeless = rules().places().values().stream().filter(o -> isBeside(o, p) && wanted(plan, o.spots()) == null).map(Scenes.Place::id).sorted().toList();
            return floors.get(homeless.indexOf(p.id()) % floors.size());
        }
        SettlementSite s = plan.info().site();
        return new Spot(s.x(), s.groundY(), s.z(), 0);
    }

    private static Vec3 where(Campaign c, Scenes.Part p) {
        Spot s = spot(c, p.at());
        return s == null ? null : Marks.point(Crown.beside(s, p.right(), p.back()));
    }

    /**
     * @param c campaign
     * @param mark a part, a fight or a place in a story
     * @return where it is just now; null if it is nowhere
     */
    static Vec3 where(Campaign c, String mark) {
        Scenes.Part p = rules().parts().containsKey(mark) ? rules().parts().get(mark)
                // One name for several: three coins, three fires.
                : rules().parts().values().stream().filter(x -> x.id().startsWith(mark + "_") && isDue(x)).findFirst().orElse(null);
        if (p != null) {
            Entity e = Cast.here(p.id());
            if (e != null) {
                return e.position();
            }
            // Nobody walks through the rock to what lies at the end of a place.
            if (isDue(p)) {
                return where(c, p.at().endsWith(Scenes.END) ? p.at().substring(0, p.at().length() - Scenes.END.length()) : p.at());
            }
            if (!rules().fights().containsKey(mark)) {
                return null;
            }
        }
        // What is fought for and what is found there afterwards may have the same name.
        Scenes.Fight f = rules().fights().get(mark);
        if (f != null) {
            return Raid.is(mark) ? Raid.foremost().orElseGet(() -> where(c, f.at())) : where(c, f.at());
        }
        if (rules().place(mark) == null) {
            return null;
        }
        Spot s = spot(c, mark);
        return s == null ? null : Marks.point(s);
    }

    // ---- who

    /** Whether a part has somewhere to be: whoever walks with a player is there already, and what has been taken is gone. */
    private static boolean isDue(Scenes.Part p) {
        if (Campaign.rules().companions().containsKey(p.role())) {
            return Cast.any(p::due) && !Cast.any(h -> h.value("companion:" + p.role()) > 0 || h.value("governs:" + p.role()) > 0);
        }
        return Cast.any(h -> p.due(h) && !(p.role().isEmpty() && h.saga().flags().contains(p.taken())));
    }

    /** Nobody stands in an empty field: first there has to be something in it. Nor does anybody lie down where others fight. */
    private static boolean isReady(Campaign c, Scenes.Place p) {
        return p.kind() != Scenes.Kind.OPEN || c.marks().contains(set(c, p)) && rules().fights().values().stream().noneMatch(f -> f.at().equals(p.id()) && Raid.is(f.id()));
    }

    private static String set(Campaign c, Scenes.Place p) {
        return SET + p.id() + "/" + number(c, rules().places().get(p.near()));
    }


    /** @return everybody and everything of these stories, ready to be put on */
    static List<Cast.Part> parts() {
        List<Cast.Part> out = new ArrayList<>();
        for (Scenes.Part p : rules().parts().values()) {
            boolean end = p.at().endsWith(Scenes.END);
            out.add(new Cast.Part(p.id(), c -> isDue(p) && has(c, rules().place(p.at()).id()) && isReady(c, rules().place(p.at())) && (!end || under(c, rules().place(p.at())).filter(d -> DelveDirector.isCleared(c, d.place())).isPresent()),
                    c -> where(c, p), c -> enter(c, p)));
        }
        return out;
    }

    /**
     * Beside a place in a house there may be a wall or a furnace, or somebody at work: the nearest spot on the same floor where a thing can be seen and nobody stands on it.
     *
     * @param c campaign
     * @param at where it should lie
     * @param busy where people work and sit
     * @return where it lies
     */
    static Vec3 clear(Campaign c, Vec3 at, Set<BlockPos> busy) {
        BlockPos b = BlockPos.containing(at);
        return BlockPos.betweenClosedStream(b.offset(-3, 0, -3), b.offset(3, 0, 3)).map(BlockPos::immutable).filter(x -> !busy.contains(x))
                .filter(x -> c.level().getBlockState(x).getCollisionShape(c.level(), x).isEmpty() && c.level().getBlockState(x.below()).isFaceSturdy(c.level(), x.below(), Direction.UP))
                .min(Comparator.comparingDouble(x -> x.distSqr(b))).filter(x -> !x.equals(b)).map(Vec3::atBottomCenterOf).orElse(at);
    }

    /** Where the people of a settlement are during the day. */
    private static Set<BlockPos> busy(Campaign c, Scenes.Place p) {
        return p.kind() != Scenes.Kind.INDOORS ? Set.of() : c.folk(c.plan(new SettlementId(number(c, p)))).stream().flatMap(r -> Stream.concat(r.work().stream(), r.leisure().stream()))
                .map(s -> new BlockPos(s.spot().x(), s.spot().y(), s.spot().z())).collect(Collectors.toSet());
    }

    private static Entity enter(Campaign c, Scenes.Part p) {
        Vec3 at = where(c, p);
        if (p.role().isEmpty()) {
            boolean open = rules().place(p.at()).kind() == Scenes.Kind.OPEN;
            return Cast.thing(c, open ? Vec3.atBottomCenterOf(Footing.ground(c.level(), (int) Math.floor(at.x), (int) Math.floor(at.z))) : clear(c, at, busy(c, rules().place(p.at()))), p.item(), p.talk());
        }
        Spot s = Crown.beside(spot(c, p.at()), p.right(), p.back());
        if (rules().place(p.at()).kind() == Scenes.Kind.OPEN) {
            s = new Spot(s.x(), Footing.ground(c.level(), s.x(), s.z()).getY(), s.z(), s.side());
        }
        String title = p.title().isEmpty() ? null : "dynasty.title." + p.title();
        boolean beaten = p.fights() && Cast.any(h -> h.saga().flags().contains(p.beaten()));
        Purpose why = p.fights() ? new Duellist(p.talk(), title, p.beaten(), p::due) : new Purpose() {
            @Override
            public String talk(HumanoidNpc who, ServerPlayer player) {
                return p.talk();
            }

            @Override
            public String title() {
                return title;
            }
        };
        HumanoidNpc npc = Cast.person(c, p.role(), p.name(), why, s, p.clip(), p.sits() ? Rest.SIT : Rest.STAND);
        npc.setLook(p.woman(), 2);
        if (p.fights()) {
            npc.toughen(p.tough());
            npc.setHomeTo(BlockPos.containing(at), 14);
        }
        if (beaten) {
            Duellist.kneel(npc, why);
        }
        return npc;
    }

    // ---- what is fought for

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 0 || !server.tickRateManager().runsNormally()) {
            return;
        }
        prepare(c);
        report(c);
        for (Scenes.Fight f : rules().fights().values()) {
            if (!f.arrival() || c.level().getGameTime() < LOST.getOrDefault(f.id(), 0L)) {
                continue;
            }
            for (Hero h : Heroes.all()) {
                if (due(h, f) && h.player().isAlive() && !h.player().isSpectator() && has(c, f.at())) {
                    Vec3 at = where(c, f.at());
                    if (Math.hypot(at.x - h.player().getX(), at.z - h.player().getZ()) < THERE) {
                        begin(c, f, h);
                        return;
                    }
                }
            }
        }
    }

    /** Builds what stands in open places as soon as a story needs one and somebody is close. */
    private static void prepare(Campaign c) {
        for (Scenes.Place p : rules().places().values()) {
            if (p.kind() != Scenes.Kind.OPEN || !has(c, p.id()) || c.marks().contains(set(c, p))
                    || rules().parts().values().stream().noneMatch(x -> x.at().equals(p.id()) && isDue(x)) && rules().fights().values().stream().noneMatch(f -> f.at().equals(p.id()) && Cast.any(h -> due(h, f)))) {
                continue;
            }
            Vec3 at = where(c, p.id());
            BlockPos b = BlockPos.containing(at);
            if (Footing.near(c.level(), at, SEEN) && c.level().hasChunksAt(b.offset(-ROOM, 0, -ROOM), b.offset(ROOM, 0, ROOM))) {
                c.marks().add(set(c, p));
                Sets.build(c.level(), b, p.set());
            }
        }
    }

    /** Whoever asks for the end of something that has already come to one is told so. */
    private static void report(Campaign c) {
        for (Scenes.Place p : rules().places().values()) {
            if (p.kind() == Scenes.Kind.DELVE && FOUND.getOrDefault(p.id(), -1) >= 0 && DelveDirector.isCleared(c, FOUND.get(p.id()))) {
                Heroes.all().forEach(h -> {
                    if (h.isMade() && h.saga().quests().awaits(Campaign.rules().quests(), p.event())) {
                        h.hear(p.event());
                        h.sync();
                    }
                });
            }
        }
    }

    /**
     * Sets fire to the beacon somebody stands before.
     *
     * @param h who
     */
    static void kindle(Hero h) {
        Campaign c = h.campaign();
        rules().places().values().stream().filter(p -> p.set().equals("beacon") && has(c, p.id())).map(p -> where(c, p.id()))
                .min(Comparator.comparingDouble(at -> at.distanceToSqr(h.player().position()))).ifPresent(at -> Sets.kindle(c.level(), BlockPos.containing(at)));
    }

    /**
     * It was for nothing, and it shows.
     *
     * @param c campaign
     * @param f what was fought for
     */
    public static void lost(Campaign c, Scenes.Fight f) {
        if (rules().place(f.at()).set().equals("beacon")) {
            Sets.douse(c.level(), BlockPos.containing(where(c, f.at())));
        }
    }

    private static boolean due(Hero h, Scenes.Fight f) {
        return h.isMade() && f.when().stream().allMatch(x -> x.holds(h));
    }

    /**
     * Somebody has given the word.
     *
     * @param h who
     * @param id the fight they are ready for
     */
    static void fight(Hero h, String id) {
        Scenes.Fight f = rules().fights().get(id);
        if (due(h, f) && has(h.campaign(), rules().place(f.at()).id())) {
            begin(h.campaign(), f, h);
        }
    }

    private static void begin(Campaign c, Scenes.Fight f, Hero h) {
        Vec3 at = where(c, f.at());
        LOST.put(f.id(), c.level().getGameTime() + BREATH);
        Raid.begin(c, f, Footing.ground(c.level(), (int) Math.floor(at.x), (int) Math.floor(at.z)), h);
    }
}
