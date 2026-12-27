package dev.dynasty.mod.people;

import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.terrain.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Where feet can stand, and whether anybody is looking. */
public final class Footing {
    /** How far down {@link #on} looks for something to stand on: a tower and the crag beneath it. */
    private static final int DEPTH = 128;

    private Footing() {
    }

    /**
     * The first free block above the ground, looking through treetops and roofs. Loads the place if need be.
     *
     * @param level level
     * @param x block x
     * @param z block z
     * @return the block to stand in
     */
    public static BlockPos ground(ServerLevel level, int x, int z) {
        // An absent chunk would answer with the bottom of the world; whoever asks is about to stand there, so it is worth the wait.
        level.getChunk(x >> 4, z >> 4);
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

    /**
     * Whether somebody is out of doors. Under a tree they are, though no sky may be seen from there.
     *
     * @param level level
     * @param head the block their head is in
     * @return whether nothing but a treetop is above them
     */
    public static boolean outside(ServerLevel level, BlockPos head) {
        if (level.canSeeSky(head)) {
            return true;
        }
        boolean leaves = false;
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, head.getX(), head.getZ());
        for (BlockPos.MutableBlockPos p = head.mutable(); p.getY() < top; p.move(0, 1, 0)) {
            BlockState b = level.getBlockState(p);
            // Timber alone is a roof; a trunk or a branch has leaves above it.
            if (b.getBlock() instanceof LeavesBlock) {
                leaves = true;
            } else if (b.is(BlockTags.LOGS)) {
                leaves = false;
            } else if (b.isSolid()) {
                return false;
            }
        }
        return leaves;
    }

    /**
     * The height of the land as it was made, for places that may not be loaded.
     *
     * @param x block x
     * @param z block z
     * @return the block to stand in
     */
    public static BlockPos guess(int x, int z) {
        return new BlockPos(x, LiveLand.chunk(x >> 4, z >> 4).ground(LiveLand.column(x, z)), z);
    }

    /**
     * @param level level
     * @param s a spot
     * @return the point somebody there stands on, which may be a slab or a carpet; where the floor is gone, whatever is left beneath it
     */
    public static Vec3 on(ServerLevel level, Spot s) {
        BlockPos p = new BlockPos(s.x(), s.y(), s.z());
        for (int drop = 0; drop < DEPTH && empty(level, p.below(drop)); drop++) {
            if (!empty(level, p.below(drop + 1))) {
                p = p.below(drop);
                break;
            }
        }
        double up = 0;
        var shape = level.getBlockState(p).getCollisionShape(level, p);
        if (!shape.isEmpty()) {
            double top = shape.max(net.minecraft.core.Direction.Axis.Y);
            up = top <= 0.6 ? top : 0;
        }
        return new Vec3(s.x() + 0.5, p.getY() + up, s.z() + 0.5);
    }

    private static boolean empty(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty();
    }

    /**
     * @param level level
     * @param at where something is about to appear or vanish
     * @return whether no player could see it happen
     */
    public static boolean unseen(ServerLevel level, Vec3 at) {
        return level.players().stream().noneMatch(p -> !p.isSpectator() && watches(p, at));
    }

    private static boolean watches(Entity p, Vec3 at) {
        Vec3 to = at.add(0, 1, 0).subtract(p.getEyePosition());
        double d = to.length();
        return d < 6 || d < 90 && to.scale(1 / d).dot(p.getLookAngle()) > 0.35
                && p.level().clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), at.add(0, 1, 0),
                net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType()
                == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /**
     * @param e somebody or something that is never saved
     * @return whether the land it stood on was put away and took it along; it has neither fallen nor been sent home
     */
    public static boolean isSwallowed(Entity e) {
        return e.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK;
    }

    /**
     * @param level level
     * @param at a place
     * @param distance blocks
     * @return whether a player is that near
     */
    public static boolean near(ServerLevel level, Vec3 at, double distance) {
        return level.players().stream().anyMatch(p -> !p.isSpectator() && Math.hypot(p.getX() - at.x, p.getZ() - at.z) < distance);
    }
}
