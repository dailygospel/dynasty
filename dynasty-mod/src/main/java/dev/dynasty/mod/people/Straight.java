package dev.dynasty.mod.people;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Tells whether somebody can simply walk straight on to a place, over steps and through shallow water. */
final class Straight {
    /** Higher than a step, and deeper than a leap. */
    private static final double STEP = 1.05;
    private static final double DROP = 3;
    private static final double STRIDE = 0.5;
    /** Blocks by which the ground may lie off the place somebody means to reach. */
    private static final double OFF = 1.6;

    private Straight() {
    }

    /**
     * @param level level
     * @param from where they stand
     * @param to where they want to go
     * @param half half their width
     * @param tall how much room they need above the ground
     * @return whether nothing is in the way
     */
    static boolean clear(Level level, Vec3 from, Vec3 to, double half, double tall) {
        double dx = to.x - from.x;
        double dz = to.z - from.z;
        double d = Math.hypot(dx, dz);
        double y = from.y;
        int n = (int) Math.ceil(d / STRIDE);
        double sx = d < 0.01 ? 0 : -dz / d * half;
        double sz = d < 0.01 ? 0 : dx / d * half;
        for (int i = 1; i <= n; i++) {
            double x = from.x + dx * i / n;
            double z = from.z + dz * i / n;
            double middle = ground(level, x, y, z, tall);
            if (Double.isNaN(middle) || Double.isNaN(ground(level, x + sx, y, z + sz, tall)) || Double.isNaN(ground(level, x - sx, y, z - sz, tall))) {
                return false;
            }
            y = middle;
        }
        return Math.abs(y - to.y) < OFF;
    }

    /** @return height of the ground one gets to from another height; not a number if one does not */
    private static double ground(Level level, double x, double y, double z, double tall) {
        BlockPos.MutableBlockPos p = BlockPos.containing(x, y, z).mutable();
        if (!level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) {
            return Double.NaN;
        }
        for (int h = (int) Math.floor(y + STEP); h >= y - DROP - 1; h--) {
            BlockState state = level.getBlockState(p.setY(h));
            VoxelShape shape = state.getCollisionShape(level, p);
            if (state.getFluidState().is(FluidTags.LAVA)) {
                return Double.NaN;
            }
            boolean wet = !state.getFluidState().isEmpty();
            if (shape.isEmpty() && !wet) {
                continue;
            }
            double top = wet ? h + 0.9 : h + shape.max(Direction.Axis.Y);
            return top - y <= STEP && y - top <= DROP && room(level, p, top, tall) ? top : Double.NaN;
        }
        return Double.NaN;
    }

    private static boolean room(Level level, BlockPos.MutableBlockPos p, double top, double tall) {
        for (int h = (int) Math.ceil(top - 0.001); h < top + tall; h++) {
            VoxelShape shape = level.getBlockState(p.setY(h)).getCollisionShape(level, p);
            if (!shape.isEmpty() && h + shape.min(Direction.Axis.Y) < top + tall) {
                return false;
            }
        }
        return true;
    }
}
