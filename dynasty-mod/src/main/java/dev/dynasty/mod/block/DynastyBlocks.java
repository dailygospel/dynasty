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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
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
    public static final Block PLASTER = register("plaster", Block::new, daub(MapColor.QUARTZ));
    /** The same, coloured with yellow earth. */
    public static final Block OCHRE_PLASTER = register("ochre_plaster", Block::new, daub(MapColor.SAND));
    /** The same, coloured with red earth. */
    public static final Block ROSE_PLASTER = register("rose_plaster", Block::new, daub(MapColor.TERRACOTTA_PINK));
    /** The same, coloured with green earth. */
    public static final Block SAGE_PLASTER = register("sage_plaster", Block::new, daub(MapColor.TERRACOTTA_LIGHT_GREEN));
    /** The same, coloured with woad. */
    public static final Block BLUE_PLASTER = register("blue_plaster", Block::new, daub(MapColor.TERRACOTTA_LIGHT_BLUE));

    /** Dressed marble of the fallen Imperium. */
    public static final Block IMPERIAL_BRICKS = register("imperial_bricks", Block::new, marble());
    /** The same after a thousand years. */
    public static final Block CRACKED_IMPERIAL_BRICKS = register("cracked_imperial_bricks", Block::new, marble());
    /** The same where water got in. */
    public static final Block MOSSY_IMPERIAL_BRICKS = register("mossy_imperial_bricks", Block::new, marble());
    /** Paving. */
    public static final Block IMPERIAL_TILES = register("imperial_tiles", Block::new, marble());
    /** Carved with the sign of the drowned chapter. */
    public static final Block IMPERIAL_RELIEF = register("imperial_relief", Block::new, marble());
    /** Fluted shaft. */
    public static final Block IMPERIAL_COLUMN = register("imperial_column", RotatedPillarBlock::new, marble());
    /** Steps. */
    public static final Block IMPERIAL_STAIRS = register("imperial_stairs", p -> new StairBlock(IMPERIAL_BRICKS.defaultBlockState(), p), marble());
    /** Slab. */
    public static final Block IMPERIAL_SLAB = register("imperial_slab", SlabBlock::new, marble());
    /** What the drowned bell is cast from. */
    public static final Block BELL_BRONZE = register("bell_bronze", Block::new, marble().sound(BlockSoundSets.COPPER).mapColor(MapColor.COLOR_BROWN));
    /** Solid ley. */
    public static final Block LEY_CRYSTAL = register("ley_crystal", Block::new,
            marble().sound(BlockSoundSets.AMETHYST_BLOCK).mapColor(MapColor.WARPED_WART_BLOCK).lightLevel(s -> 12));
    /** Paving with a rune that can wake. */
    public static final Block RUNE_TILE = register("rune_tile", Lightable::new, marble().lightLevel(Lightable.light(9)));
    /** A stone bowl that burns with ley. */
    public static final Block LEY_SCONCE = register("ley_sconce", LeySconce::new,
            marble().noOcclusion().lightLevel(Lightable.light(14)));
    /** One of the twelve parts of a vault's door. */
    public static final Block VAULT_SEAL = register("vault_seal", VaultSeal::new,
            marble().strength(-1, 3_600_000).noOcclusion().sound(BlockSoundSets.COPPER).lightLevel(s -> 5));
    /** Imperial chest. What is inside belongs to whoever opens it first. */
    public static final Block STRONGBOX = register("strongbox", Strongbox::new,
            marble().strength(-1, 3_600_000).noOcclusion().sound(BlockSoundSets.COPPER));

    /** Something to climb where a siege ladder leans. */
    public static final Block RUNGS = alone("rungs", Rungs::new,
            BlockBehaviour.Properties.of().noOcclusion().strength(-1, 3_600_000).noLootTable().noTerrainParticles().randomTicks().sound(BlockSoundSets.LADDER));

    /** What a wall of earth is made of that somebody has called out of the ground. */
    public static final Block CONJURED_STONE = alone("conjured_stone", ConjuredStone::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(6, 30).noLootTable().randomTicks().sound(BlockSoundSets.PACKED_MUD));

    private DynastyBlocks() {
    }

    /** Forces class init and lists the blocks for creative testing. */
    public static void register() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> {
            tab.accept(THATCH);
            tab.accept(THATCH_STAIRS);
            tab.accept(THATCH_SLAB);
            for (Block b : new Block[] {PLASTER, OCHRE_PLASTER, ROSE_PLASTER, SAGE_PLASTER, BLUE_PLASTER}) {
                tab.accept(b);
            }
            for (Block b : new Block[] {IMPERIAL_BRICKS, CRACKED_IMPERIAL_BRICKS, MOSSY_IMPERIAL_BRICKS, IMPERIAL_TILES, IMPERIAL_RELIEF,
                IMPERIAL_COLUMN, IMPERIAL_STAIRS, IMPERIAL_SLAB, BELL_BRONZE, LEY_CRYSTAL, RUNE_TILE, LEY_SCONCE}) {
                tab.accept(b);
            }
        });
    }

    private static BlockBehaviour.Properties daub(MapColor colour) {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.CALCITE).mapColor(colour);
    }

    private static BlockBehaviour.Properties thatch() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.HAY_BLOCK).mapColor(MapColor.WOOD).strength(0.8F).ignitedByLava();
    }

    /** Too hard for the tools of the age: the vault is walked, not dug. */
    private static BlockBehaviour.Properties marble() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(60, 1200).requiresCorrectToolForDrops().sound(BlockSoundSets.DEEPSLATE_TILES);
    }

    /** A block nobody can carry. */
    private static Block alone(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
        Identifier id = Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, name);
        return Registry.register(BuiltInRegistries.BLOCK, id, factory.apply(properties.setId(ResourceKey.create(Registries.BLOCK, id))));
    }

    private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
        Identifier id = Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, name);
        Block block = alone(name, factory, properties);
        Registry.register(BuiltInRegistries.ITEM, id,
                new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(ResourceKey.create(Registries.ITEM, id))));
        return block;
    }
}
