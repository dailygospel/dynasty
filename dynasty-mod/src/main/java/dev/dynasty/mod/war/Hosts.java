package dev.dynasty.mod.war;

import dev.dynasty.content.TroopKind;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.MarchGoal;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.travel.Wayfaring;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.war.Roster;
import dev.dynasty.strategy.war.Sieges;
import dev.dynasty.strategy.war.Warfare;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.people.Stop.Rest;
import dev.dynasty.terrain.Curtain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Hosts on their way: a column on the road, or a camp outside the walls, for whoever comes near enough to see it. */
public final class Hosts {
    private static final int CHECK = 20;
    private static final double COME = 112;
    private static final double GO = 160;
    /** The head of a column; the rest is behind the next hill. */
    private static final int COLUMN = 34;
    private static final int CAMP = 30;
    private static final int HOUR = 1000;
    private static final int ABREAST = 3;

    /** People who are here for a host, what it was doing when they came, and what they have put up; null on the road. */
    private record Seen(Host.Stage stage, List<HumanoidNpc> people, Encampment camp) {
        void go() {
            people.forEach(Warhorse::dismiss);
            if (camp != null) {
                camp.strike();
            }
        }
    }

    private static final Map<Integer, Seen> HERE = new HashMap<>();
    private static final Map<Integer, BlockPos> CAMPS = new HashMap<>();
    /** The camps of those who besiege somebody. */
    private static final Map<Integer, BlockPos> LEAGUERS = new HashMap<>();

    private Hosts() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Hosts::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> Encampment.douse(s.overworld()));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            HERE.clear();
            CAMPS.clear();
            LEAGUERS.clear();
        });
    }

    /** One of a host. */
    private record Member(LordId marshal, boolean leads) implements Purpose {
        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return leads ? "marshal" : "trooper";
        }

        @Override
        public LordId lord() {
            return marshal;
        }

        @Override
        public String title() {
            return leads ? "dynasty.title.marshal" : null;
        }
    }

    private static boolean marches(Campaign c, Host h) {
        long hour = c.sim().clock().tick() % 24;
        return (h.stage() == Host.Stage.MARCHING || h.stage() == Host.Stage.HOMEWARD) && hour >= Wayfaring.DAWN && hour < Wayfaring.DUSK;
    }

    /**
     * @param c campaign
     * @param h a host
     * @return where it is this very moment: x, z, heading x, heading z
     */
    public static double[] where(Campaign c, Host h) {
        double further = marches(c, h) ? c.level().getOverworldClockTime() % HOUR / (double) HOUR * Warfare.PACE : 0;
        if (h.stage() == Host.Stage.BESIEGING && Leaguer.curtain(c, h.at()) != null) {
            Curtain k = Leaguer.curtain(c, h.at());
            BlockPos camp = LEAGUERS.computeIfAbsent(h.id(), id -> leaguer(k));
            return new double[] {camp.getX() + 0.5, camp.getZ() + 0.5, k.inX(), k.inZ()};
        }
        if (h.stage() == Host.Stage.GATHERING || h.stage() == Host.Stage.WAITING) {
            BlockPos camp = camp(c, h);
            SettlementSite s = c.sim().map().site(h.at());
            double d = Math.max(1, Math.hypot(camp.getX() - s.x(), camp.getZ() - s.z()));
            return new double[] {camp.getX() + 0.5, camp.getZ() + 0.5, (s.x() - camp.getX()) / d, (s.z() - camp.getZ()) / d};
        }
        return Warfare.position(c.sim().state(), c.sim().map(), h, further);
    }

    /** Out of bowshot of the gate, beside the road, where the ground is most even. */
    private static BlockPos leaguer(Curtain k) {
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        for (int u = -44; u <= 44; u += 4) {
            for (int v = Sieges.CAMP + 8; v <= Sieges.CAMP + 40; v += 8) {
                BlockPos at = Footing.guess((int) k.x(u, -v), (int) k.z(u, -v));
                double cost = (v - Sieges.CAMP) * 0.12 + Math.abs(u) * 0.05 + (Math.abs(u) < 12 ? 3 : 0) + uneven(at);
                if (cost < least) {
                    least = cost;
                    best = at;
                }
            }
        }
        return best;
    }

    private static double uneven(BlockPos at) {
        double cost = 0;
        for (int k = 0; k < 8; k++) {
            int x = at.getX() + (int) (Math.cos(k * Math.PI / 4) * 12);
            int z = at.getZ() + (int) (Math.sin(k * Math.PI / 4) * 12);
            cost += Math.abs(Footing.guess(x, z).getY() - at.getY()) + (LiveLand.model().map().terrainAt(x, z).isWater() ? 20 : 0);
        }
        return cost;
    }

    /** The flattest dry ground outside the walls. */
    private static BlockPos camp(Campaign c, Host h) {
        return CAMPS.computeIfAbsent(h.id(), id -> {
            SettlementSite s = c.sim().map().site(h.at());
            double reach = c.plan(h.at()).reach() + 34;
            BlockPos best = null;
            double least = Double.MAX_VALUE;
            for (int i = 0; i < 24; i++) {
                double a = (i + h.id() * 0.37) * Math.PI / 12;
                for (double r = reach; r < reach + 60; r += 20) {
                    int x = (int) (s.x() + Math.cos(a) * r);
                    int z = (int) (s.z() + Math.sin(a) * r);
                    BlockPos at = Footing.guess(x, z);
                    double cost = (r - reach) * 0.05 + uneven(at);
                    if (cost < least) {
                        least = cost;
                        best = at;
                    }
                }
            }
            return best;
        });
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 13) {
            return;
        }
        ServerLevel level = c.level();
        Map<Integer, Host> hosts = c.sim().state().hosts();
        HERE.entrySet().removeIf(e -> {
            Host h = hosts.get(e.getKey());
            Seen seen = e.getValue();
            if (h != null && h.stage() == Host.Stage.FACING && seen.stage == Host.Stage.BESIEGING) {
                // They have gone to storm the walls; their tents stay.
                seen.people.forEach(Warhorse::dismiss);
                seen.people.clear();
                return false;
            }
            seen.people.removeIf(HumanoidNpc::isRemoved);
            boolean changed = h == null || h.stage() == Host.Stage.FACING || camps(h.stage()) != camps(seen.stage);
            // Nobody vanishes before somebody's eyes, unless the same people are about to stand in a line of battle.
            boolean near = seen.people.stream().anyMatch(n -> Footing.near(level, n.position(), GO));
            boolean gone = !near || changed && (h != null && h.stage() == Host.Stage.FACING || seen.people.stream().allMatch(n -> Footing.unseen(level, n.position())));
            if (gone) {
                seen.go();
            }
            return gone;
        });
        CAMPS.keySet().retainAll(hosts.keySet());
        LEAGUERS.keySet().retainAll(hosts.keySet());
        for (Host h : hosts.values()) {
            if (h.stage() == Host.Stage.FACING || Theatre.holds(h.id()) || HERE.containsKey(h.id()) || h.stage() == Host.Stage.GATHERING && h.troops().size() == 0) {
                continue;
            }
            double[] at = where(c, h);
            BlockPos g = new BlockPos((int) at[0], level.getSeaLevel(), (int) at[1]);
            if (Footing.near(level, new Vec3(at[0], 0, at[1]), COME) && level.isPositionEntityTicking(g) && level.hasChunksAt(g.offset(-24, 0, -24), g.offset(24, 0, 24))) {
                HERE.put(h.id(), camps(h.stage()) ? encamp(c, h, at) : new Seen(h.stage(), column(c, h, at), null));
            }
        }
    }

    private static boolean camps(Host.Stage s) {
        return s == Host.Stage.GATHERING || s == Host.Stage.WAITING || s == Host.Stage.BESIEGING;
    }

    /** A fair share of everybody, the best in front. */
    private static List<TroopKind> some(Roster all, int most) {
        List<TroopKind> out = new ArrayList<>();
        all.part(most).men().forEach((k, n) -> {
            for (int i = 0; i < n; i++) {
                out.add(k);
            }
        });
        out.sort(Comparator.comparingInt((TroopKind k) -> (k.rides() ? 0 : k.shoots() ? 20 : 10) - k.tier()));
        return out;
    }

    private static List<HumanoidNpc> column(Campaign c, Host h, double[] at) {
        List<HumanoidNpc> out = new ArrayList<>();
        Muster m = Theatre.muster(c, h);
        List<TroopKind> men = some(h.troops(), COLUMN);
        float yaw = (float) Math.toDegrees(Math.atan2(-at[2], at[3]));
        double back = 0;
        for (int i = -1; i < men.size(); i++) {
            boolean rides = i < 0 || men.get(i).rides();
            int wide = i < 0 ? 1 : rides ? 2 : ABREAST;
            int file = i < 0 ? 0 : i % wide;
            if (file == 0 && i >= 0) {
                back += rides ? 3.4 : 1.9;
            }
            double behind = back;
            double side = i < 0 ? 0 : (file - (wide - 1) / 2.0) * (rides ? 2.2 : 1.4);
            Vec3 to = MarchGoal.file(at, behind, side);
            BlockPos g = Footing.ground(c.level(), (int) Math.floor(to.x), (int) Math.floor(to.z));
            HumanoidNpc npc = member(c, h, m, i < 0 ? TroopKind.LANCER : men.get(i), i < 0, Vec3.atBottomCenterOf(g), yaw,
                    n -> new MarchGoal(n, () -> c.sim().state().hosts().get(h.id()) instanceof Host now ? MarchGoal.file(where(c, now), behind - 5, side) : null,
                            () -> c.sim().state().hosts().get(h.id()) instanceof Host now && marches(c, now)));
            Warhorse.under(c.level(), npc, null, m.arms());
            if (i == 0 && !men.get(i).shoots()) {
                npc.bear(m.arms());
            }
            out.add(npc);
        }
        return out;
    }

    private static Seen encamp(Campaign c, Host h, double[] at) {
        List<HumanoidNpc> out = new ArrayList<>();
        Muster m = Theatre.muster(c, h);
        List<TroopKind> men = some(h.troops(), CAMP);
        // They sit in messes of five, each around a pot of its own.
        Encampment camp = new Encampment(c.level(), at, m.arms(), Math.max(1, (men.size() + 4) / 5));
        HumanoidNpc marshal = member(c, h, m, TroopKind.LANCER, true, camp.door(), (float) Math.toDegrees(Math.atan2(-at[2], at[3])), n -> null);
        // Nobody receives guests with a lance in hand.
        marshal.draw(true);
        out.add(marshal);
        for (int i = 0; i < men.size(); i++) {
            Vec3 fire = camp.messes().get(i / 5);
            double b = (i % 5 + 0.3 * (i / 5)) * Math.PI * 2 / 5;
            Vec3 to = on(c, fire.x + Math.cos(b) * 2.1, fire.z + Math.sin(b) * 2.1);
            float yaw = (float) Math.toDegrees(Math.atan2(-(fire.x - to.x), fire.z - to.z));
            HumanoidNpc npc = member(c, h, m, men.get(i), false, to, yaw, n -> null);
            String[] clips = {"arms_crossed", "talk", "warm_hands", "idle", "warm_hands"};
            npc.pose(clips[(i + h.id()) % 5], Rest.STAND);
            // The racks are there for a reason.
            npc.layDownArms();
            out.add(npc);
        }
        return new Seen(h.stage(), out, camp);
    }

    private static Vec3 on(Campaign c, double x, double z) {
        return Vec3.atBottomCenterOf(Footing.ground(c.level(), (int) Math.floor(x), (int) Math.floor(z)));
    }

    private static HumanoidNpc member(Campaign c, Host h, Muster m, TroopKind kind, boolean leads, Vec3 at, float yaw,
                                      java.util.function.Function<HumanoidNpc, net.minecraft.world.entity.ai.goal.Goal> goal) {
        HumanoidNpc npc = Cast.stand(c, m.troop(kind).role(), leads ? m.captains().getFirst().name() : "", at, yaw);
        npc.setLook(c.level().getRandom().nextInt(1 << 16));
        npc.wear(m.arms(), false);
        npc.setOpen(true);
        npc.give(new Member(h.marshal(), leads), goal.apply(npc));
        c.level().addFreshEntity(npc);
        return npc;
    }
}
