package dev.dynasty.mod.war;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Remembers how high the ground is on a battlefield, so that hundreds of feet need not ask the world at every step. */
final class Terrain {
    private static final int HALF = 144;
    private static final int SIZE = 2 * HALF;
    private static final short UNKNOWN = Short.MIN_VALUE;
    /** Higher than a step, or deeper than a leap. */
    private static final double STEP = 1.3;
    private static final double DROP = 3.2;

    private final ServerLevel level;
    private final int minX;
    private final int minZ;
    private final short[] ground = new short[SIZE * SIZE];

    Terrain(ServerLevel level, int x, int z) {
        this.level = level;
        this.minX = x - HALF;
        this.minZ = z - HALF;
        Arrays.fill(ground, UNKNOWN);
    }

    /** Forgets everything: somebody may have dug a ditch. */
    void forget() {
        Arrays.fill(ground, UNKNOWN);
    }

    /**
     * @param x block x
     * @param z block z
     * @return height at which one stands there; the surface of the water where it is deep
     */
    int height(int x, int z) {
        int i = x - minX;
        int k = z - minZ;
        if (i < 0 || k < 0 || i >= SIZE || k >= SIZE) {
            return measure(x, z);
        }
        short h = ground[i * SIZE + k];
        if (h == UNKNOWN && !level.hasChunk(x >> 4, z >> 4)) {
            return level.getSeaLevel();
        }
        if (h == UNKNOWN) {
            h = (short) measure(x, z);
            ground[i * SIZE + k] = h;
        }
        return h;
    }

    private int measure(int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return level.getSeaLevel();
        }
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y - 1, z);
        // Under a bough one can pass, through a trunk one cannot.
        BlockState top = level.getBlockState(p);
        while (y > level.getMinY() + 1 && (top.getBlock() instanceof LeavesBlock || top.getCollisionShape(level, p).isEmpty() && top.getFluidState().isEmpty())) {
            y--;
            p.move(0, -1, 0);
            top = level.getBlockState(p);
        }
        return y;
    }

    /** Whether somebody who stands at one place can walk to another a step away. */
    boolean passable(double x, double y, double z, double tx, double tz) {
        double dy = height((int) Math.floor(tx), (int) Math.floor(tz)) - y;
        return dy <= STEP && dy >= -DROP;
    }

    /**
     * @param x block x
     * @param z block z
     * @return whether there is water there
     */
    boolean wet(int x, int z) {
        return !level.getFluidState(new BlockPos(x, height(x, z) - 1, z)).isEmpty();
    }
}
