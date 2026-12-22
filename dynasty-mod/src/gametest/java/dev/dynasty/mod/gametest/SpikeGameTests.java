package dev.dynasty.mod.gametest;

import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.WandererNpc;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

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
}
