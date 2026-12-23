package dev.dynasty.mod.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.Difficulty;
import dev.dynasty.terrain.Ground;
import dev.dynasty.terrain.LandChunk;
import dev.dynasty.terrain.LandModel;
import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.jspecify.annotations.Nullable;

/**
 * Generates a campaign's continent from its {@link LandModel}. The world seed is the campaign seed; everything else the
 * player chose in the New Campaign wizard is stored with the generator, so a world always knows how it was made.
 */
public final class ContinentGenerator extends ChunkGenerator {
    /** Lowest block. */
    static final int MIN_Y = -64;
    private static final int HEIGHT = 384;
    private static final int CARVER_RANGE = 8;
    /** Depth below the grass that can be seen from outside a cave, and the largest number of blocks that counts as a scrap. */
    private static final int CRUST = 48;
    private static final int SCRAP = 24;
    private static final Codec<Difficulty> DIFFICULTY = Codec.STRING.xmap(
            s -> Difficulty.valueOf(s.toUpperCase(Locale.ROOT)), d -> d.name().toLowerCase(Locale.ROOT));
    /** Codec. */
    public static final MapCodec<ContinentGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource),
            Choices.CODEC.fieldOf("campaign").forGetter(g -> g.choices)).apply(i, i.stable(ContinentGenerator::new)));

    private final Choices choices;

    /**
     * What the player chose, apart from the seed.
     *
     * @param size continent edge in blocks
     * @param kingdoms kingdoms at the dawn of history
     * @param historyYears simulated history
     * @param difficulty difficulty
     */
    public record Choices(int size, int kingdoms, int historyYears, Difficulty difficulty) {
        /** Codec. */
        public static final Codec<Choices> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(CampaignSettings.MIN_SIZE, CampaignSettings.MAX_SIZE).fieldOf("size").forGetter(Choices::size),
                Codec.intRange(3, 8).fieldOf("kingdoms").forGetter(Choices::kingdoms),
                Codec.intRange(0, 200).fieldOf("history_years").forGetter(Choices::historyYears),
                DIFFICULTY.fieldOf("difficulty").forGetter(Choices::difficulty)).apply(i, Choices::new));

        /**
         * @param seed world seed
         * @return complete campaign settings
         */
        public CampaignSettings withSeed(long seed) {
            return new CampaignSettings(seed, size, kingdoms, historyYears, difficulty);
        }
    }

    /**
     * @param biomeSource biomes
     * @param choices campaign choices
     */
    public ContinentGenerator(BiomeSource biomeSource, Choices choices) {
        super(biomeSource);
        this.choices = choices;
    }

    /** @return the campaign choices this world was made with */
    public Choices choices() {
        return choices;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /** No vanilla structures: every building in DYNASTY belongs to a settlement or place on the strategic map. */
    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
        return ChunkGeneratorStructureState.createForFlat(random, seed, getOrigin(random), biomeSource, Stream.empty());
    }

    /** New characters start beside a living village near the middle of the continent. */
    @Override
    public ChunkPos getOrigin(RandomState random) {
        return LiveLand.isBound() ? StartingPlace.find(LiveLand.model()) : ChunkPos.ZERO;
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random,
            StructureManager structures, @Nullable WorldGenRegion region, Set<Holder<Biome>> possibleBiomes) {
        return CompletableFuture.supplyAsync(() -> {
            build(chunk, random);
            return chunk;
        }, Util.backgroundExecutor().forName("buildTerrain"));
    }

    private void build(ChunkAccess chunk, RandomState random) {
        ChunkPos pos = chunk.getPos();
        LandChunk land = LiveLand.chunk(pos.x(), pos.z());
        CarvingMask caves = caves(pos, random, land);
        LevelChunkSection[] sections = chunk.getSections();
        for (LevelChunkSection s : sections) {
            s.acquire();
        }
        try {
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (int i = 0; i < 256; i++) {
                int lx = i & 15;
                int lz = i >> 4;
                int x = pos.getMinBlockX() + lx;
                int z = pos.getMinBlockZ() + lz;
                int roof = roof(land, i);
                CarvingMask.Column hollow = caves.getColumn(lx, lz);
                Surface.fill(new Surface.Sink() {
                    @Override
                    public void set(int y, BlockState state) {
                        sections[y - MIN_Y >> 4].setBlockState(lx, y & 15, lz, state, false);
                    }

                    @Override
                    public void settle(int y, BlockState state) {
                        set(y, state);
                        chunk.markPosForPostProcessing(at.set(x, y, z));
                    }
                }, land, i, x, z, y -> y < roof && hollow.isCarved(y));
            }
            crumbs(sections, land);
            cascades(chunk, land);
        } finally {
            for (LevelChunkSection s : sections) {
                s.release();
            }
        }
    }

    /** Clears away scraps of rock that a cave left hanging just below the grass, where they would be seen from outside. */
    private static void crumbs(LevelChunkSection[] sections, LandChunk land) {
        for (int i = 0; i < 256; i++) {
            for (int y = land.ground(i) - 1; y > land.ground(i) - CRUST; y--) {
                if (block(sections, i & 15, y, i >> 4).isAir() || !block(sections, i & 15, y - 1, i >> 4).isAir()) {
                    continue;
                }
                Set<BlockPos> scrap = new LinkedHashSet<>(Set.of(new BlockPos(i & 15, y, i >> 4)));
                ArrayDeque<BlockPos> queue = new ArrayDeque<>(scrap);
                // What reaches the chunk's edge may well be held beyond it.
                boolean held = false;
                while (!held && !queue.isEmpty()) {
                    BlockPos p = queue.poll();
                    held = scrap.size() > SCRAP || p.getX() == 0 || p.getX() == 15 || p.getZ() == 0 || p.getZ() == 15;
                    for (Direction d : held ? new Direction[0] : Direction.values()) {
                        BlockPos q = p.relative(d);
                        if (!block(sections, q.getX(), q.getY(), q.getZ()).isAir() && scrap.add(q)) {
                            queue.add(q);
                        }
                    }
                }
                if (!held) {
                    scrap.forEach(p -> sections[p.getY() - MIN_Y >> 4].setBlockState(p.getX(), p.getY() & 15, p.getZ(), Blocks.AIR.defaultBlockState(), false));
                }
            }
        }
    }

    private static BlockState block(LevelChunkSection[] sections, int x, int y, int z) {
        return sections[y - MIN_Y >> 4].getBlockState(x, y & 15, z);
    }

    /** Where a river drops a step, let the water flow over the edge once the chunk is live. */
    private static void cascades(ChunkAccess chunk, LandChunk land) {
        for (int i = 0; i < 256; i++) {
            int w = land.water(i);
            if (w == LandChunk.DRY) {
                continue;
            }
            int x = i & 15;
            int z = i >> 4;
            boolean drop = x > 0 && lower(land, i - 1, w) || x < 15 && lower(land, i + 1, w)
                    || z > 0 && lower(land, i - 16, w) || z < 15 && lower(land, i + 16, w)
                    || (x == 0 || x == 15 || z == 0 || z == 15) && land.river(i);
            if (drop) {
                chunk.markPosForPostProcessing(new BlockPos(chunk.getPos().getMinBlockX() + x, w - 1, chunk.getPos().getMinBlockZ() + z));
            }
        }
    }

    private static boolean lower(LandChunk land, int i, int level) {
        return land.water(i) != LandChunk.DRY && land.water(i) < level;
    }

    /** Height caves may reach: they open on wild hillsides, and stay well below water, roads and buildings. */
    private static int roof(LandChunk land, int i) {
        int ground = land.ground(i);
        if (land.water(i) != LandChunk.DRY) {
            return ground - 9;
        }
        if (land.cover(i) != Ground.WILD) {
            return ground - 14;
        }
        return land.slope(i) >= 2 ? ground : ground - 7;
    }

    private CarvingMask caves(ChunkPos pos, RandomState random, LandChunk land) {
        CarvingMask mask = new CarvingMask(MIN_Y + 1, 200);
        WorldgenRandom rng = new WorldgenRandom(new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
        Iterable<Holder<WorldCarver>> carvers = getBiomeGenerationSettings(biomeSource.possibleBiomes().iterator().next()).getCarvers();
        for (int dx = -CARVER_RANGE; dx <= CARVER_RANGE; dx++) {
            for (int dz = -CARVER_RANGE; dz <= CARVER_RANGE; dz++) {
                ChunkPos source = new ChunkPos(pos.x() + dx, pos.z() + dz);
                int index = 0;
                for (Holder<WorldCarver> carver : carvers) {
                    rng.setLargeFeatureSeed(random.seed() + index++, source.x(), source.z());
                    if (carver.value().isStartChunk(rng)) {
                        carver.value().carve(random.verticalAnchors(), rng, pos, source, mask);
                    }
                }
            }
        }
        return mask;
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        SettlementBuilder.build(level, chunk.getPos());
        super.applyBiomeDecoration(level, chunk, structures);
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        ChunkPos center = region.getCenter();
        // The first moment at which everything around has been built and grown.
        Settling.mark(region, region.getChunk(center.x(), center.z()));
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
        random.setDecorationSeed(region.getSeed(), center.getMinBlockX(), center.getMinBlockZ());
        NaturalSpawner.spawnMobsForChunkGeneration(region, center.getWorldPosition().atY(region.getMaxY()), center, random);
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heights, RandomState random) {
        LandChunk land = LiveLand.chunk(x >> 4, z >> 4);
        int i = LiveLand.column(x, z);
        NoiseColumn out = new NoiseColumn(MIN_Y, HEIGHT);
        for (int y = MIN_Y; y < land.ground(i); y++) {
            out.setSolid(y);
        }
        for (int y = land.ground(i); y < land.water(i); y++) {
            out.setFluid(y, Blocks.WATER.defaultBlockState());
        }
        return out;
    }

    @Override
    public void addDebugScreenInfo(BiConsumer<String, String> fact, RandomState random, BlockPos feet, SamplerContext context) {
        LandChunk land = LiveLand.chunk(feet.getX() >> 4, feet.getZ() >> 4);
        int i = LiveLand.column(feet.getX(), feet.getZ());
        fact.accept("DYNASTY", land.terrain(i) + " " + land.cover(i) + " ground " + land.ground(i));
    }

    @Override
    public int getGenDepth() {
        return HEIGHT;
    }

    @Override
    public int getSeaLevel() {
        return LandModel.SEA_LEVEL;
    }

    @Override
    public int getMinY() {
        return MIN_Y;
    }
}
