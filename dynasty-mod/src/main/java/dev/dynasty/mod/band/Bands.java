package dev.dynasty.mod.band;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.LandChunk;
import dev.dynasty.terrain.SitePlan;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Puts outlaws into the world. Every hideout on the map has a camp with a band of its own, which stays beaten for some days
 * once it is beaten; and now and then a few of them wait beside a road.
 */
public final class Bands {
    /** Blocks at which a camp comes to life: well before anybody can see it. */
    private static final int WAKE = 104;
    private static final int CHECK = 40;
    /** Ticks between two thoughts of robbing a traveller. */
    private static final int AMBUSH_CHECK = 1200;
    private static final int AMBUSH_CHANCE = 7;
    private static final int SETTLED = 150;

    private Bands() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Bands::tick);
    }

    private static void tick(MinecraftServer server) {
        if (CampaignManager.simulation().isEmpty() || !server.tickRateManager().runsNormally()) {
            return;
        }
        ServerLevel level = server.overworld();
        long now = level.getGameTime();
        if (now % CHECK == 0) {
            hideouts(level, now);
        }
        if (now % AMBUSH_CHECK == 0 && level.getDifficulty() != Difficulty.PEACEFUL) {
            for (ServerPlayer p : level.players()) {
                if (!p.isSpectator() && !p.isCreative() && level.getRandom().nextInt(AMBUSH_CHANCE) == 0) {
                    ambush(level, p);
                }
            }
        }
    }

    // ---- hideouts

    private static void hideouts(ServerLevel level, long now) {
        List<PointOfInterest> places = LiveLand.model().map().pointsOfInterest();
        BandLedger ledger = BandLedger.of(level);
        for (int i = 0; i < places.size(); i++) {
            PointOfInterest p = places.get(i);
            if (p.kind() != PointOfInterest.Kind.BANDIT_HIDEOUT || !ledger.isDue(i, now)
                    || level.players().stream().noneMatch(q -> Math.hypot(q.getX() - p.x(), q.getZ() - p.z()) < WAKE)) {
                continue;
            }
            BlockPos at = new BlockPos(p.x(), level.getSeaLevel(), p.z());
            if (!level.hasChunksAt(at.offset(-16, 0, -16), at.offset(16, 0, 16))) {
                continue;
            }
            RandomSource random = RandomSource.create(level.getSeed() ^ i * 341873128712L);
            BlockPos fire = ledger.knows(i) ? ground(level, p.x(), p.z()) : Camp.build(level, ground(level, p.x(), p.z()), random);
            int count = spawn(level, fire, 4 + random.nextInt(3), 7, i).size();
            ledger.settle(i, count, now);
            DynastyMod.LOG.info("{} outlaws camp at {}, {}", count, p.name(), fire.toShortString());
        }
    }

    /**
     * One of a band has died.
     *
     * @param level level
     * @param band its number
     */
    public static void fallen(ServerLevel level, int band) {
        BandLedger.of(level.getServer().overworld()).fallen(band, level.getServer().overworld().getGameTime());
    }

    // ---- ambushes

    private static void ambush(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.getRandom();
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
                spawn(level, ground(level, x, z), 2 + random.nextInt(2), 5, -1);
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
     * @param band their number in the ledger; -1 for wanderers
     * @return who found a place to stand
     */
    public static List<HumanoidNpc> spawn(ServerLevel level, BlockPos middle, int size, int radius, int band) {
        List<HumanoidNpc> out = new ArrayList<>();
        RandomSource random = level.getRandom();
        for (int i = 0; i < size; i++) {
            // A brute leads bigger bands, one in three carries a bow.
            String role = i == 0 && size > 3 ? "brute" : i % 3 == 2 ? "archer" : "cutthroat";
            for (int tries = 0; tries < 12; tries++) {
                double a = (i + random.nextDouble() * 0.6) / size * Math.PI * 2;
                double d = 2 + random.nextDouble() * (radius - 2);
                BlockPos at = ground(level, (int) Math.round(middle.getX() + Math.cos(a) * d), (int) Math.round(middle.getZ() + Math.sin(a) * d));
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
                if (band >= 0) {
                    npc.join(band);
                    npc.setHomeTo(middle, 14);
                }
                level.addFreshEntity(npc);
                out.add(npc);
                break;
            }
        }
        return out;
    }

    /** The first free block above the ground, looking through treetops and roofs. */
    static BlockPos ground(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        while (p.getY() > level.getMinY() + 1) {
            BlockState below = level.getBlockState(p.below());
            if (below.isSolid() && !(below.getBlock() instanceof LeavesBlock) && !below.is(BlockTags.LOGS) && !below.is(BlockTags.STAIRS)) {
                break;
            }
            p.move(0, -1, 0);
        }
        return p.immutable();
    }
}
