package dev.dynasty.mod.worldgen;

import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.LandChunk;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Chooses the blocks of one column: bedrock to topsoil, water, and whatever people laid on top. Every choice is a hash
 * or a smooth wave of the block position, so neighbouring chunks agree without looking at each other.
 */
final class Surface {
    /** Receives the blocks of a column. */
    interface Sink {
        void set(int y, BlockState state);

        /** As {@link #set}, for blocks that must look at their neighbours once the chunk around them exists. */
        void settle(int y, BlockState state);
    }

    private static final int SOIL = 4;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState LAVA = Blocks.LAVA.defaultBlockState();
    private static final int LAVA_LEVEL = -54;

    private static final Block[] COMMON_ROCK = {Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE, Blocks.STONE, Blocks.COBBLESTONE, Blocks.STONE};
    private static final Block[] HIGH_ROCK = {Blocks.STONE, Blocks.ANDESITE, Blocks.STONE, Blocks.TUFF, Blocks.STONE, Blocks.STONE, Blocks.ANDESITE};
    private static final Block[] COLD_ROCK = {Blocks.STONE, Blocks.DIORITE, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE};
    private static final Block[] DRY_ROCK = {Blocks.STONE, Blocks.GRANITE, Blocks.STONE, Blocks.PACKED_MUD, Blocks.GRANITE};
    private static final Block[] DESERT_ROCK = {Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.TERRACOTTA, Blocks.SANDSTONE,
        Blocks.RED_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE};
    private static final Block[] SCORCHED_ROCK = {Blocks.DEEPSLATE, Blocks.BLACKSTONE, Blocks.TUFF, Blocks.SMOOTH_BASALT, Blocks.DEEPSLATE};

    private Surface() {
    }

    /** Fills everything below ground, the water, and the ground cover. */
    static void fill(Sink out, LandChunk land, int i, int x, int z, CarveTest carved) {
        Terrain terrain = land.terrain(i);
        Ground cover = land.cover(i);
        int ground = land.ground(i);
        int water = land.water(i);
        int slope = land.slope(i);
        double broad = wave(x, z, 23);
        double fine = wave(x + 311, z - 97, 7);
        Block[] strata = strata(terrain);
        double warp = 2.4 * broad + 0.8 * fine;
        boolean rocky = slope >= 3 || slope == 2 && isRugged(terrain) && (broad > 0.1 || terrain == Terrain.MOUNTAIN && fine > -0.7);
        boolean bare = rocky || terrain == Terrain.MOUNTAIN && ground > 112 + 14 * broad;
        for (int y = ground - 1; y > ContinentGenerator.MIN_Y; y--) {
            if (carved.test(y)) {
                if (y < LAVA_LEVEL) {
                    out.set(y, LAVA);
                }
                continue;
            }
            int depth = ground - 1 - y;
            BlockState s;
            if (y < ContinentGenerator.MIN_Y + 5 && hash(x, y, z, 5) >= y - ContinentGenerator.MIN_Y) {
                s = Blocks.BEDROCK.defaultBlockState();
            } else if (depth == 0) {
                s = water != LandChunk.DRY ? bed(land, i, terrain, water - ground, broad, fine)
                        : top(terrain, cover, land, i, x, z, slope, rocky, broad, fine, strata, warp, y);
            } else if (depth < SOIL && !bare) {
                s = soil(terrain, water != LandChunk.DRY, depth);
            } else if (y < 8 && y < hash(x, y, z, 9)) {
                s = Blocks.DEEPSLATE.defaultBlockState();
            } else if (depth < 40) {
                s = strata[Math.floorMod((int) Math.floor((y + warp) / 2.7), strata.length)].defaultBlockState();
            } else {
                s = Blocks.STONE.defaultBlockState();
            }
            out.set(y, s);
        }
        out.set(ContinentGenerator.MIN_Y, Blocks.BEDROCK.defaultBlockState());
        for (int y = ground; y < water; y++) {
            out.set(y, WATER);
        }
        above(out, land, i, x, z, cover, ground, water, fine);
    }

    /** Whether a cave reaches a given height. */
    interface CarveTest {
        boolean test(int y);
    }

    private static boolean isRugged(Terrain t) {
        return t == Terrain.MOUNTAIN || t == Terrain.HIGHLAND || t == Terrain.ARID || t == Terrain.BLIGHTED || t == Terrain.COAST;
    }

    private static Block[] strata(Terrain t) {
        return switch (t) {
            case MOUNTAIN, HIGHLAND -> HIGH_ROCK;
            case TUNDRA -> COLD_ROCK;
            case STEPPE -> DRY_ROCK;
            case ARID -> DESERT_ROCK;
            case BLIGHTED -> SCORCHED_ROCK;
            default -> COMMON_ROCK;
        };
    }

    private static BlockState soil(Terrain t, boolean wet, int depth) {
        return (switch (t) {
            case ARID -> depth < 3 ? Blocks.SAND : Blocks.SANDSTONE;
            case BLIGHTED -> Blocks.COARSE_DIRT;
            case MARSH -> wet ? Blocks.MUD : Blocks.DIRT;
            case OCEAN -> wet ? Blocks.SAND : Blocks.DIRT;
            default -> wet && depth > 1 ? Blocks.CLAY : Blocks.DIRT;
        }).defaultBlockState();
    }

    private static BlockState bed(LandChunk land, int i, Terrain t, int depth, double broad, double fine) {
        double n = broad + 0.5 * fine;
        if (t == Terrain.MARSH) {
            return (n > 0.5 ? Blocks.CLAY : Blocks.MUD).defaultBlockState();
        }
        if (t == Terrain.ARID) {
            return Blocks.SAND.defaultBlockState();
        }
        if (land.river(i)) {
            return (n > 0.45 ? Blocks.SAND : n > -0.55 ? Blocks.GRAVEL : fine > 0 ? Blocks.CLAY : Blocks.COBBLESTONE).defaultBlockState();
        }
        if (depth > 14) {
            return (n > 0.2 ? Blocks.SAND : Blocks.GRAVEL).defaultBlockState();
        }
        return (n > 0.9 ? Blocks.CLAY : n < -0.8 ? Blocks.GRAVEL : Blocks.SAND).defaultBlockState();
    }

    private static BlockState top(Terrain t, Ground cover, LandChunk land, int i, int x, int z, int slope, boolean rocky,
                                  double broad, double fine, Block[] strata, double warp, int y) {
        int h = hash(x, 0, z, 100);
        switch (cover) {
            case TRACK, ROAD, HIGHWAY, PLAZA -> {
                return land.paving(i) == LandChunk.Paving.GREY ? paving(cover, t, h, broad, fine) : street(cover, land.paving(i), h, fine);
            }
            case FIELD -> {
                return Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
            }
            default -> {
            }
        }
        if (rocky) {
            return strata[Math.floorMod((int) Math.floor((y + warp) / 2.7), strata.length)].defaultBlockState();
        }
        // Patches fray at the edges instead of ending in a line.
        double n = broad + 0.45 * fine + (h - 50) / 170.0;
        Block b = switch (t) {
            case OCEAN, LAKE -> Blocks.SAND;
            case COAST -> y <= 65 + 1.5 * broad || n > 1.05 ? Blocks.SAND : Blocks.GRASS_BLOCK;
            case HIGHLAND -> n > 1.0 ? Blocks.STONE : n < -1.0 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK;
            case MOUNTAIN -> y > 150 + 10 * broad ? Blocks.SNOW_BLOCK
                    : y > 112 + 14 * broad || slope >= 2 && fine > 0 ? (n > 0.6 ? Blocks.GRAVEL : n < -0.7 ? Blocks.ANDESITE : Blocks.STONE)
                    : Blocks.GRASS_BLOCK;
            case STEPPE -> n > 1.05 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK;
            case MARSH -> n > 0.55 && y < 70 ? Blocks.MUD : Blocks.GRASS_BLOCK;
            case TUNDRA -> n > 0.95 ? Blocks.GRAVEL : n < -1.05 ? Blocks.STONE : Blocks.GRASS_BLOCK;
            case ARID -> n > 1.25 ? Blocks.SANDSTONE : n < -1.1 ? Blocks.RED_SAND : Blocks.SAND;
            case ENCHANTED_WOODS -> n > 0.35 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
            case BLIGHTED -> fine + (h - 50) / 90.0 > 1.2 ? Blocks.TUFF : n > 0.85 ? Blocks.SOUL_SOIL : n > 0.25 ? h < 70 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK
                    : n < -1.25 ? Blocks.MUD : Blocks.GRASS_BLOCK;
            case TEMPERATE_FOREST -> n < -1.05 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK;
            default -> Blocks.GRASS_BLOCK;
        };
        if (cover == Ground.VERGE && b == Blocks.GRASS_BLOCK && fine > 0.75 && h < 30) {
            b = Blocks.COARSE_DIRT;
        }
        return b.defaultBlockState();
    }

    private static BlockState paving(Ground cover, Terrain t, int h, double broad, double fine) {
        double worn = h / 100.0 + 0.1 * fine;
        boolean sandy = t == Terrain.ARID;
        Block b = switch (cover) {
            case TRACK -> sandy ? worn < 0.7 ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE
                    : worn < 0.86 ? Blocks.DIRT_PATH : worn < 1.0 ? Blocks.COARSE_DIRT : Blocks.GRAVEL;
            case ROAD -> worn < 0.52 ? Blocks.GRAVEL : worn < 0.74 ? sandy ? Blocks.SMOOTH_SANDSTONE : Blocks.COBBLESTONE
                    : worn < 0.92 ? Blocks.ANDESITE : Blocks.COARSE_DIRT;
            case HIGHWAY -> worn < 0.42 ? Blocks.STONE_BRICKS : worn < 0.60 ? Blocks.COBBLESTONE : worn < 0.78 ? Blocks.ANDESITE
                    : worn < 0.90 ? Blocks.CRACKED_STONE_BRICKS : Blocks.GRAVEL;
            default -> worn < 0.34 ? Blocks.COBBLESTONE : worn < 0.58 ? Blocks.STONE_BRICKS : worn < 0.80 ? Blocks.ANDESITE
                    : worn < 0.92 ? Blocks.GRAVEL : Blocks.MOSSY_COBBLESTONE;
        };
        return b.defaultBlockState();
    }

    /** Towns that build in a stone of their own pave with it too, mixed with whatever carts bring in. */
    private static BlockState street(Ground cover, LandChunk.Paving stone, int h, double fine) {
        double worn = h / 100.0 + 0.1 * fine;
        if (cover == Ground.TRACK) {
            return (worn < 0.7 ? Blocks.DIRT_PATH : worn < 0.9 ? Blocks.COARSE_DIRT : Blocks.GRAVEL).defaultBlockState();
        }
        Block[] mix = switch (stone) {
            case GREY -> new Block[] {Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.ANDESITE};
            case BRICK -> new Block[] {Blocks.BRICKS, Blocks.GRANITE, Blocks.COBBLESTONE};
            case TUFF -> new Block[] {Blocks.TUFF_BRICKS, Blocks.TUFF, Blocks.ANDESITE};
            case DARK -> new Block[] {Blocks.DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF};
            case PALE -> new Block[] {Blocks.POLISHED_CALCITE_BRICKS, Blocks.CALCITE, Blocks.POLISHED_DIORITE};
            case SAND -> new Block[] {Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE};
            case MUD -> new Block[] {Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.SMOOTH_SANDSTONE};
        };
        // Streets are laid in cobbles, squares in dressed stone.
        double dressed = cover == Ground.PLAZA ? 0.55 : cover == Ground.HIGHWAY ? 0.35 : 0.1;
        return (worn < dressed ? mix[0] : worn < 0.72 ? mix[1] : worn < 0.97 ? mix[2] : Blocks.GRAVEL).defaultBlockState();
    }

    private static void above(Sink out, LandChunk land, int i, int x, int z, Ground cover, int ground, int water, double fine) {
        int h = hash(x, 1, z, 100);
        switch (cover) {
            case ROAD, HIGHWAY, PLAZA -> {
                if (land.step(i)) {
                    out.set(ground, (cover == Ground.ROAD ? h < 30 ? Blocks.MOSSY_COBBLESTONE_SLAB : Blocks.COBBLESTONE_SLAB
                            : h < 60 ? Blocks.STONE_BRICK_SLAB : Blocks.ANDESITE_SLAB).defaultBlockState());
                }
            }
            case BRIDGE, PARAPET -> bridge(out, land, i, cover, ground, water, h);
            case FIELD -> crop(out, x, z, ground, h, fine);
            case HEDGE -> {
                BlockState leaves = (h < 70 ? Blocks.OAK_LEAVES : Blocks.AZALEA_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
                out.set(ground, leaves);
                if (h % 5 == 0) {
                    out.set(ground + 1, leaves);
                }
            }
            default -> {
            }
        }
    }

    /** Each field of a village grows one thing, so the crop depends on a coarse cell and only the ripeness on the block. */
    private static void crop(Sink out, int x, int z, int y, int h, double fine) {
        int kind = hash(Math.floorDiv(x, 24), 2, Math.floorDiv(z, 24), 10);
        int age = Math.clamp((int) (4.5 + 2.5 * fine + h % 3 - 1), 0, 7);
        BlockState s = kind < 6 ? Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, Math.max(3, age))
                : kind < 7 ? Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, age)
                : kind < 8 ? Blocks.POTATOES.defaultBlockState().setValue(CropBlock.AGE, age)
                : kind < 9 ? Blocks.BEETROOTS.defaultBlockState().setValue(BlockStateProperties.AGE_3, age * 3 / 7)
                : AIR;
        if (h >= 3 && !s.isAir()) {
            out.set(y, s);
        }
    }

    private static void bridge(Sink out, LandChunk land, int i, Ground cover, int ground, int water, int h) {
        int deck = land.deck(i);
        boolean parapet = cover == Ground.PARAPET;
        if (land.way(i).orElse(Road.Kind.TRACK) == Road.Kind.TRACK) {
            if (parapet && land.pier(i)) {
                for (int y = ground; y <= deck; y++) {
                    out.set(y, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
                }
                return;
            }
            out.set(deck - 1, (parapet ? Blocks.STRIPPED_SPRUCE_WOOD : h < 80 ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS).defaultBlockState());
            if (parapet) {
                out.settle(deck, Blocks.SPRUCE_FENCE.defaultBlockState());
            }
            return;
        }
        BlockState stone = masonry(h);
        out.set(deck - 1, parapet ? stone : paving(Ground.HIGHWAY, Terrain.HEARTLAND, h, 0, 0));
        if (deck - 2 >= water) {
            out.set(deck - 2, parapet ? stone : Blocks.STONE_BRICKS.defaultBlockState());
        }
        if (land.pier(i)) {
            for (int y = ground; y < deck - 1; y++) {
                out.set(y, masonry(hash(i, y, deck, 100)));
            }
        }
        if (parapet) {
            if (land.pier(i)) {
                out.set(deck, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                out.set(deck + 1, Blocks.STONE_BRICK_SLAB.defaultBlockState());
            } else {
                out.settle(deck, Blocks.STONE_BRICK_WALL.defaultBlockState());
            }
        } else if (land.step(i)) {
            out.set(deck, Blocks.STONE_BRICK_SLAB.defaultBlockState());
        }
    }

    private static BlockState masonry(int h) {
        return (h < 62 ? Blocks.STONE_BRICKS : h < 76 ? Blocks.MOSSY_STONE_BRICKS : h < 88 ? Blocks.CRACKED_STONE_BRICKS : Blocks.COBBLESTONE)
                .defaultBlockState();
    }

    /** A smooth, cheap pattern between about -1.4 and 1.4 with features roughly {@code size} blocks across. */
    private static double wave(int x, int z, double size) {
        double a = x / size;
        double b = z / size;
        return 0.7 * Math.sin(a * 1.31 + 1.7 * Math.sin(b * 0.83 + 0.4)) + 0.7 * Math.sin(b * 1.17 + 1.9 * Math.sin(a * 0.71 + 2.1));
    }

    /** Uniform hash in {@code [0, bound)}. */
    static int hash(int x, int y, int z, int bound) {
        long k = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ y * 0x165667B19E3779F9L;
        k = (k ^ k >>> 31) * 0xBF58476D1CE4E5B9L;
        k ^= k >>> 29;
        return (int) Long.remainderUnsigned(k, bound);
    }
}
