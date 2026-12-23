package dev.dynasty.mod.war;

import dev.dynasty.mod.entity.Baggage;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** A camp is a place while it stands, and a meadow afterwards. */
public final class EncampmentGameTests {
    /** Everything that is put up can be found, and all of it goes. */
    @GameTest(maxTicks = 2000)
    public void aCampLeavesNothingBehind(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int x = 1600 * 16 + 8;
        int z = 1600 * 16 + 8;
        for (int i = -3; i <= 3; i++) {
            for (int k = -3; k <= 3; k++) {
                level.setChunkForced(1600 + i, 1600 + k, true);
                level.getChunk(1600 + i, 1600 + k);
            }
        }
        AABB all = new AABB(x - 40, -60, z - 40, x + 40, 300, z + 40);
        Encampment[] camp = new Encampment[1];
        helper.startSequence()
                .thenExecuteAfter(20, () -> camp[0] = new Encampment(level, new double[] {x + 0.5, z + 0.5, 0, 1}, "druhmar", 5))
                .thenExecuteAfter(5, () -> {
                    List<Baggage.Kind> things = level.getEntitiesOfClass(Baggage.class, all).stream().map(Baggage::kind).toList();
                    helper.assertTrue(things.contains(Baggage.Kind.PAVILION) && things.contains(Baggage.Kind.STANDARD) && things.contains(Baggage.Kind.RACK), "there is only " + things);
                    helper.assertTrue(things.stream().filter(k -> k == Baggage.Kind.TENT).count() == 5 && things.stream().filter(k -> k == Baggage.Kind.POT).count() == 5, "there is only " + things);
                    helper.assertTrue(camp[0].messes().size() == 5 && fires(level, x, z) == 5, fires(level, x, z) + " fires burn");
                    camp[0].strike();
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(level.getEntitiesOfClass(Baggage.class, all).isEmpty(), "something was left behind");
                    helper.assertTrue(fires(level, x, z) == 0, "a fire still burns");
                    for (int i = -3; i <= 3; i++) {
                        for (int k = -3; k <= 3; k++) {
                            level.setChunkForced(1600 + i, 1600 + k, false);
                        }
                    }
                })
                .thenSucceed();
    }

    private static int fires(ServerLevel level, int x, int z) {
        int n = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = -24; i <= 24; i++) {
            for (int k = -24; k <= 24; k++) {
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x + i, z + k);
                for (int h = -2; h <= 1; h++) {
                    n += level.getBlockState(p.set(x + i, y + h, z + k)).is(Blocks.CAMPFIRE) ? 1 : 0;
                }
            }
        }
        return n;
    }
}
