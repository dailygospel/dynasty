package dev.dynasty.mod.worldgen;

import com.mojang.serialization.MapCodec;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;

/** Places the parts of settlement buildings that fall inside a chunk. */
public final class SettlementBuilder {
    private static final Rotation[] TURNS = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private SettlementBuilder() {
    }

    /**
     * @param level level
     * @param p a building
     * @param blocks what to look for
     * @return where the building has them, whether or not they are still there
     */
    public static Set<BlockPos> find(ServerLevel level, SitePlan.Piece p, Block... blocks) {
        StructureTemplate template = level.getServer().getStructureTemplateManager().get(Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, p.blueprint().id())).orElse(null);
        Set<BlockPos> out = new HashSet<>();
        if (template != null) {
            BlockPos origin = template.getZeroPositionWithTransform(new BlockPos(p.x(), p.y() - p.blueprint().sink(), p.z()), Mirror.NONE, TURNS[p.turns()]);
            for (Block b : blocks) {
                template.filterBlocks(origin, new StructurePlaceSettings().setRotation(TURNS[p.turns()]), b).forEach(i -> out.add(i.pos().immutable()));
            }
        }
        return out;
    }

    /**
     * What a building consists of, in the materials it was built of.
     *
     * @param level level
     * @param p a building
     * @return every block of it but the air, whether or not it is still there
     */
    public static Map<BlockPos, BlockState> parts(ServerLevel level, SitePlan.Piece p) {
        return parts(level, p, false);
    }

    /**
     * @param level level
     * @param p a building
     * @param air whether to count what is cleared for it as well
     * @return every block it is made of, whether or not it is there
     */
    static Map<BlockPos, BlockState> parts(ServerLevel level, SitePlan.Piece p, boolean air) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        StructureTemplate template = level.getServer().getStructureTemplateManager().get(Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, p.blueprint().id())).orElse(null);
        if (template != null) {
            Rotation turn = TURNS[p.turns()];
            BlockPos origin = template.getZeroPositionWithTransform(new BlockPos(p.x(), p.y() - p.blueprint().sink(), p.z()), Mirror.NONE, turn);
            StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(turn);
            if (!p.look().isPlain()) {
                settings.addProcessor(LookProcessor.of(p.look()));
            }
            settings.addProcessor(new Survey(out, turn, air));
            template.placeInWorld(level, origin, new BlockPos(p.x(), p.y(), p.z()), settings, RandomSource.create(origin.asLong()), QUIET);
        }
        return out;
    }

    /**
     * Whether something stands where it should. Land that was made before there were such things has none of it.
     *
     * @param level level
     * @param p a building
     * @return whether most of it is there
     */
    public static boolean stands(ServerLevel level, SitePlan.Piece p) {
        int there = 0;
        int asked = 0;
        int n = 0;
        for (Map.Entry<BlockPos, BlockState> e : parts(level, p).entrySet()) {
            if (n++ % 7 == 0) {
                asked++;
                there += level.getBlockState(e.getKey()).is(e.getValue().getBlock()) ? 1 : 0;
            }
        }
        return there * 2 > asked;
    }

    /**
     * Builds something in land that is there already.
     *
     * @param level level
     * @param p a building
     */
    public static void raise(ServerLevel level, SitePlan.Piece p) {
        StructureTemplate template = level.getServer().getStructureTemplateManager().get(Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, p.blueprint().id())).orElseThrow();
        Rotation turn = TURNS[p.turns()];
        BlockPos origin = template.getZeroPositionWithTransform(new BlockPos(p.x(), p.y() - p.blueprint().sink(), p.z()), Mirror.NONE, turn);
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(turn).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).setKnownShape(true);
        if (!p.look().isPlain()) {
            settings.addProcessor(LookProcessor.of(p.look()));
        }
        template.placeInWorld(level, origin, new BlockPos(p.x(), p.y(), p.z()), settings, RandomSource.create(origin.asLong()), QUIET);
        Daylight.follow(level, new BoundingBox(p.x(), p.y(), p.z(), p.maxX(), p.y(), p.maxZ()));
    }

    /** Writes down what would be built, and builds none of it. */
    private record Survey(Map<BlockPos, BlockState> out, Rotation turn, boolean air) implements StructureProcessor {
        @Override
        public StructureTemplate.@Nullable StructureBlockInfo processBlock(LevelReader level, BlockPos targetPosition, BlockPos referencePos, BlockPos templateRelativePos,
                StructureTemplate.StructureBlockInfo info, StructurePlaceSettings settings) {
            if (air || !info.state().isAir()) {
                out.put(info.pos().immutable(), info.state().rotate(turn));
            }
            return null;
        }

        @Override
        public MapCodec<? extends StructureProcessor> codec() {
            throw new UnsupportedOperationException("A survey is never saved");
        }
    }

    static void build(WorldGenLevel level, ChunkPos pos) {
        StructureTemplateManager templates = level.getLevel().getServer().getStructureTemplateManager();
        for (LandModel.Placed placed : LiveLand.model().piecesIn(pos.x(), pos.z())) {
            SitePlan.Piece p = placed.piece();
            Identifier id = Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, p.blueprint().id());
            StructureTemplate template = templates.get(id)
                    .orElseThrow(() -> new IllegalStateException("Missing structure template " + id));
            if (placed.founded()) {
                level(level, pos, p);
            }
            BlockPos corner = new BlockPos(p.x(), p.y() - p.blueprint().sink(), p.z());
            BlockPos origin = template.getZeroPositionWithTransform(corner, Mirror.NONE, TURNS[p.turns()]);
            StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(TURNS[p.turns()])
                    .setBoundingBox(new BoundingBox(pos.getMinBlockX(), level.getMinY(), pos.getMinBlockZ(),
                            pos.getMaxBlockX(), level.getMaxY(), pos.getMaxBlockZ()))
                    .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).setKnownShape(true);
            if (placed.ruined()) {
                settings.addProcessor(RuinProcessor.INSTANCE);
            }
            if (!p.look().isPlain()) {
                settings.addProcessor(LookProcessor.of(p.look()));
            }
            template.placeInWorld(level, origin, new BlockPos(p.x(), p.y(), p.z()), settings,
                    RandomSource.create(origin.asLong()), QUIET);
            if (p.blueprint().id().startsWith("delve/")) {
                weed(level, pos, p);
            }
        }
    }

    /** Takes away what grew in caves on rock that a room has replaced. */
    private static void weed(WorldGenLevel level, ChunkPos pos, SitePlan.Piece p) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int low = p.y() - p.blueprint().sink();
        for (int x = Math.max(p.x(), pos.getMinBlockX()) - 1; x <= Math.min(p.maxX(), pos.getMaxBlockX()) + 1; x++) {
            for (int z = Math.max(p.z(), pos.getMinBlockZ()) - 1; z <= Math.min(p.maxZ(), pos.getMaxBlockZ()) + 1; z++) {
                for (int y = low - 1; y <= low + p.blueprint().height(); y++) {
                    BlockState s = level.getBlockState(at.set(x, y, z));
                    if (s.is(Blocks.GLOW_LICHEN) && !s.canSurvive(level, at)) {
                        level.setBlock(at, s.getFluidState().createLegacyBlock(), QUIET);
                    }
                }
            }
        }
    }

    /** Brings the plot to the building's floor: footings where the ground falls away, a cutting where it rises. */
    private static void level(WorldGenLevel level, ChunkPos pos, SitePlan.Piece p) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = Math.max(p.x(), pos.getMinBlockX()); x <= Math.min(p.maxX(), pos.getMaxBlockX()); x++) {
            for (int z = Math.max(p.z(), pos.getMinBlockZ()); z <= Math.min(p.maxZ(), pos.getMaxBlockZ()); z++) {
                int ground = LiveLand.chunk(x >> 4, z >> 4).ground(LiveLand.column(x, z));
                for (int y = ground; y < p.y(); y++) {
                    level.setBlock(at.set(x, y, z), Blocks.COBBLESTONE.defaultBlockState(), QUIET);
                }
                for (int y = p.y(); y <= ground; y++) {
                    level.setBlock(at.set(x, y, z), Blocks.AIR.defaultBlockState(), QUIET);
                }
            }
        }
    }
}
