package dev.dynasty.mod.holding;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.worldgen.LookProcessor;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.terrain.Blueprint;
import dev.dynasty.terrain.Blueprints;
import dev.dynasty.terrain.Look;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * A blueprint, turned and in the materials of a place, as a list of blocks in the order builders lay them: from the ground
 * up and round the walls, and whatever hangs or leans on something last. The order never changes, so that the number of
 * blocks already laid says which are still missing.
 *
 * @param plan the blueprint it was drawn from
 * @param turns clockwise quarter turns
 * @param blocks what to lay; positions count from the lowest corner of the building
 */
record Draft(Blueprint plan, int turns, List<Laid> blocks) {
    private static final Rotation[] TURNS = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};
    private static final Blueprints PLANS = Blueprints.load("ostrane");
    private static final Map<Key, Draft> KNOWN = new HashMap<>();

    private record Key(String plan, int turns, Look look) {
    }

    /**
     * One block.
     *
     * @param at where, counted from the lowest corner
     * @param state what
     * @param data what is written on a sign or in a book; null if nothing
     */
    record Laid(BlockPos at, BlockState state, CompoundTag data) {
    }

    /**
     * @param server server, which has the templates
     * @param plan name of a blueprint, such as {@code village/smithy}
     * @param turns clockwise quarter turns
     * @param look materials
     * @return the blocks
     */
    static Draft of(MinecraftServer server, String plan, int turns, Look look) {
        return KNOWN.computeIfAbsent(new Key(plan, turns & 3, look), k -> draw(server, k));
    }

    /** Forgets everything, before other data packs may be loaded. */
    static void forget() {
        KNOWN.clear();
    }

    /**
     * @param x lowest x
     * @param floor height one stands at inside
     * @param z lowest z
     * @return the space it takes up there
     */
    Box box(int x, int floor, int z) {
        int y = floor - plan.sink();
        return new Box(x, y, z, x + plan.sizeX(turns) - 1, y + plan.height() - 1, z + plan.sizeZ(turns) - 1);
    }

    private static Draft draw(MinecraftServer server, Key k) {
        Blueprint plan = PLANS.get(k.plan);
        StructureTemplate template = server.getStructureTemplateManager().get(DynastyMod.id(plan.id()))
                .orElseThrow(() -> new IllegalStateException("Missing structure template " + plan.id()));
        CompoundTag saved = template.save(new CompoundTag());
        var names = server.registryAccess().lookupOrThrow(Registries.BLOCK);
        List<BlockState> palette = new ArrayList<>();
        ListTag states = saved.getListOrEmpty(StructureTemplate.PALETTE_TAG);
        for (int i = 0; i < states.size(); i++) {
            palette.add(NbtUtils.readBlockState(names, states.getCompoundOrEmpty(i)));
        }
        StructurePlaceSettings turn = new StructurePlaceSettings().setRotation(TURNS[k.turns]);
        BlockPos origin = template.getZeroPositionWithTransform(BlockPos.ZERO, Mirror.NONE, TURNS[k.turns]);
        List<Laid> out = new ArrayList<>();
        ListTag blocks = saved.getListOrEmpty(StructureTemplate.BLOCKS_TAG);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag b = blocks.getCompoundOrEmpty(i);
            ListTag p = b.getListOrEmpty(StructureTemplate.BLOCK_TAG_POS);
            BlockState s = palette.get(b.getIntOr(StructureTemplate.BLOCK_TAG_STATE, 0));
            if (s.isAir() || s.is(Blocks.STRUCTURE_VOID)) {
                continue;
            }
            BlockPos at = StructureTemplate.calculateRelativePosition(turn, new BlockPos(p.getIntOr(0, 0), p.getIntOr(1, 0), p.getIntOr(2, 0))).offset(origin);
            StructureTemplate.StructureBlockInfo info = new StructureTemplate.StructureBlockInfo(at, s, b.getCompound(StructureTemplate.BLOCK_TAG_NBT).orElse(null));
            if (!k.look.isPlain()) {
                info = LookProcessor.of(k.look).processBlock(server.overworld(), at, at, at, info, turn);
            }
            out.add(new Laid(at, info.state().rotate(TURNS[k.turns]), info.nbt()));
        }
        double cx = (plan.sizeX(k.turns) - 1) / 2.0;
        double cz = (plan.sizeZ(k.turns) - 1) / 2.0;
        out.sort(Comparator.comparing((Laid l) -> !bears(l.state)).thenComparing(l -> l.at.getY())
                .thenComparingDouble(l -> StrictMath.atan2(l.at.getZ() - cz, l.at.getX() - cx))
                .thenComparing(l -> l.at.getX()).thenComparing(l -> l.at.getZ()));
        return new Draft(plan, k.turns, List.copyOf(out));
    }

    /** Whether something can be laid on its own. */
    private static boolean bears(BlockState s) {
        return Block.isShapeFullBlock(s.getOcclusionShape()) || Fittings.isWork(s);
    }
}
