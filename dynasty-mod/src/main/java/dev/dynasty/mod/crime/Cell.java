package dev.dynasty.mod.crime;

import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.block.Strongbox;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.worldgen.Cellars;
import dev.dynasty.mod.worldgen.SettlementBuilder;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
 * Where thieves are locked up: in the gaol under a village or town, or in the prison of a castle's undercroft. Where nobody
 * could dig, it is the foot of a corner tower, whose walls are thickest and whose only way out is a ladder on the wrong side of
 * the bars; that one is fitted out when it is first needed.
 *
 * @param plan village, town or castle it belongs to
 * @param room the gaol, the undercroft or the tower
 */
public record Cell(SitePlan plan, SitePlan.Piece room) {
    /** Room between floor and wall-walk. */
    private static final int HIGH = 6;
    private static final int BARS = 4;
    private static final int DOOR = 3;
    private static final int SMALLEST = 9;
    /** Where the prison begins and ends in an undercroft; see {@code tools/structures/ostrane_under.py}. */
    private static final int[] PRISON = {16, 0, 28, 12};
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /**
     * @param c campaign
     * @param by settlement that caught somebody
     * @return its own cell, or the nearest there is; empty if there is none in the whole land
     */
    public static Optional<Cell> near(Campaign c, SettlementId by) {
        SitePlan home = c.plan(by);
        return c.land().plans().stream().filter(p -> !p.info().ruined())
                .sorted(Comparator.comparingDouble(p -> Math.hypot(p.info().site().x() - home.info().site().x(), p.info().site().z() - home.info().site().z())))
                .map(p -> of(c, p.info().site().id())).flatMap(Optional::stream).findFirst();
    }

    /**
     * @param c campaign
     * @param at settlement
     * @return its cell; empty if it has neither a gaol nor a tower
     */
    public static Optional<Cell> of(Campaign c, SettlementId at) {
        return every(c, at).stream().findFirst();
    }

    /**
     * @param c campaign
     * @param at settlement
     * @param where a block
     * @return the cell that block is part of. Whoever was put in a tower before there was a gaol still sits in the tower
     */
    public static Optional<Cell> at(Campaign c, SettlementId at, BlockPos where) {
        return every(c, at).stream().filter(cell -> cell.holds(where)).findFirst();
    }

    /** Every room there that could hold somebody, the one that is used first. */
    static List<Cell> every(Campaign c, SettlementId at) {
        SitePlan p = c.plan(at);
        List<Cell> out = new ArrayList<>();
        if (Cellars.ready(c.level(), p)) {
            p.below("gaol").or(() -> p.below("undercroft")).ifPresent(g -> out.add(new Cell(p, g)));
        }
        tower(p).ifPresent(t -> out.add(new Cell(p, t)));
        return out;
    }

    private static Optional<SitePlan.Piece> tower(SitePlan p) {
        return p.pieces().stream().filter(t -> t.blueprint().function().equals("tower") && t.blueprint().width() >= SMALLEST && t.blueprint().depth() >= SMALLEST
                && t.blueprint().height() > HIGH + 2).min(Comparator.comparing(t -> t.blueprint().id().contains("corner") ? 0 : 1));
    }

    /** @return whether it was made out of a tower */
    public boolean isTower() {
        return room.blueprint().function().equals("tower");
    }

    private Spot anchor(String kind) {
        return room.blueprint().anchors().stream().filter(a -> a.kind().equals(kind)).findFirst().map(room::spot).orElseThrow();
    }

    private static BlockPos block(Spot s) {
        return new BlockPos(s.x(), s.y(), s.z());
    }

    private Spot spot(int x, int y, int z, Direction side) {
        return room.spot(new Anchor("cell", x, y, z, side.get2DDataValue(), false));
    }

    private BlockPos at(int x, int y, int z) {
        return block(spot(x, y, z, Direction.SOUTH));
    }

    private Direction turned(Direction local) {
        return Direction.from2DDataValue(local.get2DDataValue() + room.turns() & 3);
    }

    /** Which way one looks through the door from inside. */
    private Direction ahead() {
        return isTower() ? turned(Direction.NORTH) : Direction.from2DDataValue(anchor("cell_door").side());
    }

    /** @return where a prisoner is put, between bars and wall */
    public Vec3 inside() {
        return Vec3.atBottomCenterOf(isTower() ? at(DOOR, 1, BARS + 1) : block(anchor("cell")));
    }

    /** @return which way a prisoner looks: at the door */
    public float yaw() {
        return ahead().toYRot();
    }

    /** @return lower half of the door */
    public BlockPos door() {
        return isTower() ? at(DOOR, 1, BARS) : block(anchor("cell_door"));
    }

    /** @return the box that holds what was taken off a prisoner */
    public BlockPos box() {
        return isTower() ? at(room.blueprint().width() - 3, 1, 2) : block(anchor("box"));
    }

    /** @return the free side of the door; in a tower, the foot of the ladder */
    public BlockPos outside() {
        return isTower() ? at(2, 1, 2) : door().relative(ahead());
    }

    /**
     * @param p a block
     * @return whether it is part of the prison
     */
    public boolean holds(BlockPos p) {
        int floor = room.y() - room.blueprint().sink();
        if (p.getY() < floor || p.getY() > floor + HIGH + (isTower() ? 1 : 0)) {
            return false;
        }
        if (room.blueprint().function().equals("undercroft")) {
            BlockPos a = at(PRISON[0], 0, PRISON[1]);
            BlockPos b = at(PRISON[2], 0, PRISON[3]);
            return p.getX() >= Math.min(a.getX(), b.getX()) && p.getX() <= Math.max(a.getX(), b.getX()) && p.getZ() >= Math.min(a.getZ(), b.getZ()) && p.getZ() <= Math.max(a.getZ(), b.getZ());
        }
        return p.getX() >= room.x() && p.getX() <= room.maxX() && p.getZ() >= room.z() && p.getZ() <= room.maxZ();
    }

    /**
     * Fits it out, or puts it in order again: door shut, box closed, and no hole in any wall.
     *
     * @param level level
     */
    public void prepare(ServerLevel level) {
        if (isTower()) {
            furnish(level);
            return;
        }
        SettlementBuilder.parts(level, room).forEach((p, s) -> {
            // Whatever anybody keeps in the barrels stays there.
            if (holds(p) && level.getBlockEntity(p) == null && !level.getBlockState(p).is(s.getBlock())) {
                level.setBlock(p, s, QUIET);
            }
        });
        for (BlockPos p : List.of(BlockPos.containing(inside()), BlockPos.containing(inside()).above())) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
        }
        open(level, false);
        BlockState box = level.getBlockState(box());
        if (box.getBlock() instanceof Strongbox) {
            level.setBlock(box(), box.setValue(Strongbox.OPEN, false), QUIET);
        }
    }

    private void furnish(ServerLevel level) {
        int right = room.blueprint().width() - 3;
        int back = room.blueprint().depth() - 3;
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
