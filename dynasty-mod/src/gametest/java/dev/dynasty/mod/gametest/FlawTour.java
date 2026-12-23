package dev.dynasty.mod.gametest;

import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Anchor;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.util.Comparator;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Pictures of the places {@link FlawGameTests} measures: stairs, upper floors, street doors, roofs, a ruin and a big tree. */
public final class FlawTour implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("flaws")) {
            Guide.finish(context);
            return;
        }
        Guide.begin(context, "Flaws");
        SitePlan town = near(SettlementType.TOWN);
        inside(context, town, "guild_hall", "hall-stairs", 7.5, 2.7, 9.5, 2.5, 3, 6.5);
        inside(context, town, "guild_hall", "hall-council", 14, 8, 10, 4, 6.5, 6);
        inside(context, town, "inn", "inn-stairs", 5, 2.7, 3, 10, 3, 9);
        inside(context, town, "smithy", "smithy-door", 1, 3, 17, 5, 3, 9);
        inside(context, town, "church", "church-spire", -14, 26, 38, 8, 18, 10);
        SitePlan castle = near(SettlementType.CASTLE);
        inside(context, castle, "keep", "keep-hall", 13.5, 10, 13.5, 4, 8.5, 4);
        inside(context, castle, "keep", "keep-kitchen", 13.5, 2.7, 13.5, 6, 4.5, 4);
        SitePlan ruin = LiveLand.model().plans().stream().filter(p -> p.info().ruined()).findFirst().orElseThrow();
        int x = ruin.info().site().x();
        int y = ruin.info().site().groundY();
        int z = ruin.info().site().z();
        Guide.look(context, x - 26, y + 14, z - 26, x, y + 2, z);
        shoot(context, "ruin");
        tree(context);
        Guide.leave(context);
    }

    /** From and to are places on the building's own plan, front to the south. */
    private static void inside(ClientGameTestContext context, SitePlan plan, String building, String name, double x, double y, double z,
            double tx, double ty, double tz) {
        SitePlan.Piece p = plan.pieces().stream().filter(q -> q.blueprint().id().contains(building)).findFirst().orElseThrow();
        double[] from = turn(p, x, y, z);
        double[] to = turn(p, tx, ty, tz);
        Guide.look(context, from[0], from[1], from[2], to[0], to[1], to[2]);
        shoot(context, name);
    }

    private static double[] turn(SitePlan.Piece p, double x, double y, double z) {
        Spot o = p.spot(new Anchor("", 0, 0, 0, 0, true));
        Spot i = p.spot(new Anchor("", 1, 0, 0, 0, true));
        Spot k = p.spot(new Anchor("", 0, 0, 1, 0, true));
        return new double[] {o.x() + 0.5 + x * (i.x() - o.x()) + z * (k.x() - o.x()), o.y() + y, o.z() + 0.5 + x * (i.z() - o.z()) + z * (k.z() - o.z())};
    }

    /** The nearest tree with boughs: logs that lie on their side well above the ground. */
    private static void tree(ClientGameTestContext context) {
        BlockPos bough = context.computeOnClient(m -> {
            BlockPos eye = m.player.blockPosition();
            BlockPos best = null;
            for (BlockPos p : BlockPos.betweenClosed(eye.offset(-110, -30, -110), eye.offset(110, 50, 110))) {
                BlockState s = m.level.getBlockState(p);
                if (s.is(BlockTags.LOGS) && s.getValue(BlockStateProperties.AXIS) != Direction.Axis.Y && m.level.getBlockState(p.below(3)).isAir()
                        && (best == null || p.distSqr(eye) < best.distSqr(eye))) {
                    best = p.immutable();
                }
            }
            return best;
        });
        if (bough != null) {
            Guide.look(context, bough.getX() - 9, bough.getY() - 1, bough.getZ() - 9, bough.getX(), bough.getY() + 1, bough.getZ());
            shoot(context, "tree");
            Guide.look(context, bough.getX() - 2.5, bough.getY() - 2, bough.getZ() - 2.5, bough.getX() + 0.5, bough.getY() + 1.5, bough.getZ() + 0.5);
            shoot(context, "tree-close");
        }
    }

    private static SitePlan near(SettlementType type) {
        LandModel land = LiveLand.model();
        return land.plans().stream().filter(p -> p.info().site().type() == type && !p.info().ruined())
                .min(Comparator.comparingDouble(p -> Math.hypot(p.info().site().x(), p.info().site().z()))).orElseThrow();
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("flaw-" + name).withSize(1280, 720).disableCounterPrefix());
    }
}
