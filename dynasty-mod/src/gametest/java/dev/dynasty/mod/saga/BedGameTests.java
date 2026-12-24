package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.gametest.ContinentGameTests;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.SitePlan;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;

/** Whose beds are whose. */
public final class BedGameTests {
    /** In every kind of place every bed is known to belong to somebody, whatever its colour and however its house is turned, and towns have inns. */
    @GameTest(maxTicks = 4000)
    public void everyBedBelongsToSomebody(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Set<SettlementType> seen = new HashSet<>();
        for (SitePlan plan : CampaignManager.campaign().land().plans()) {
            if (plan.info().ruined() || !seen.add(plan.info().site().type())) {
                continue;
            }
            int beds = 0;
            int inns = 0;
            for (SitePlan.Piece p : plan.pieces()) {
                for (BlockPos at : BlockPos.betweenClosed(p.x(), p.y() - p.blueprint().sink(), p.z(), p.maxX(), p.y() + 24, p.maxZ())) {
                    if (level.getBlockState(at).getBlock() instanceof BedBlock) {
                        Beds.Bed b = Beds.of(CampaignManager.campaign(), at);
                        helper.assertTrue(b != null && b.plan() == plan, "nobody owns the bed at " + at.toShortString() + " in " + p.blueprint().id());
                        helper.assertTrue(b.inn() == p.blueprint().id().contains("inn"), p.blueprint().id() + " lets beds: " + b.inn());
                        beds++;
                        inns += b.inn() ? 1 : 0;
                    }
                }
            }
            helper.assertTrue(beds > 3, plan.info().name() + " has " + beds + " beds");
            helper.assertTrue(inns > 0 == (plan.info().site().type() == SettlementType.TOWN), plan.info().name() + " has " + inns + " beds to let");
        }
        helper.assertTrue(seen.size() == 3, "saw only " + seen);
        helper.succeed();
    }
}
