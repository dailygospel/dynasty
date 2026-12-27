package dev.dynasty.mod.band;

import dev.dynasty.combat.Grade;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Retinue.Comrade;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.saga.Law;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.LandChunk;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Puts outlaws into the world. Every hideout on the map has a camp, manned by as many as the strategic world says; and now
 * and then a few of them wait beside a road. Two camps have a master with a name, who would rather talk first.
 */
public final class Bands {
    /** Blocks at which a camp comes to life: well before anybody can see it. */
    private static final int WAKE = 104;
    private static final int SLEEP = 150;
    private static final int CHECK = 40;
    /** More than this never stand in one camp at once. */
    private static final int CROWD = 7;
    private static final int GUARDS = 4;
    /** How often the last of a band had imperial steel. */
    private static final float OLD_STEEL = 0.3F;
    /** Ticks between two thoughts of robbing a traveller. */
    private static final int AMBUSH_CHECK = 1200;
    private static final int AMBUSH_CHANCE = 7;
    private static final int SETTLED = 150;
    private static final String ROOK = "rook";
    private static final String VANE = "vane";

    /** Camps that are awake, by hideout. */
    private static final Map<Integer, List<HumanoidNpc>> AWAKE = new HashMap<>();

    private static class Outlaw implements Purpose {
        private final Campaign c;
        private final int hideout;

        Outlaw(Campaign c, int hideout) {
            this.c = c;
            this.hideout = hideout;
        }

        String master() {
            return hideout == c.homeland().camp() ? ROOK : hideout == c.homeland().den() ? VANE : "";
        }

        /** While their master still talks, they let guests come and go. */
        boolean peace() {
            return master().equals(ROOK) && !c.marks().contains("rook_war") || master().equals(VANE) && !c.marks().contains("vane_war") && wanted(VANE, c);
        }

        @Override
        public boolean truce(HumanoidNpc who, LivingEntity other) {
            return (other instanceof Player || other instanceof HumanoidNpc npc && npc.purpose() instanceof Comrade) && peace();
        }

        @Override
        public void provoked(HumanoidNpc who, LivingEntity by) {
            if (peace()) {
                c.marks().add(master() + "_war");
                for (HumanoidNpc mate : AWAKE.getOrDefault(hideout, List.of())) {
                    mate.setTarget(by);
                }
            }
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            c.sim().apply(new StrategicCommand.StrikeOutlaws(hideout, 1));
            OutlawBand left = c.sim().state().outlaws().get(hideout);
            Hero h = Heroes.victor(who, by);
            if (h != null) {
                boolean last = left == null || left.strength() == 0 || AWAKE.getOrDefault(hideout, List.of()).stream().noneMatch(n -> n != who && n.isAlive());
                h.beaten(hideout, last);
                if (last) {
                    hoard(who);
                }
            }
        }
    }

    /** Whoever holds out longest sits on the best of what the band has taken; now and then that is old steel. */
    private static void hoard(HumanoidNpc who) {
        boolean old = who.getRandom().nextFloat() < OLD_STEEL;
        who.spawnAtLocation((ServerLevel) who.level(), new ItemStack(old ? DynastyItems.IMPERIAL_STEEL : DynastyItems.STEEL, old ? 1 : 2));
    }

    /** The one who leads. */
    private static final class Master extends Outlaw {
        private final String name;

        Master(Campaign c, int hideout, String name) {
            super(c, hideout);
            this.name = name;
        }

        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return name;
        }

        @Override
        public boolean spared(HumanoidNpc who, LivingEntity by) {
            if (!name.equals(VANE)) {
                return false;
            }
            // He has somebody to answer to before he dies.
            Hero h = Heroes.victor(who, by);
            if (h == null) {
                who.setHealth(who.getMaxHealth() * 0.3F);
                return true;
            }
            who.setHealth(1);
            who.setPermanentlyInvulnerable(true);
            who.setTarget(null);
            who.pose("yield", Rest.STAND);
            who.give(this, new net.minecraft.world.entity.ai.goal.Goal() {
                {
                    setFlags(java.util.EnumSet.of(Flag.MOVE));
                }

                @Override
                public boolean canUse() {
                    return true;
                }
            });
            h.saga().flags().add("vane_beaten");
            return true;
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            super.fallen(who, by);
            String kind = who.role().armour().id();
            who.spawnAtLocation((ServerLevel) who.level(), Make.set(new ItemStack(DynastyItems.get(kind + "_armour")), Grade.FINE));
            who.spawnAtLocation((ServerLevel) who.level(), Make.set(new ItemStack(DynastyItems.get(kind + "_helmet")), Grade.FINE));
            CampaignManager.campaign().marks().add(name + "_dead");
        }
    }

    private Bands() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Bands::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> AWAKE.clear());
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || !server.tickRateManager().runsNormally()) {
            return;
        }
        ServerLevel level = c.level();
        long now = server.getTickCount();
        if (now % CHECK == 0) {
            hideouts(c, level);
        }
        if (now % AMBUSH_CHECK == 0 && level.getDifficulty() != Difficulty.PEACEFUL) {
            for (ServerPlayer p : level.players()) {
                if (!p.isSpectator() && !p.isCreative() && level.getRandom().nextInt(AMBUSH_CHANCE) == 0) {
                    ambush(level, p);
                }
            }
        }
    }

    // ---- thieves among thieves

    /**
     * @param p a player
     * @param hideout a camp
     * @return whether one of the band is looking at them
     */
    public static boolean watched(ServerPlayer p, int hideout) {
        return Law.witness(p, AWAKE.getOrDefault(hideout, List.of())).isPresent();
    }

    /**
     * Somebody has a hand in the band's barrels. Outlaws call no guards.
     *
     * @param p who
     * @param hideout whose camp
     * @return whether they noticed just now; whatever truce there was is over then
     */
    public static boolean robbed(ServerPlayer p, int hideout) {
        List<HumanoidNpc> band = AWAKE.getOrDefault(hideout, List.of());
        HumanoidNpc saw = Law.witness(p, band).orElse(null);
        if (saw == null || band.stream().anyMatch(n -> n.getTarget() == p)) {
            return false;
        }
        saw.purpose().provoked(saw, p);
        band.stream().filter(HumanoidNpc::isAlive).forEach(n -> n.setTarget(p));
        return true;
    }

    // ---- hideouts

    private static boolean wanted(String master, Campaign c) {
        if (c.marks().contains(master + "_dead")) {
            return false;
        }
        if (master.equals(ROOK)) {
            return true;
        }
        for (Hero h : Heroes.all()) {
            if (h.isMade() && h.value("quest:iron") == 1) {
                return true;
            }
        }
        return false;
    }

    private static void hideouts(Campaign c, ServerLevel level) {
        List<PointOfInterest> places = c.sim().map().pointsOfInterest();
        AWAKE.entrySet().removeIf(e -> {
            PointOfInterest p = places.get(e.getKey());
            boolean swallowed = e.getValue().stream().anyMatch(Footing::isSwallowed);
            e.getValue().removeIf(n -> n.isRemoved());
            // Whoever sees less far than a camp is awake has the land under it put away. Nobody has been beaten by that.
            boolean gone = swallowed && (e.getValue().isEmpty() || !Footing.near(level, new Vec3(p.x(), 0, p.z()), WAKE));
            if (!gone && Footing.near(level, new Vec3(p.x(), 0, p.z()), SLEEP)) {
                return false;
            }
            e.getValue().forEach(HumanoidNpc::discard);
            return true;
        });
        for (OutlawBand b : c.sim().state().outlaws().values()) {
            PointOfInterest p = places.get(b.hideout());
            if (!Footing.near(level, new Vec3(p.x(), 0, p.z()), WAKE)) {
                continue;
            }
            String master = b.hideout() == c.homeland().camp() ? ROOK : b.hideout() == c.homeland().den() ? VANE : "";
            boolean led = !master.isEmpty() && wanted(master, c);
            List<HumanoidNpc> here = AWAKE.get(b.hideout());
            BlockPos at = new BlockPos(p.x(), level.getSeaLevel(), p.z());
            if (!level.hasChunksAt(at.offset(-16, 0, -16), at.offset(16, 0, 16)) || !level.isPositionEntityTicking(at)) {
                continue;
            }
            if (here == null) {
                here = new ArrayList<>();
                BlockPos fire = fire(c, level, b.hideout(), p);
                int count = led ? GUARDS : Math.min(CROWD, b.strength());
                AWAKE.put(b.hideout(), here);
                here.addAll(spawn(level, fire, count, 7, new Outlaw(c, b.hideout())));
            }
            if (here.isEmpty()) {
                // Whoever came to clear it has done so, even if the last of them burnt or fell and nobody struck the blow.
                for (Hero h : Heroes.all()) {
                    if (h.isMade() && h.player().position().distanceTo(new Vec3(p.x(), h.player().getY(), p.z())) < WAKE) {
                        h.beaten(b.hideout(), true);
                    }
                }
            }
            if (led && here.stream().noneMatch(n -> n.purpose() instanceof Master)) {
                BlockPos fire = Footing.ground(level, p.x(), p.z());
                Vec3 by = Vec3.atBottomCenterOf(Footing.ground(level, p.x() - 1, p.z() + 2));
                HumanoidNpc boss = dev.dynasty.mod.stage.Cast.stand(c, master, master.equals(ROOK) ? "The Rook" : "Gerard Vane", by, 0);
                boss.setOpen(true);
                boss.give(new Master(c, b.hideout(), master), null);
                boss.setHomeTo(fire, 6);
                level.addFreshEntity(boss);
                here.add(boss);
            }
        }
    }

    /** Every camp is built once, when somebody first comes near. */
    private static BlockPos fire(Campaign c, ServerLevel level, int hideout, PointOfInterest p) {
        BlockPos ground = Footing.ground(level, p.x(), p.z());
        return c.marks().add("camp/" + hideout) ? Camp.build(level, ground, RandomSource.create(level.getSeed() ^ hideout * 341873128712L)) : ground;
    }

    // ---- ambushes

    private static void ambush(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.getRandom();
        if (LiveLand.model().vault().holds(player.getBlockX(), player.getBlockY(), player.getBlockZ())
                || LiveLand.model().delveAt(player.getBlockX(), player.getBlockY(), player.getBlockZ()) != null) {
            return;
        }
        for (SitePlan s : LiveLand.model().plans()) {
            int far = s.info().site().type() == SettlementType.VILLAGE ? SETTLED : SETTLED * 2;
            if (Math.hypot(s.info().site().x() - player.getX(), s.info().site().z() - player.getZ()) < far && !s.info().ruined()) {
                return;
            }
        }
        for (int tries = 0; tries < 24; tries++) {
            double a = random.nextDouble() * Math.PI * 2;
            double d = 42 + random.nextDouble() * 22;
            int x = (int) (player.getX() + Math.cos(a) * d);
            int z = (int) (player.getZ() + Math.sin(a) * d);
            LandChunk land = LiveLand.chunk(x >> 4, z >> 4);
            if (land.cover(LiveLand.column(x, z)).isRoad() && level.hasChunksAt(x - 8, 64, z - 8, x + 8, 64, z + 8)) {
                spawn(level, Footing.ground(level, x, z), 2 + random.nextInt(2), 5, Purpose.NONE);
                return;
            }
        }
    }

    // ---- people

    /**
     * Puts a band somewhere.
     *
     * @param level level
     * @param middle where
     * @param size how many
     * @param radius how far apart they stand
     * @param why what they are there for; {@link Purpose#NONE} for wanderers
     * @return who found a place to stand
     */
    public static List<HumanoidNpc> spawn(ServerLevel level, BlockPos middle, int size, int radius, Purpose why) {
        List<HumanoidNpc> out = new ArrayList<>();
        RandomSource random = level.getRandom();
        for (int i = 0; i < size; i++) {
            // A brute leads bigger bands, one in three carries a bow.
            String role = i == 0 && size > 3 ? "brute" : i % 3 == 2 ? "archer" : "cutthroat";
            for (int tries = 0; tries < 12; tries++) {
                double a = (i + random.nextDouble() * 0.6) / size * Math.PI * 2;
                double d = 2 + random.nextDouble() * (radius - 2);
                BlockPos at = Footing.ground(level, (int) Math.round(middle.getX() + Math.cos(a) * d), (int) Math.round(middle.getZ() + Math.sin(a) * d));
                if (Math.abs(at.getY() - middle.getY()) > 6 || !level.getFluidState(at).isEmpty()) {
                    continue;
                }
                HumanoidNpc npc = DynastyEntities.person(role).create(level, EntitySpawnReason.EVENT);
                npc.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
                if (!level.noCollision(npc)) {
                    npc.discard();
                    continue;
                }
                npc.setLook(i + random.nextInt(2));
                if (why != Purpose.NONE) {
                    npc.give(why, null);
                    npc.setHomeTo(middle, 14);
                }
                level.addFreshEntity(npc);
                out.add(npc);
                break;
            }
        }
        return out;
    }
}
