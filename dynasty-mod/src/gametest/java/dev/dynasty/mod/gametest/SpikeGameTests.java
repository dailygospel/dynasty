package dev.dynasty.mod.gametest;

import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.WandererNpc;
import dev.dynasty.mod.worldgen.SettlementPlateauFunction;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

/** Headless checks for the M0 spikes. Rendering is verified in-game (docs/verification/M0.md). */
public final class SpikeGameTests {
    /** Spike A: the wanderer spawns, has its attributes, and ticks without error for 3 seconds. */
    @GameTest(maxTicks = 100)
    public void wandererSpawnsAndTicks(GameTestHelper helper) {
        WandererNpc npc = helper.spawn(DynastyEntities.WANDERER, new BlockPos(1, 2, 1));
        helper.assertTrue(npc.getMaxHealth() == 30.0F, "max health should be 30, was " + npc.getMaxHealth());
        helper.assertTrue(npc.getAnimatableInstanceCache() != null, "GeckoLib cache present");
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(npc.isAlive(), "wanderer died while idling");
            helper.succeed();
        });
    }

    /** Spike C: the overworld noise settings decode with DYNASTY's plateau wrapping vanilla final_density. */
    @GameTest
    public void overworldUsesSettlementPlateau(GameTestHelper helper) {
        NoiseGeneratorSettings overworld = helper.getLevel().registryAccess()
                .lookupOrThrow(Registries.NOISE_SETTINGS).getValueOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var fd = overworld.noiseRouter().finalDensity();
        helper.assertTrue(fd instanceof SettlementPlateauFunction, "final_density is " + fd.getClass().getName());
        SettlementPlateauFunction p = (SettlementPlateauFunction) fd;
        helper.assertTrue(p.surfaceY() == 90 && p.radius() == 48, "unexpected plateau params " + p);
        helper.succeed();
    }

    /**
     * Spike C: real overworld terrain generation produces a flat surface at y=90 across the whole plateau radius,
     * for several world seeds.
     */
    @GameTest
    public void plateauTerrainIsFlat(GameTestHelper helper) {
        var level = helper.getLevel();
        var access = level.registryAccess();
        Holder<NoiseGeneratorSettings> settings = access.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var generator = new NoiseBasedChunkGenerator(level.getChunkSource().getGenerator().getBiomeSource(), settings);
        int[][] points = {{0, 0}, {20, -30}, {-40, 10}, {0, 47}, {-33, -33}};
        for (long seed : new long[] {1L, 42L, 20261220L}) {
            RandomState random = RandomState.createForGenerator(access.lookupOrThrow(Registries.NOISE), seed, generator, level);
            for (int[] p : points) {
                int top = generator.getFirstOccupiedHeight(p[0], p[1], Heightmap.Types.WORLD_SURFACE_WG, level, random);
                helper.assertTrue(top == 90, "seed " + seed + " at " + p[0] + "," + p[1] + ": surface y=" + top + ", expected 90");
            }
        }
        helper.succeed();
    }
}
