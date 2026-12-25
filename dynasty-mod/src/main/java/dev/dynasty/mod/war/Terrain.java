package dev.dynasty.mod.war;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Remembers what the ground of a battlefield is like, so that hundreds of feet need not ask the world at every step. */
final class Terrain {
    private static final int HALF = 144;
    private static final int SIZE = 2 * HALF;
    /** Higher than a step, or deeper than a leap. */
    private static final double STEP = 1.2;
    private static final double DROP = 3.2;
    /** Higher than anybody climbs. */
    private static final double CLIMB = 3.6;
    /** Room a head needs above the ground. */
    private static final double TALL = 1.95;
    /** Heights are kept in sixteenths: a road is a little lower than the meadow beside it, and a fence higher than it looks. */
    private static final int PARTS = 16;

    private static final byte KNOWN = 1;
    /** Somebody can stand upright there. */
    private static final byte CLEAR = 2;
    private static final byte WET = 4;
    /** The top of a trunk, and not the ground. */
    private static final byte TRUNK = 8;
    /** There are rooms beneath, or at least a place to shelter from the rain. */
    private static final byte ROOF = 16;
    /** Blocks beneath the top in which one looks for a room. */
    private static final int STOREYS = 9;

    private final ServerLevel level;
    private final int minX;
    private final int minZ;
    private final short[] ground = new short[SIZE * SIZE];
    private final byte[] traits = new byte[SIZE * SIZE];
    private int[] tunnel;

    Terrain(ServerLevel level, int x, int z) {
        this.level = level;
        this.minX = x - HALF;
        this.minZ = z - HALF;
    }

    /** Forgets everything: somebody may have dug a ditch. */
    void forget() {
        Arrays.fill(traits, (byte) 0);
    }

    /**
     * There is a way beneath whatever stands here, however high that is: the passage of a gatehouse.
     *
     * @param a one corner
     * @param b the corner across from it
     */
    void tunnel(BlockPos a, BlockPos b) {
        tunnel = new int[] {Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ())};
        forget();
    }

    /** Height in sixteenths above, traits in the lowest eight bits. */
    private int at(int x, int z) {
        int i = x - minX;
        int k = z - minZ;
        boolean inside = i >= 0 && k >= 0 && i < SIZE && k < SIZE;
        int n = i * SIZE + k;
        if (inside && traits[n] != 0) {
            return ground[n] << 8 | traits[n];
        }
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return level.getSeaLevel() * PARTS << 8 | CLEAR;
        }
        int found = measure(x, z);
        if (inside) {
            ground[n] = (short) (found >> 8);
            traits[n] = (byte) found;
        }
        return found;
    }

    private int measure(int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y - 1, z);
        // Under a bough one can pass, through a trunk one cannot.
        BlockState top = level.getBlockState(p);
        VoxelShape shape = top.getCollisionShape(level, p);
        while (y > level.getMinY() + 1 && (top.getBlock() instanceof LeavesBlock || shape.isEmpty() && top.getFluidState().isEmpty())) {
            y--;
            p.move(0, -1, 0);
            top = level.getBlockState(p);
            shape = top.getCollisionShape(level, p);
        }
        double height = shape.isEmpty() ? y : y - 1 + shape.max(Direction.Axis.Y);
        int traits = KNOWN | (shape.isEmpty() || !top.getFluidState().isEmpty() ? WET : 0) | (top.is(BlockTags.LOGS) ? TRUNK : 0);
        boolean clear = true;
        for (int h = (int) Math.ceil(height); h < height + TALL && clear; h++) {
            clear = level.getBlockState(p.set(x, h, z)).getCollisionShape(level, p).isEmpty();
        }
        return (int) Math.round(height * PARTS) << 8 | traits | (clear ? CLEAR : 0) | (hollow(p, x, y - 1, z) ? ROOF : 0);
    }

    /** Whether somebody could stand upright not far beneath the top. */
    private boolean hollow(BlockPos.MutableBlockPos p, int x, int top, int z) {
        if (tunnel != null && x >= tunnel[0] && z >= tunnel[1] && x <= tunnel[2] && z <= tunnel[3]) {
            return true;
        }
        int free = 0;
        for (int h = top - 1; h > top - STOREYS; h--) {
            BlockState s = level.getBlockState(p.set(x, h, z));
            if (s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty()) {
                if (++free == 2) {
                    return true;
                }
            } else {
                free = 0;
            }
        }
        return false;
    }

    /**
     * Where somebody would stand in a room or under the eaves, with a roof over their head.
     *
     * @return the height in sixteenths; the lowest integer if there is no such place within a step or a leap
     */
    private int floor(int x, int z, double y) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double free = 0;
        for (int h = (int) Math.floor(y + STEP + TALL); h >= y - DROP - 1; h--) {
            VoxelShape shape = level.getBlockState(p.set(x, h, z)).getCollisionShape(level, p);
            if (shape.isEmpty()) {
                free++;
                continue;
            }
            double top = h + shape.max(Direction.Axis.Y);
            double room = h + 1 + free - top;
            if (room >= TALL - 0.1 && top - y <= STEP) {
                return (int) Math.round(top * PARTS);
            }
            free = shape.min(Direction.Axis.Y);
        }
        return Integer.MIN_VALUE;
    }

    /**
     * @param x block x
     * @param z block z
     * @param y where somebody is who wants to go there
     * @return height of the first block one could stand in: in a house on its floor, and not on its roof
     */
    int near(int x, int z, double y) {
        int there = at(x, z);
        if ((there & ROOF) != 0 && (there >> 8) / (double) PARTS - y > STEP) {
            int floor = floor(x, z, y);
            if (floor != Integer.MIN_VALUE) {
                return Math.ceilDiv(floor, PARTS);
            }
        }
        return Math.ceilDiv(there >> 8, PARTS);
    }

    /**
     * @param x block x
     * @param z block z
     * @return height of the first block one could stand in; the surface of the water where it is deep
     */
    int height(int x, int z) {
        return Math.ceilDiv(at(x, z) >> 8, PARTS);
    }

    /** Whether somebody who stands at one height can walk on to a place a step away. */
    private boolean passable(double y, double x, double z) {
        int there = at((int) Math.floor(x), (int) Math.floor(z));
        double dy = (there >> 8) / (double) PARTS - y;
        if (dy > STEP && (there & ROOF) != 0) {
            return floor((int) Math.floor(x), (int) Math.floor(z), y) != Integer.MIN_VALUE;
        }
        return (there & CLEAR) != 0 && dy <= STEP && dy >= -DROP;
    }

    /**
     * Whether there is room to go some way in one direction, for the shoulders as well.
     *
     * @param x where somebody stands
     * @param y where somebody stands
     * @param z where somebody stands
     * @param dx way, as a unit vector
     * @param dz way, as a unit vector
     * @param far blocks
     * @param half half their width
     */
    boolean free(double x, double y, double z, double dx, double dz, double far, double half) {
        double tx = x + dx * far;
        double tz = z + dz * far;
        return passable(y, x + dx * far * 0.55, z + dz * far * 0.55) && passable(y, tx, tz)
                && passable(y, tx - dz * half, tz + dx * half) && passable(y, tx + dz * half, tz - dx * half);
    }

    /** Whether somebody could climb on to the place before them with hands and feet. */
    boolean climbable(double x, double y, double z) {
        int there = at((int) Math.floor(x), (int) Math.floor(z));
        double dy = (there >> 8) / (double) PARTS - y;
        return (there & (CLEAR | TRUNK)) == CLEAR && dy > 0 && dy <= CLIMB;
    }

    /**
     * Breaks the leaves around somebody who hangs in them, unless the world is not to be harmed.
     *
     * @param body a soldier or a horse
     */
    void breakThrough(Mob body) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return;
        }
        for (BlockPos p : BlockPos.betweenClosed(body.getBoundingBox().inflate(0.4, 0, 0.4).expandTowards(0, 0.9, 0))) {
            if (level.getBlockState(p).getBlock() instanceof LeavesBlock) {
                level.destroyBlock(p.immutable(), false, body);
                int i = p.getX() - minX;
                int k = p.getZ() - minZ;
                if (i >= 0 && k >= 0 && i < SIZE && k < SIZE) {
                    traits[i * SIZE + k] = 0;
                }
            }
        }
    }

    /**
     * @param x where somebody would stand
     * @param y height of their feet
     * @param z where somebody would stand
     * @param half half their width
     * @return whether nothing that is higher than their feet is in the way of their body
     */
    boolean roomy(double x, double y, double z, double half) {
        for (int i = -1; i <= 1; i += 2) {
            for (int k = -1; k <= 1; k += 2) {
                int there = at((int) Math.floor(x + i * half), (int) Math.floor(z + k * half));
                if ((there & CLEAR) == 0 || there >> 8 > Math.round(y * PARTS)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * @param x block x
     * @param z block z
     * @return whether somebody can stand there: dry, upright, under the open sky, and not on top of a tree or a house
     */
    boolean standable(int x, int z) {
        return (at(x, z) & (CLEAR | WET | TRUNK | ROOF)) == CLEAR;
    }

    /**
     * How much of a place is good to stand on.
     *
     * @param x its middle
     * @param z its middle
     * @param fx the way everybody there faces, as a unit vector
     * @param fz the way everybody there faces, as a unit vector
     * @param wide blocks to the left and to the right of the middle
     * @param deep blocks behind it
     * @return a share, 1 if all of it is open and even
     */
    double open(double x, double z, double fx, double fz, double wide, double deep) {
        int middle = height((int) Math.floor(x), (int) Math.floor(z));
        int all = 0;
        int good = 0;
        for (double a = -wide; a <= wide; a += 1.5) {
            for (double b = 0; b <= deep; b += 1.5) {
                int bx = (int) Math.floor(x + fz * a - fx * b);
                int bz = (int) Math.floor(z - fx * a - fz * b);
                all++;
                good += standable(bx, bz) && Math.abs(height(bx, bz) - middle) <= 3 ? 1 : 0;
            }
        }
        return good / (double) all;
    }
}
