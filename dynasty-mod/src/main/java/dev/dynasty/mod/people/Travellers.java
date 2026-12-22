package dev.dynasty.mod.people;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.travel.Wayfaring;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Lords on the road: whoever stands beside it when a party comes by sees it come, pass and go. */
public final class Travellers {
    private static final int CHECK = 20;
    private static final double COME = 96;
    private static final double GO = 130;
    private static final int ESCORT = 5;
    private static final int HOUR = 1000;

    private static final Map<LordId, List<HumanoidNpc>> HERE = new HashMap<>();

    private Travellers() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Travellers::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> HERE.clear());
    }

    /** Where a party is this very moment: x, z, heading x, heading z. */
    private static double[] where(Campaign c, Party p) {
        double further = c.level().getOverworldClockTime() % HOUR / (double) HOUR * Wayfaring.PACE;
        return p.position(c.sim().map(), further);
    }

    private static final class Rider implements Purpose {
        private final Campaign c;
        private final LordId leader;
        private final boolean lord;

        Rider(Campaign c, LordId leader, boolean lord) {
            this.c = c;
            this.leader = leader;
            this.lord = lord;
        }

        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return lord ? "lord" : "guard";
        }

        @Override
        public LordId lord() {
            return lord ? leader : null;
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            if (!lord) {
                c.sim().apply(new StrategicCommand.StrikeParty(leader, 1));
            }
        }

        @Override
        public boolean spared(HumanoidNpc who, LivingEntity by) {
            if (lord) {
                who.setHealth(who.getMaxHealth() * 0.3F);
            }
            return lord;
        }
    }

    /** Keeps up with the place where the strategic world has the party. */
    private static final class MarchGoal extends Goal {
        private final HumanoidNpc self;
        private final Campaign c;
        private final LordId leader;
        private final int place;
        private int repath;

        MarchGoal(HumanoidNpc self, Campaign c, LordId leader, int place) {
            this.self = self;
            this.c = c;
            this.leader = leader;
            this.place = place;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return c.sim().state().parties().get(leader) instanceof Party p && p.marching();
        }

        @Override
        public void tick() {
            Party p = c.sim().state().parties().get(leader);
            if (p == null || --repath > 0) {
                return;
            }
            repath = 15;
            double[] at = where(c, p);
            Vec3 to = spot(at, place, 5);
            BlockPos g = Footing.ground(c.level(), (int) Math.floor(to.x), (int) Math.floor(to.z));
            double d = Math.hypot(g.getX() - self.getX(), g.getZ() - self.getZ());
            if (d > 2) {
                self.getNavigation().moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, d > 12 ? 1.25 : 0.8);
            }
        }
    }

    private static Vec3 spot(double[] at, int place, double ahead) {
        double back = ahead - (place + 1) / 2 * 2.2;
        double side = place == 0 ? 0 : place % 2 == 0 ? 0.9 : -0.9;
        return new Vec3(at[0] + at[2] * back - at[3] * side, 0, at[1] + at[3] * back + at[2] * side);
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 7) {
            return;
        }
        ServerLevel level = c.level();
        HERE.entrySet().removeIf(e -> {
            e.getValue().removeIf(HumanoidNpc::isRemoved);
            Party p = c.sim().state().parties().get(e.getKey());
            boolean gone = p == null || !p.marching() || e.getValue().stream().noneMatch(n -> Footing.near(level, n.position(), GO));
            if (gone) {
                e.getValue().forEach(HumanoidNpc::discard);
            }
            return gone || e.getValue().isEmpty();
        });
        for (Party p : c.sim().state().parties().values()) {
            if (!p.marching() || HERE.containsKey(p.leader())) {
                continue;
            }
            double[] at = where(c, p);
            BlockPos g = new BlockPos((int) at[0], level.getSeaLevel(), (int) at[1]);
            if (Footing.near(level, new Vec3(at[0], 0, at[1]), COME) && level.isPositionEntityTicking(g) && level.hasChunksAt(g.offset(-14, 0, -14), g.offset(14, 0, 14))) {
                HERE.put(p.leader(), ride(c, p, at));
            }
        }
    }

    private static List<HumanoidNpc> ride(Campaign c, Party p, double[] at) {
        List<HumanoidNpc> out = new ArrayList<>();
        float yaw = (float) Math.toDegrees(Math.atan2(-at[2], at[3]));
        List<Troop> men = Campaign.rules().troops(c.sim().state().lords().get(p.leader()).culture().toString());
        for (int i = 0; i <= Math.min(ESCORT, p.soldiers()); i++) {
            Vec3 to = spot(at, i, 0);
            BlockPos g = Footing.ground(c.level(), (int) Math.floor(to.x), (int) Math.floor(to.z));
            String role = i == 0 ? "lord" : men.get(i < 3 ? 1 : i < 5 ? 0 : 3).role();
            HumanoidNpc npc = Cast.stand(c, role, i == 0 ? c.sim().state().lords().get(p.leader()).name() : "", Vec3.atBottomCenterOf(g), yaw);
            npc.setOpen(true);
            npc.give(new Rider(c, p.leader(), i == 0), new MarchGoal(npc, c, p.leader(), i));
            c.level().addFreshEntity(npc);
            out.add(npc);
        }
        return out;
    }
}
