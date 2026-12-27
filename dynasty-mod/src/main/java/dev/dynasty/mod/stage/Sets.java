package dev.dynasty.mod.stage;

import dev.dynasty.mod.band.Camp;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.worldgen.Daylight;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;

/**
 * What stands on open ground where a story takes place: a beacon, a tilting yard, a broken cart. It is built once, when somebody who
 * needs it comes close, and stays. The middle is always left free, because that is where people stand; what is tall stands behind it.
 */
final class Sets {
    /** Blocks behind the middle at which the tall things stand. */
    private static final int BEHIND = 5;

    private Sets() {
    }

    /**
     * Builds one.
     *
     * @param level level
     * @param at the middle
     * @param kind which, as {@code scenes.json} names it
     */
    static void build(ServerLevel level, BlockPos at, String kind) {
        RandomSource random = RandomSource.create(level.getSeed() ^ at.asLong());
        BlockPos middle = Footing.ground(level, at.getX(), at.getZ());
        if (kind.equals("camp") || kind.equals("timber")) {
            // The fire is where the middle would be, so everybody stands around it.
            Camp.build(level, middle.north(BEHIND - 2), random);
            if (kind.equals("timber")) {
                timber(level, middle);
            }
            return;
        }
        Camp.clear(level, middle);
        switch (kind) {
            case "beacon" -> beacon(level, middle, random);
            case "lists" -> lists(level, middle, random);
            case "wagon" -> wagon(level, middle);
            case "barricade" -> barricade(level, middle, random);
            case "standards" -> watch(level, middle, random);
            case "grove" -> grove(level, middle, random);
            case "ring" -> ring(level, middle);
            default -> throw new IllegalArgumentException("Nobody knows how to build '" + kind + "'");
        }
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-12, -6, -12), middle.offset(12, 6, 12))) {
            BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.FENCES) || s.is(BlockTags.WALLS)) {
                put(level, p.immutable(), Block.updateFromNeighbourShapes(s, level, p));
            }
        }
    }

    // ---- fire

    /**
     * Sets fire to a beacon.
     *
     * @param level level
     * @param at the middle of the place it stands in
     */
    static void kindle(ServerLevel level, BlockPos at) {
        if (burn(level, at, true)) {
            Vec3 top = Vec3.atBottomCenterOf(pyre(level, at));
            Magic.show(level, new SpellFx(SpellFx.Kind.IMPACT, "ash", -1, top, 2.4F));
            Magic.show(level, new SpellFx(SpellFx.Kind.RADIANCE, "ash", -1, top, 1.6F));
            level.playSound(null, BlockPos.containing(top), SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 2, 0.7F);
            Magic.sound(level, top, DynastySounds.HORN_SHORT, 0.6F);
        }
    }

    /**
     * Puts it out again.
     *
     * @param level level
     * @param at the middle of the place it stands in
     */
    static void douse(ServerLevel level, BlockPos at) {
        if (burn(level, at, false)) {
            level.playSound(null, pyre(level, at), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 2, 0.7F);
        }
    }

    /** The top of a beacon. */
    private static BlockPos pyre(ServerLevel level, BlockPos at) {
        return Footing.ground(level, at.getX(), at.getZ()).north(BEHIND).above(4);
    }

    private static boolean burn(ServerLevel level, BlockPos at, boolean lit) {
        boolean any = false;
        BlockPos top = pyre(level, at);
        for (BlockPos p : BlockPos.betweenClosed(top.offset(-2, -6, -2), top.offset(2, 6, 2))) {
            BlockState s = level.getBlockState(p);
            if (s.is(Blocks.CAMPFIRE) && s.getValue(CampfireBlock.LIT) != lit) {
                level.setBlockAndUpdate(p.immutable(), s.setValue(CampfireBlock.LIT, lit));
                Daylight.follow(level, p);
                any = true;
            }
        }
        return any;
    }

    // ---- what stands there

    /** A platform of rough stone with a pyre on it, taller than a man. */
    private static void beacon(ServerLevel level, BlockPos middle, RandomSource random) {
        tread(level, middle, 3.6, random, Blocks.COARSE_DIRT.defaultBlockState());
        BlockPos c = middle.north(BEHIND);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                pillar(level, c.offset(dx, 0, dz), rubble(random));
                if (corner) {
                    put(level, c.offset(dx, 1, dz), Blocks.COBBLESTONE_WALL.defaultBlockState());
                } else {
                    put(level, c.offset(dx, 1, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                put(level, c.offset(dx, 1, dz), log(Direction.Axis.X));
                put(level, c.offset(dx, 2, dz), log(Direction.Axis.Z));
                if (dx == 0 && dz == 0) {
                    put(level, c.above(3), Blocks.HAY_BLOCK.defaultBlockState());
                    put(level, c.above(4), cold(true));
                } else if (dx == 0 || dz == 0) {
                    put(level, c.offset(dx, 3, dz), cold(false));
                }
            }
        }
        // Two steps up, and more wood for whoever comes next.
        put(level, c.south(3), Blocks.COBBLESTONE_SLAB.defaultBlockState());
        for (int i = 0; i < 3; i++) {
            BlockPos p = c.offset(-5, 0, i - 1);
            BlockPos g = Footing.ground(level, p.getX(), p.getZ());
            put(level, g, log(Direction.Axis.X));
            put(level, g.east(), log(Direction.Axis.X));
            if (i == 1) {
                put(level, g.above(), log(Direction.Axis.X));
            }
        }
    }

    private static BlockState cold(boolean signal) {
        return Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false).setValue(CampfireBlock.SIGNAL_FIRE, signal);
    }

    private static BlockState log(Direction.Axis axis) {
        return Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState rubble(RandomSource random) {
        return (switch (random.nextInt(4)) {
            case 0 -> Blocks.MOSSY_COBBLESTONE;
            case 1 -> Blocks.STONE;
            default -> Blocks.COBBLESTONE;
        }).defaultBlockState();
    }

    /** Sand, a rail with gaps in it, and somewhere to sit for those who like to watch. */
    private static void lists(ServerLevel level, BlockPos middle, RandomSource random) {
        for (int dx = -9; dx <= 9; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                floor(level, middle.offset(dx, 0, dz), random.nextInt(5) == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState());
                boolean rail = Math.abs(dz) == 6 && Math.floorMod(dx, 6) != 0 || Math.abs(dx) == 9 && Math.abs(dz) > 2;
                if (rail) {
                    post(level, middle.offset(dx, 0, dz), Math.abs(dx) == 9 && Math.abs(dz) == 6);
                }
            }
        }
        for (int dx = -5; dx <= 5; dx++) {
            if (Math.abs(dx) > 1) {
                BlockPos p = middle.offset(dx, 0, -8);
                put(level, Footing.ground(level, p.getX(), p.getZ()), log(Direction.Axis.X));
            }
        }
    }

    /** Grain, on its way to nowhere. */
    private static void wagon(ServerLevel level, BlockPos middle) {
        BlockPos c = middle.offset(-4, 0, -3);
        int y = Footing.ground(level, c.getX(), c.getZ()).getY();
        for (int dx = 0; dx < 4; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                BlockPos p = c.offset(dx, 0, dz).atY(y);
                pillar(level, p.below(), Blocks.COARSE_DIRT.defaultBlockState());
                put(level, p, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
                if (dx > 0) {
                    put(level, p.above(), (dx + dz) % 3 == 0 ? Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP) : Blocks.HAY_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
                }
            }
        }
        // Three wheels; the fourth has rolled off.
        wheel(level, c.offset(0, 0, -1).atY(y), Direction.NORTH);
        wheel(level, c.offset(3, 0, -1).atY(y), Direction.NORTH);
        wheel(level, c.offset(3, 0, 2).atY(y), Direction.SOUTH);
        BlockPos lost = Footing.ground(level, middle.getX() + 3, middle.getZ() - 1);
        put(level, lost, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState());
        BlockPos spilt = Footing.ground(level, middle.getX() - 5, middle.getZ() + 1);
        put(level, spilt, Blocks.HAY_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
        put(level, Footing.ground(level, middle.getX() - 6, middle.getZ() - 1), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.SOUTH));
    }

    private static void wheel(ServerLevel level, BlockPos p, Direction out) {
        put(level, p, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, out).setValue(TrapDoorBlock.HALF, Half.BOTTOM));
    }

    /** Whatever could be carried out of the houses, across the road, with a way through that four can hold. */
    private static void barricade(ServerLevel level, BlockPos middle, RandomSource random) {
        tread(level, middle, 5, random, Blocks.DIRT_PATH.defaultBlockState());
        for (int dx = -9; dx <= 9; dx++) {
            if (Math.abs(dx) < 3) {
                continue;
            }
            BlockPos g = ground(level, middle.offset(dx, 0, -6));
            switch (random.nextInt(4)) {
                case 0 -> put(level, g, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
                case 1 -> put(level, g, Blocks.HAY_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
                default -> {
                    put(level, g, Blocks.SPRUCE_FENCE.defaultBlockState());
                    put(level, g.above(), Blocks.SPRUCE_FENCE.defaultBlockState());
                }
            }
            if (dx % 3 == 0) {
                put(level, ground(level, middle.offset(dx, 0, -5)), log(Direction.Axis.Z));
            }
        }
        for (int side : new int[] {-3, 3}) {
            lamp(level, middle.offset(side, 0, -5));
        }
        BlockPos fire = ground(level, middle.offset(6, 0, 2));
        put(level, fire, Blocks.CAMPFIRE.defaultBlockState());
    }

    /** A fire that has been kept for some nights. */
    private static void watch(ServerLevel level, BlockPos middle, RandomSource random) {
        BlockPos fire = middle.north(BEHIND);
        tread(level, fire, 3, random, Blocks.COARSE_DIRT.defaultBlockState());
        put(level, ground(level, fire), Blocks.CAMPFIRE.defaultBlockState());
        for (int i = -1; i <= 1; i++) {
            put(level, ground(level, fire.offset(-3, 0, i)), log(Direction.Axis.Z));
            put(level, ground(level, fire.offset(3, 0, i)), log(Direction.Axis.Z));
        }
        put(level, ground(level, fire.offset(-1, 0, -3)), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        lamp(level, fire.offset(1, 0, -3));
    }

    /** Trunks, stacked by people who would rather be somewhere else. */
    private static void timber(ServerLevel level, BlockPos middle) {
        for (int side : new int[] {-1, 1}) {
            BlockPos c = middle.offset(side * 8, 0, 3);
            int y = ground(level, c).getY();
            for (int row = 0; row < 3; row++) {
                for (int i = 0; i < 3 - row; i++) {
                    for (int k = -2; k <= 2; k++) {
                        BlockPos p = c.offset(side * i, 0, k).atY(y + row);
                        if (row == 0) {
                            pillar(level, p.below(), Blocks.COARSE_DIRT.defaultBlockState());
                        }
                        put(level, p, Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
                    }
                }
            }
        }
        for (int[] s : new int[][] {{-4, 6}, {3, 7}, {6, 6}, {-7, 7}, {0, 9}}) {
            put(level, ground(level, middle.offset(s[0], 0, s[1])), Blocks.STRIPPED_OAK_LOG.defaultBlockState());
        }
    }

    /** An oak that was old when the Imperium was young, and the stones that somebody set around it. */
    private static void grove(ServerLevel level, BlockPos middle, RandomSource random) {
        for (int dx = -9; dx <= 9; dx++) {
            for (int dz = -11; dz <= 7; dz++) {
                double d = Math.hypot(dx, dz + 2);
                if (d < 9.5 - random.nextDouble() * 2.5) {
                    floor(level, middle.offset(dx, 0, dz), random.nextInt(3) == 0 ? Blocks.PODZOL.defaultBlockState() : Blocks.MOSS_BLOCK.defaultBlockState());
                }
            }
        }
        BlockPos c = ground(level, middle.offset(0, 0, -BEHIND - 1));
        int high = 9;
        BlockState bark = Blocks.DARK_OAK_WOOD.defaultBlockState();
        for (int dx = 0; dx < 3; dx++) {
            for (int dz = 0; dz < 3; dz++) {
                BlockPos p = c.offset(dx - 1, 0, dz - 1);
                pillar(level, p.below(), bark);
                boolean corner = dx != 1 && dz != 1;
                for (int y = 0; y < (corner ? 5 + random.nextInt(3) : high); y++) {
                    put(level, p.above(y), bark);
                }
            }
        }
        // Roots, and limbs as thick as other trees.
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + random.nextDouble() * 0.4;
            for (int r = 2; r < 4 + random.nextInt(2); r++) {
                BlockPos p = ground(level, c.offset((int) Math.round(Math.cos(a) * r), 0, (int) Math.round(Math.sin(a) * r)));
                // Whoever comes to the hollow between them is not to fall over one.
                if (p.distManhattan(middle) > 2) {
                    put(level, p, bark);
                }
            }
            for (int r = 1; r < 5; r++) {
                put(level, c.offset((int) Math.round(Math.cos(a) * r), high - 2 + r / 2 + i % 2, (int) Math.round(Math.sin(a) * r)), bark);
            }
        }
        BlockState leaf = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                for (int dy = -2; dy <= 4; dy++) {
                    double d = Math.sqrt(dx * dx + dz * dz + dy * dy * 3.2);
                    BlockPos p = c.offset(dx, high + dy, dz);
                    if (d < 7 - random.nextDouble() * 1.4 && level.getBlockState(p).isAir()) {
                        put(level, p, leaf);
                    }
                }
            }
        }
        for (int i = 0; i < 7; i++) {
            double a = Math.PI * 2 * (i + 0.5) / 7 + Math.PI / 2;
            BlockPos p = ground(level, middle.offset((int) Math.round(Math.cos(a) * 8), 0, (int) Math.round(Math.sin(a) * 8 - 2)));
            for (int y = 0; y <= random.nextInt(3); y++) {
                put(level, p.above(y), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
            }
        }
    }

    /** Sand that has been glass more than once. */
    private static void ring(ServerLevel level, BlockPos middle) {
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < 7.4) {
                    floor(level, middle.offset(dx, 0, dz), Blocks.SMOOTH_SANDSTONE.defaultBlockState());
                } else if (d < 8.4) {
                    floor(level, middle.offset(dx, 0, dz), Blocks.STONE_BRICKS.defaultBlockState());
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + 0.3;
            lamp(level, middle.offset((int) Math.round(Math.cos(a) * 9), 0, (int) Math.round(Math.sin(a) * 9)));
        }
    }

    // ---- by hand

    private static BlockPos ground(ServerLevel level, BlockPos p) {
        return Footing.ground(level, p.getX(), p.getZ());
    }

    private static void post(ServerLevel level, BlockPos p, boolean tall) {
        BlockPos g = ground(level, p);
        put(level, g, Blocks.SPRUCE_FENCE.defaultBlockState());
        if (tall) {
            put(level, g.above(), Blocks.SPRUCE_FENCE.defaultBlockState());
            put(level, g.above(2), Blocks.LANTERN.defaultBlockState());
        }
    }

    private static void lamp(ServerLevel level, BlockPos p) {
        post(level, p, true);
    }

    private static void tread(ServerLevel level, BlockPos middle, double r, RandomSource random, BlockState with) {
        for (int dx = (int) -r; dx <= r; dx++) {
            for (int dz = (int) -r; dz <= r; dz++) {
                if (Math.hypot(dx, dz) < r - random.nextDouble()) {
                    floor(level, middle.offset(dx, 0, dz), with);
                }
            }
        }
    }

    /** The ground itself, wherever it is earth. */
    private static void floor(ServerLevel level, BlockPos p, BlockState with) {
        BlockPos g = ground(level, p).below();
        BlockState s = level.getBlockState(g);
        if (s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.SAND)) {
            put(level, g, with);
        }
    }

    /** Fills in below, down to firm ground. */
    private static void pillar(ServerLevel level, BlockPos top, BlockState with) {
        put(level, top, with);
        for (BlockPos q = top.below(); !level.getBlockState(q).isSolid() && top.getY() - q.getY() < 6; q = q.below()) {
            put(level, q, with);
        }
    }

    private static void put(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        Daylight.follow(level, p);
    }
}
