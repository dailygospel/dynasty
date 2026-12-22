package dev.dynasty.mod.client.campaign;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.worldgen.ContinentBiomeSource;
import dev.dynasty.mod.worldgen.ContinentGenerator;
import dev.dynasty.strategy.worldgen.Difficulty;
import java.io.IOException;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.FileUtil;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/** Creates campaign worlds, skipping the vanilla world creation screens. */
public final class CampaignLauncher {
    private static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET,
            Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, "campaign"));

    private CampaignLauncher() {
    }

    /**
     * Creates a campaign and enters it.
     *
     * @param client client
     * @param parent screen to return to if creation fails
     * @param name campaign name
     * @param seed campaign seed
     * @param choices everything else that shapes the campaign
     * @param mode game mode; survival except when testing
     * @throws IOException if no folder can be made for the save
     */
    public static void create(Minecraft client, Screen parent, String name, long seed, ContinentGenerator.Choices choices,
                              GameType mode) throws IOException {
        String folder = FileUtil.findAvailableName(client.getLevelSource().getBaseDir(), name, "");
        LevelSettings settings = new LevelSettings(name, mode, new LevelSettings.DifficultySettings(
                vanilla(choices.difficulty()), choices.difficulty() == Difficulty.IRONBLOOD, true), mode == GameType.CREATIVE,
                WorldDataConfiguration.DEFAULT);
        client.createWorldOpenFlows().createFreshLevel(folder, settings, new WorldOptions(seed, false, false),
                registries -> dimensions(registries, choices), parent);
    }

    private static WorldDimensions dimensions(HolderLookup.Provider registries, ContinentGenerator.Choices choices) {
        LevelStem stem = registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(PRESET).value().overworld().orElseThrow();
        ContinentGenerator generator = new ContinentGenerator(
                new ContinentBiomeSource(registries.lookupOrThrow(Registries.BIOME)), choices);
        return new WorldDimensions(Map.of(LevelStem.OVERWORLD, new LevelStem(stem.type(), generator)));
    }

    private static net.minecraft.world.Difficulty vanilla(Difficulty d) {
        return switch (d) {
            case STORY -> net.minecraft.world.Difficulty.EASY;
            case STANDARD -> net.minecraft.world.Difficulty.NORMAL;
            case HARD, IRONBLOOD -> net.minecraft.world.Difficulty.HARD;
        };
    }
}
