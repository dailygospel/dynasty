package dev.dynasty.mod.crime;

import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.block.Strongbox;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * A cell at the foot of a corner tower, where the walls are thickest and the only way out is a ladder on the wrong side of
 * the bars. It is fitted out when it is first needed, so worlds that are older than their first thief have one as well.
 *
 * @param plan town or castle whose tower it is
 * @param tower the tower
 */
public record Cell(SitePlan plan, SitePlan.Piece tower) {
    /** Room between floor and wall-walk. */
    private static final int HIGH = 6;
    private static final int BARS = 4;
    private static final int DOOR = 3;
    private static final int SMALLEST = 9;
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /**
     * @param c campaign
     * @param by settlement that caught somebody
     * @return its own cell, or the nearest there is; empty if no place in the land has a tower
     */
    public static Optional<Cell> near(Campaign c, SettlementId by) {
        SitePlan home = c.plan(by);
        return c.land().plans().stream().filter(p -> !p.info().ruined() && tower(p).isPresent())
                .min(Comparator.comparingDouble(p -> Math.hypot(p.info().site().x() - home.info().site().x(), p.info().site().z() - home.info().site().z())))
                .flatMap(p -> tower(p).map(t -> new Cell(p, t)));
    }

    /**
     * @param c campaign
     * @param at settlement
     * @return its cell; empty if it has no tower
     */
    public static Optional<Cell> of(Campaign c, SettlementId at) {
        SitePlan p = c.plan(at);
        return tower(p).map(t -> new Cell(p, t));
    }

    private static Optional<SitePlan.Piece> tower(SitePlan p) {
        return p.pieces().stream().filter(t -> t.blueprint().function().equals("tower") && t.blueprint().width() >= SMALLEST && t.blueprint().depth() >= SMALLEST
                && t.blueprint().height() > HIGH + 2).min(Comparator.comparing(t -> t.blueprint().id().contains("corner") ? 0 : 1));
    }

    private Spot spot(int x, int y, int z, Direction side) {
        return tower.spot(new Anchor("cell", x, y, z, side.get2DDataValue(), false));
    }

    private BlockPos at(int x, int y, int z) {
        Spot s = spot(x, y, z, Direction.SOUTH);
        return new BlockPos(s.x(), s.y(), s.z());
    }

    private Direction turned(Direction local) {
        return Direction.from2DDataValue(local.get2DDataValue() + tower.turns() & 3);
    }

    /** @return where a prisoner is put, between bars and wall */
    public Vec3 inside() {
        return Vec3.atBottomCenterOf(at(DOOR, 1, BARS + 1));
    }

    /** @return which way a prisoner looks: at the door */
    public float yaw() {
        return turned(Direction.NORTH).toYRot();
    }

    /** @return lower half of the door */
    public BlockPos door() {
        return at(DOOR, 1, BARS);
    }

    /** @return the box that holds what was taken off a prisoner */
    public BlockPos box() {
        return at(tower.blueprint().width() - 3, 1, 2);
    }

    /** @return the foot of the ladder */
    public BlockPos ladder() {
        return at(2, 1, 2);
    }

    /**
     * @param p a block
     * @return whether it is part of the tower
     */
    public boolean holds(BlockPos p) {
        int floor = tower.y() - tower.blueprint().sink();
        return p.getX() >= tower.x() && p.getX() <= tower.maxX() && p.getZ() >= tower.z() && p.getZ() <= tower.maxZ() && p.getY() >= floor && p.getY() <= floor + HIGH + 1;
    }

    /**
     * Fits it out, or puts it in order again: door shut, box closed.
     *
     * @param level level
     */
    public void prepare(ServerLevel level) {
        int right = tower.blueprint().width() - 3;
        int back = tower.blueprint().depth() - 3;
        for (int x = 2; x <= right; x++) {
            for (int z = 2; z <= back; z++) {
                BlockPos floor = at(x, 0, z);
                if (!level.getBlockState(floor).isSolid()) {
                    level.setBlock(floor, Blocks.COBBLESTONE.defaultBlockState(), QUIET);
                }
                for (int y = 1; y <= HIGH; y++) {
                    if (!level.getBlockState(at(x, y, z)).is(Blocks.LANTERN)) {
                        level.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), QUIET);
                    }
                }
            }
        }
        for (int y = 1; y <= HIGH; y++) {
            level.setBlock(at(2, y, 2), Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, turned(Direction.SOUTH)), QUIET);
            for (int x = 2; x <= right; x++) {
                if (level.getBlockState(at(x, y, BARS)).isAir() && !(x == DOOR && y <= 2)) {
                    level.setBlock(at(x, y, BARS), Blocks.IRON_BARS.defaultBlockState(), QUIET);
                }
            }
        }
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, turned(Direction.SOUTH));
        level.setBlock(door(), door, QUIET);
        level.setBlock(door().above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), QUIET);
        for (int y = 1; y <= HIGH; y++) {
            for (int x = 2; x <= right; x++) {
                BlockPos p = at(x, y, BARS);
                BlockState s = level.getBlockState(p);
                if (s.is(Blocks.IRON_BARS)) {
                    level.setBlock(p, Block.updateFromNeighbourShapes(s, level, p), QUIET);
                }
            }
        }
        // Straw to sleep on, a bucket, a chain, and whatever lives in the corner. A stool and the box for the guard.
        level.setBlock(at(right, 1, back), DynastyBlocks.THATCH_SLAB.defaultBlockState(), QUIET);
        level.setBlock(at(right - 1, 1, back), DynastyBlocks.THATCH_SLAB.defaultBlockState(), QUIET);
        level.setBlock(at(2, 1, back), Blocks.CAULDRON.defaultBlockState(), QUIET);
        level.setBlock(at(right, HIGH, back - 1), Blocks.IRON_CHAIN.defaultBlockState(), QUIET);
        level.setBlock(at(right, HIGH - 1, back - 1), Blocks.IRON_CHAIN.defaultBlockState(), QUIET);
        level.setBlock(at(2, HIGH, back), Blocks.COBWEB.defaultBlockState(), QUIET);
        level.setBlock(at(right - 1, 1, 2), Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, turned(Direction.NORTH)), QUIET);
        level.setBlock(box(), DynastyBlocks.STRONGBOX.defaultBlockState().setValue(Strongbox.FACING, turned(Direction.SOUTH)), QUIET);
    }

    /**
     * @param level level
     * @param open whether the door stands open
     */
    public void open(ServerLevel level, boolean open) {
        BlockState s = level.getBlockState(door());
        if (s.getBlock() instanceof DoorBlock d && s.getValue(DoorBlock.OPEN) != open) {
            d.setOpen(null, level, s, door(), open);
        }
    }
}
