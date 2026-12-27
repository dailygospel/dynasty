package dev.dynasty.mod.worldgen;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * What lies under settlements, in worlds that were begun before anybody dug there. New land comes with it. Land that is
 * there already is dug out when somebody comes near, but only where nobody has built or stored anything in the meantime.
 */
public final class Cellars {
    private static final int CHECK = 40;
    /** Blocks beyond the edge of a place at which work begins, which is before its people appear. */
    private static final int NEAR = 130;
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Whether there is anything down there. Asked once and remembered, for nobody can dig it away in passing. */
    private static final Map<SitePlan, Boolean> KNOWN = new IdentityHashMap<>();
    private static final Set<SitePlan.Piece> LAMPS = new HashSet<>();

    private Cellars() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Cellars::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            KNOWN.clear();
            LAMPS.clear();
        });
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 0) {
            return;
        }
        ServerLevel level = c.level();
        for (SitePlan plan : c.land().plans()) {
            var at = plan.info().site();
            if (level.players().stream().noneMatch(p -> Math.hypot(p.getX() - at.x(), p.getZ() - at.z()) < plan.reach() + NEAR)) {
                continue;
            }
            for (SitePlan.Piece lamp : plan.misplaced()) {
                if (loaded(level, lamp) && LAMPS.add(lamp) && SettlementBuilder.stands(level, lamp)) {
                    remove(level, lamp);
                }
            }
            if (!plan.below().isEmpty() && !KNOWN.containsKey(plan) && plan.below().stream().allMatch(p -> loaded(level, p))) {
                ready(level, plan);
                // One place at a time is enough for one tick.
                return;
            }
        }
    }

    /** As if nobody had been there yet. */
    static void forget(SitePlan plan) {
        KNOWN.remove(plan);
    }

    private static boolean loaded(ServerLevel level, SitePlan.Piece p) {
        for (int x = p.x() >> 4; x <= p.maxX() >> 4; x++) {
            for (int z = p.z() >> 4; z <= p.maxZ() >> 4; z++) {
                if (!level.hasChunk(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Whether a place has its gaol or undercroft, which is dug now if there is none yet and nothing is in the way. Loads
     * the land around it if need be.
     *
     * @param level the continent
     * @param plan a settlement
     * @return whether one can go down there
     */
    public static boolean ready(ServerLevel level, SitePlan plan) {
        Boolean known = KNOWN.get(plan);
        if (known == null) {
            known = dig(level, plan);
            KNOWN.put(plan, known);
        }
        return known;
    }

    /**
     * @param plan a settlement
     * @return whether somebody has been near and found that one can go down there
     */
    public static boolean isOpen(SitePlan plan) {
        return KNOWN.getOrDefault(plan, false);
    }

    private static boolean dig(ServerLevel level, SitePlan plan) {
        SitePlan.Piece room = plan.below("gaol").or(() -> plan.below("undercroft")).orElse(null);
        if (room == null) {
            return false;
        }
        if (SettlementBuilder.stands(level, room)) {
            return true;
        }
        List<SitePlan.Piece> drain = plan.below().stream().filter(p -> p.blueprint().id().contains("/drain_")).toList();
        List<SitePlan.Piece> rest = plan.below().stream().filter(p -> !drain.contains(p)).toList();
        int ground = plan.info().site().groundY();
        if (!rest.stream().allMatch(p -> untouched(level, p, ground))) {
            DynastyMod.LOG.info("Something is in the way under {}, so nothing is dug there", plan.info().name());
            return false;
        }
        // Without the drain there is still the stair, so somebody's hut outside the walls stops nothing else.
        boolean secret = drain.stream().allMatch(p -> untouched(level, p, p.blueprint().id().endsWith("mouth") ? p.y() : ground));
        for (SitePlan.Piece p : plan.below()) {
            if (secret || !drain.contains(p)) {
                SettlementBuilder.raise(level, p);
            }
        }
        DynastyMod.LOG.info("Dug {} under {}{}", room.blueprint().function(), plan.info().name(), secret || drain.isEmpty() ? "" : ", but no drain");
        return true;
    }

    /** Whether there is nothing but land where something is to be built. */
    private static boolean untouched(ServerLevel level, SitePlan.Piece p, int ground) {
        for (BlockPos at : SettlementBuilder.parts(level, p, true).keySet()) {
            BlockState s = level.getBlockState(at);
            boolean paved = at.getY() >= ground - 2 && at.getY() < ground && s.isSolidRender();
            if (level.getBlockEntity(at) != null || !paved && !isLand(s)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLand(BlockState s) {
        return s.isAir() || s.liquid() || s.canBeReplaced() || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.TERRACOTTA)
                || s.is(ConventionalBlockTags.ORES) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.LEAVES)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CALCITE) || s.is(Blocks.SMOOTH_BASALT)
                || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.DRIPSTONE_BLOCK) || s.is(Blocks.POINTED_DRIPSTONE) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.MOSS_CARPET);
    }

    /** Takes a lamp out of the way and mends the street under it. */
    static void remove(ServerLevel level, SitePlan.Piece lamp) {
        BlockPos foot = new BlockPos(lamp.x(), lamp.y() - 1, lamp.z());
        SettlementBuilder.parts(level, lamp).keySet().stream().filter(p -> p.getY() > foot.getY()).sorted((a, b) -> b.getY() - a.getY())
                .forEach(p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET));
        BlockState street = net.minecraft.core.Direction.Plane.HORIZONTAL.stream().map(d -> level.getBlockState(foot.relative(d))).filter(BlockState::isSolidRender).findFirst()
                .orElse(Blocks.GRAVEL.defaultBlockState());
        level.setBlock(foot, street, QUIET);
        Daylight.follow(level, foot);
    }

    // ---- the stair

    /**
     * Where to go first when somebody is on the other side of the ground. Nobody finds a stair by walking straight at whom they are after.
     *
     * @param plan a settlement
     * @param from where somebody stands
     * @param to where they want to be
     * @return the end of the stair they have to go to next; empty if both are above or both below
     */
    public static Optional<BlockPos> by(SitePlan plan, Vec3 from, Vec3 to) {
        double middle = plan.info().site().groundY() - 5.5;
        if (from.y < middle == to.y < middle || !isOpen(plan)) {
            return Optional.empty();
        }
        Optional<BlockPos> top = end(plan, "top");
        Optional<BlockPos> foot = end(plan, "foot");
        Optional<BlockPos> here = from.y < middle ? foot : top;
        // Whoever is on the stair already goes on to the other end.
        return here.filter(p -> Math.hypot(p.getX() + 0.5 - from.x, p.getZ() + 0.5 - from.z) > 3.2).or(() -> from.y < middle ? top : foot);
    }

    private static Optional<BlockPos> end(SitePlan plan, String kind) {
        for (SitePlan.Piece p : plan.below()) {
            for (Anchor a : p.blueprint().anchors()) {
                if (a.kind().equals(kind)) {
                    Spot s = p.spot(a);
                    return Optional.of(new BlockPos(s.x(), s.y(), s.z()));
                }
            }
        }
        return Optional.empty();
    }
}
