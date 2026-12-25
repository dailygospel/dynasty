package dev.dynasty.mod.stage;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.LandChunk;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Vault;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;

/**
 * Finds room for what the stories add to the land: a camp, a ruin, a patch of green to fight on. It only ever looks at the
 * land as it was made, so the same place is found again whenever a save is opened, whether or not anybody has been there.
 */
public final class Grounds {
    /** Radians between two guesses; they never fall into rows. */
    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));
    private static final int GUESSES = 90;
    /** Blocks that the ground may rise and fall over a place that still counts as level. */
    private static final int LEVEL = 3;
    private static final int STONES = 3;

    private static Campaign known;
    private static final Map<String, BlockPos> FOUND = new HashMap<>();

    private Grounds() {
    }

    private static BlockPos once(Campaign c, String name, java.util.function.Supplier<BlockPos> find) {
        if (known != c) {
            known = c;
            FOUND.clear();
        }
        BlockPos at = FOUND.get(name);
        if (at == null) {
            at = find.get();
            FOUND.put(name, at);
        }
        return at;
    }

    /**
     * @param c campaign
     * @return where the grain thieves of the first story sleep: out of sight of the village, but not far
     */
    public static BlockPos thieves(Campaign c) {
        return once(c, "thieves", () -> {
            SettlementSite s = c.sim().map().site(c.homeland().home());
            int reach = c.plan(s.id()).reach();
            return room(c, s.x(), s.z(), reach + 70, reach + 150, 0, Math.PI * 2, 9, 80);
        });
    }

    /**
     * @param c campaign
     * @param work name of some work; each has a place of its own
     * @param home the settlement it is around
     * @return where in the wilds it is to be done: out of sight of the settlement, but not far
     */
    public static BlockPos work(Campaign c, String work, SettlementId home) {
        return once(c, "work/" + work, () -> {
            SettlementSite s = c.sim().map().site(home);
            int reach = c.plan(home).reach();
            return room(c, s.x(), s.z(), reach + 80, reach + 230, Math.floorMod(work.hashCode(), 6283) / 1000.0, Math.PI * 1.4, 8, 80);
        });
    }

    /**
     * @param c campaign
     * @param number 1, 2 or 3
     * @return where a watch-stone of the vault stands; the three look at each other across it
     */
    public static BlockPos stone(Campaign c, int number) {
        return once(c, "stone_" + number, () -> {
            Vault v = c.land().vault();
            double third = Math.PI * 2 / STONES;
            return room(c, v.x(), v.z(), 110, 230, third * number, third * 0.7, 5, 0);
        });
    }

    /**
     * @param c campaign
     * @return a level patch of open ground between the houses of the first village
     */
    public static BlockPos green(Campaign c) {
        return once(c, "green", () -> {
            SitePlan plan = c.plan(c.homeland().home());
            SettlementSite s = plan.info().site();
            BlockPos best = new BlockPos(s.x(), s.groundY(), s.z());
            double least = Double.MAX_VALUE;
            for (int dx = -44; dx <= 44; dx += 2) {
                for (int dz = -44; dz <= 44; dz += 2) {
                    double far = Math.hypot(dx, dz);
                    // The very middle belongs to the well.
                    if (far < 9 || far >= least) {
                        continue;
                    }
                    int rough = open(plan, s.x() + dx, s.z() + dz);
                    double cost = far + rough * 12;
                    if (rough >= 0 && cost < least) {
                        least = cost;
                        best = at(s.x() + dx, s.z() + dz);
                    }
                }
            }
            return best;
        });
    }

    /** How uneven a patch between houses is; negative if something stands there. */
    private static int open(SitePlan plan, int x, int z) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                Ground g = plan.coverAt(x + dx, z + dz);
                LandChunk land = LiveLand.chunk(x + dx >> 4, z + dz >> 4);
                int i = LiveLand.column(x + dx, z + dz);
                if (g == Ground.BUILDING || g == Ground.FIELD || g == Ground.HEDGE || g == Ground.BRIDGE || g == Ground.PARAPET || land.water(i) != LandChunk.DRY) {
                    return -1;
                }
                low = Math.min(low, land.ground(i));
                high = Math.max(high, land.ground(i));
            }
        }
        return high - low;
    }

    private static BlockPos at(int x, int z) {
        return new BlockPos(x, LiveLand.chunk(x >> 4, z >> 4).ground(LiveLand.column(x, z)), z);
    }

    /**
     * Looks for room in the wilds around something.
     *
     * @param from nearest it may be
     * @param to furthest it may be
     * @param towards direction in which to look, in radians
     * @param width how far to either side of that together
     * @param size blocks that have to be level around it
     * @param vault how far to keep from the vault
     */
    private static BlockPos room(Campaign c, int x, int z, int from, int to, double towards, double width, int size, int vault) {
        long dice = c.level().getSeed() * 31 + (long) (towards * 1000);
        double turn = (dice & 1023) / 1023.0;
        BlockPos best = at(x + from, z);
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < GUESSES; i++) {
            double a = towards + ((turn + i * GOLDEN / (Math.PI * 2)) % 1 - 0.5) * width;
            double d = from + (to - from) * ((i * 0.618) % 1);
            int px = (int) Math.round(x + Math.cos(a) * d);
            int pz = (int) Math.round(z + Math.sin(a) * d);
            if (taken(c, px, pz, vault)) {
                continue;
            }
            int rough = rough(px, pz, size);
            if (rough < least) {
                least = rough;
                best = at(px, pz);
                if (rough <= LEVEL) {
                    break;
                }
            }
        }
        return best;
    }

    private static boolean taken(Campaign c, int x, int z, int vault) {
        for (SitePlan p : c.land().plans()) {
            if (Math.hypot(p.info().site().x() - x, p.info().site().z() - z) < p.reach() + 45) {
                return true;
            }
        }
        for (PointOfInterest p : c.sim().map().pointsOfInterest()) {
            if (Math.hypot(p.x() - x, p.z() - z) < (p.kind() == PointOfInterest.Kind.BANDIT_HIDEOUT ? 70 : 30)) {
                return true;
            }
        }
        for (Delve d : c.land().delves()) {
            if (Math.hypot(d.x() - x, d.z() - z) < 45) {
                return true;
            }
        }
        Vault v = c.land().vault();
        return Math.hypot(v.x() - x, v.z() - z) < vault;
    }

    /** How much the land rises and falls around a point; more than anything if there is water or a road. */
    private static int rough(int x, int z, int size) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int i = 0; i <= 16; i++) {
            double d = i == 0 ? 0 : i % 2 == 0 ? size : size * 0.55;
            int px = (int) Math.round(x + Math.cos(i * Math.PI / 8) * d);
            int pz = (int) Math.round(z + Math.sin(i * Math.PI / 8) * d);
            LandChunk land = LiveLand.chunk(px >> 4, pz >> 4);
            int column = LiveLand.column(px, pz);
            if (land.water(column) != LandChunk.DRY || land.cover(column) != Ground.WILD) {
                return Integer.MAX_VALUE - 1;
            }
            low = Math.min(low, land.ground(column));
            high = Math.max(high, land.ground(column));
        }
        return high - low;
    }
}
