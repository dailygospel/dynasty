package dev.dynasty.mod.holding;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.RoutineGoal;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Building;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.holding.Governor;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.Blueprint;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.people.Stop;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The people who come to a holding because of whoever runs it: one in each new building, a steward, and a governor. */
final class Keepers {
    private static final double COME = 64;
    private static final double GO = 110;
    private static final int OPENS = 390;
    private static final int CLOSES = 1230;
    private static final int LATE = 1410;
    /** How well the light reaches a steward's desk: whatever is that high up belongs to the lord. */
    private static final int GROUND_FLOOR = 3;

    /**
     * Who works in a building.
     *
     * @param role who they are
     * @param dialogue what they talk about
     * @param fitting where they stand
     * @param clip what they do there
     * @param facing whether they look at it, rather than have it behind them
     */
    private record Trade(String role, String dialogue, String fitting, String clip, boolean facing) {
    }

    private static final Map<String, Trade> TRADES = Map.of(
            "smithy", new Trade("smith", "smith", "anvil", "work_hammer", true),
            "market", new Trade("merchant", "merchant", "barrel", "", false),
            "chapel", new Trade("priest", "priest", "lectern", "", true),
            "inn", new Trade("innkeeper", "innkeeper", "barrel", "work_counter", false),
            "mill", new Trade("commoner", "villager", "grindstone", "work_counter", true),
            "farm", new Trade("commoner", "villager", "hay", "work_sweep", true),
            "stable", new Trade("commoner", "villager", "hay", "work_sweep", true),
            "mage_tower", new Trade("magister", "magister", "lectern", "", true),
            "guild", new Trade("merchant", "merchant", "lectern", "", true),
            "barracks", new Trade("guard", "guard", "barrel", "arms_crossed", false));

    private static final Map<String, HumanoidNpc> HERE = new HashMap<>();
    /** Where somebody can stand in a building, for as long as nobody changes it. */
    private static final Map<String, Optional<Spot>> SPOTS = new HashMap<>();

    private Keepers() {
    }

    static void clear() {
        HERE.clear();
        SPOTS.clear();
    }

    /** @param k a building that was changed; whoever works there looks for a new place */
    static void moved(Builders.Key k) {
        SPOTS.remove(name(k));
    }

    private static String name(Builders.Key k) {
        return k.at().value() + "/" + k.id();
    }

    /** Everybody who should be somewhere is, as soon as a player comes near; whoever should not be goes unseen. */
    static void tick(Campaign c) {
        Set<String> wanted = new HashSet<>();
        List<Settlement> held = c.sim().state().clans().values().stream().filter(Clan::player).flatMap(o -> c.sim().state().holdings(o.id()).stream()).toList();
        for (Settlement s : held) {
            // Somebody keeps the books from the first hour, before there is anything in them.
            Optional<Estate> e = Optional.ofNullable(c.sim().state().estates().get(s.id()));
            for (Building b : e.map(Estate::buildings).orElse(List.of())) {
                Trade t = TRADES.get(b.function());
                if (t != null && b.stands() && Builders.isDone(c, s.id(), b) && open(c, b.function())) {
                    keeper(c, new Builders.Key(s.id(), b.id()), b, t, s, wanted);
                }
            }
            SitePlan plan = c.plan(s.id());
            if (s.type() != SettlementType.VILLAGE) {
                String name = "steward/" + s.id().value();
                wanted.add(name);
                enter(c, name, () -> steward(plan), "reeve", called(c, s, s.id().value() * 31 + 5, false), s.id().value() * 5 + 2, new Office("steward", "dynasty.role.steward"), "arms_crossed");
            }
            e.flatMap(Estate::governor).filter(g -> Campaign.rules().companions().containsKey(g.who())).ifPresent(g -> {
                CompanionProfile p = Campaign.rules().companions().get(g.who());
                String name = "governor/" + g.who();
                wanted.add(name);
                enter(c, name, () -> beside(c, steward(plan)), p.role(), p.name(), 0, new Office(g.who(), "dynasty.role.governor"), "");
            });
        }
        HERE.entrySet().removeIf(e -> {
            HumanoidNpc npc = e.getValue();
            boolean away = !Footing.near(c.level(), npc.position(), GO);
            if (npc.isRemoved()) {
                return true;
            }
            if (npc.partner() == null && (away || !wanted.contains(e.getKey()) && Footing.unseen(c.level(), npc.position()))) {
                npc.discard();
                return true;
            }
            return false;
        });
    }

    private static boolean open(Campaign c, String function) {
        int m = c.minute();
        return m >= OPENS && m < (function.equals("inn") ? LATE : CLOSES) || function.equals("barracks");
    }

    private static void keeper(Campaign c, Builders.Key k, Building b, Trade t, Settlement s, Set<String> wanted) {
        Box x = b.box();
        if (!Inspector.isHere(c.level(), x)) {
            return;
        }
        SPOTS.computeIfAbsent(name(k), n -> find(c.level(), x, t)).ifPresent(at -> {
            wanted.add(name(k));
            int seed = s.id().value() * 97 + b.id() * 13;
            enter(c, name(k), () -> at, t.role, called(c, s, seed, seed % 2 != 0), seed, new Office(t.dialogue, null), t.clip);
        });
    }

    /** Somebody at their work, who is happy to talk and whom nobody can harm. */
    private record Office(String dialogue, String title) implements Purpose {
        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return dialogue;
        }
    }

    private static void enter(Campaign c, String name, java.util.function.Supplier<Spot> where, String role, String called, int look, Office office, String clip) {
        ServerLevel level = c.level();
        if (HERE.get(name) instanceof HumanoidNpc was && !was.isRemoved()) {
            return;
        }
        Spot at = where.get();
        BlockPos p = new BlockPos(at.x(), at.y(), at.z());
        if (!Footing.near(level, Vec3.atCenterOf(p), COME) || !level.isPositionEntityTicking(p)) {
            return;
        }
        Stop stop = new Stop(at, Optional.empty(), clip, Stop.Rest.STAND);
        HumanoidNpc npc = Cast.stand(c, role, called, Footing.on(level, at), at.yaw());
        npc.setLook(look % 2 != 0, look);
        npc.pose(clip, Stop.Rest.STAND);
        npc.setOpen(true);
        npc.setPermanentlyInvulnerable(true);
        npc.give(office, new RoutineGoal(npc, () -> stop));
        if (level.addFreshEntity(npc)) {
            HERE.put(name, npc);
        }
    }

    private static String called(Campaign c, Settlement s, int seed, boolean woman) {
        var names = c.sim().content().culture(s.culture()).names();
        List<String> from = woman ? names.female() : names.male();
        return from.get(Math.floorMod(seed * 7919, from.size()));
    }

    // ---- where

    /** A place to stand beside a fitting, with a floor below and room for a head. */
    private static Optional<Spot> find(ServerLevel level, Box x, Trade t) {
        for (BlockPos p : BlockPos.betweenClosed(x.x0(), x.y0(), x.z0(), x.x1(), x.y1(), x.z1())) {
            if (Fittings.kind(level.getBlockState(p)).equals(t.fitting)) {
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos at = p.relative(d);
                    if (free(level, at)) {
                        // Quarter turns from south, the way yaws are counted.
                        return Optional.of(new Spot(at.getX(), at.getY(), at.getZ(), (t.facing ? d.getOpposite() : d).get2DDataValue()));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static boolean free(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()
                && level.getFluidState(at).isEmpty() && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP);
    }

    /**
     * @param plan castle or town
     * @return where its steward is to be found: in the hall of a castle, by the guild hall of a town
     */
    static Spot steward(SitePlan plan) {
        for (String function : List.of("hall", "keep", "guild", "inn")) {
            for (SitePlan.Piece p : plan.pieces()) {
                if (p.blueprint().function().equals(function)) {
                    for (String kind : List.of("floor", "hearth")) {
                        for (Anchor a : p.blueprint().anchors()) {
                            if (a.kind().equals(kind) && a.reachable() && a.y() < GROUND_FLOOR && inside(p.blueprint(), a)) {
                                return p.spot(a);
                            }
                        }
                    }
                }
            }
        }
        BlockPos g = Footing.guess(plan.info().site().x() + 2, plan.info().site().z() + 2);
        return new Spot(g.getX(), g.getY(), g.getZ(), 0);
    }

    /** Not on the steps, nor in the grass beside the wall. */
    private static boolean inside(Blueprint b, Anchor a) {
        return Math.min(Math.min(a.x(), a.z()), Math.min(b.width() - 1 - a.x(), b.depth() - 1 - a.z())) > 1;
    }

    private static Spot beside(Campaign c, Spot s) {
        BlockPos at = new BlockPos(s.x(), s.y(), s.z());
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = at.relative(d, 2);
            if (free(c.level(), p) && free(c.level(), at.relative(d))) {
                return new Spot(p.getX(), p.getY(), p.getZ(), s.side());
            }
        }
        return s;
    }

    /**
     * @param c campaign
     * @param at a holding
     * @param name companion
     * @return whether they govern it
     */
    static boolean governs(Campaign c, SettlementId at, String name) {
        Estate e = c.sim().state().estates().get(at);
        return e != null && e.governor().map(Governor::who).filter(name::equals).isPresent();
    }

    /**
     * @param name companion
     * @return the body that sits in for them where they govern; null if nobody sees it
     */
    static HumanoidNpc governor(String name) {
        return HERE.get("governor/" + name);
    }
}
