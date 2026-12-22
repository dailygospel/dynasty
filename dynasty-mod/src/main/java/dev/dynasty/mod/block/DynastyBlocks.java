package dev.dynasty.mod.block;

import dev.dynasty.mod.DynastyMod;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Building materials that vanilla has no match for. Textures and models come from {@code tools/gen_blocks.py}. */
public final class DynastyBlocks {
    /** Straw roofing. */
    public static final Block THATCH = register("thatch", Block::new, thatch());
    /** Sloped straw roofing. */
    public static final Block THATCH_STAIRS = register("thatch_stairs", p -> new StairBlock(THATCH.defaultBlockState(), p), thatch());
    /** Straw roofing for ridges. */
    public static final Block THATCH_SLAB = register("thatch_slab", SlabBlock::new, thatch());
    /** Limewashed daub between timbers. */
    public static final Block PLASTER = register("plaster", Block::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.CALCITE).mapColor(MapColor.QUARTZ));

    private DynastyBlocks() {
    }

    /** Forces class init and lists the blocks for creative testing. */
    public static void register() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> {
            tab.accept(THATCH);
            tab.accept(THATCH_STAIRS);
            tab.accept(THATCH_SLAB);
            tab.accept(PLASTER);
        });
    }

    private static BlockBehaviour.Properties thatch() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.HAY_BLOCK).mapColor(MapColor.WOOD).strength(0.8F).ignitedByLava();
    }

    private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
        Identifier id = Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, name);
        Block block = Registry.register(BuiltInRegistries.BLOCK, id, factory.apply(properties.setId(ResourceKey.create(Registries.BLOCK, id))));
        Registry.register(BuiltInRegistries.ITEM, id,
                new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(ResourceKey.create(Registries.ITEM, id))));
        return block;
    }
}
