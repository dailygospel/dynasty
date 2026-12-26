package dev.dynasty.mod.gametest;

import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.level.GameType;

/** What lies under the grass: the gaol of a village and the undercroft of a castle, with the ways down to them and whoever lives there. */
public final class CellarTour implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("cellars")) {
            Guide.finish(context);
            return;
        }
        Guide.begin(context, "Cellars");
        // Nobody comes out for a ghost.
        Guide.onServer(context, (server, player) -> {
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        SitePlan village = FlawTour.near(SettlementType.VILLAGE);
        SitePlan.Piece gaol = village.below("gaol").orElseThrow();
        see(context, gaol, "gaol-turret", 10, 15, 14, 5.5, 13, 2);
        see(context, gaol, "gaol-room", 1.3, 3.4, 8, 6, 1.6, 6);
        see(context, gaol, "gaol-cells", 5, 2.9, 5.5, 5, 1.8, 11);
        LandModel land = LiveLand.model();
        SitePlan castle = land.plans().get(land.homeland().castle().value());
        SitePlan.Piece under = castle.below("undercroft").orElseThrow();
        // Those who live there come a few at a time.
        see(context, under, "castle-gallery", 14, 3, 25, 14, 2, 10);
        context.waitTicks(300);
        see(context, castle.below("stair").orElseThrow(), "castle-stair", 3.5, 15, 9, 2, 13.5, 3);
        see(context, under, "castle-gallery", 14, 3, 25, 14, 2, 10);
        see(context, under, "castle-stores", 10.5, 3.6, 10.5, 3, 1.5, 3);
        see(context, under, "castle-prison", 26.5, 3.8, 10.5, 18, 1.5, 4);
        see(context, under, "castle-kitchen", 10.5, 3.6, 20.5, 2, 1.6, 18.5);
        see(context, under, "castle-dormitory", 10.5, 3.6, 23.5, 3, 1.2, 26.5);
        see(context, under, "castle-guards", 17.5, 3.6, 20.5, 26, 1.4, 18);
        see(context, under, "castle-strongroom", 17.5, 3.6, 23.6, 25, 1.2, 27);
        SitePlan.Piece mouth = castle.below().stream().filter(p -> p.blueprint().id().endsWith("drain_mouth")).findFirst().orElseThrow();
        see(context, mouth, "castle-drain", 5, 4.5, 13, 2, 1, 2);
        Guide.leave(context);
    }

    /** From and to are places on the piece's own plan, front to the south. */
    private static void see(ClientGameTestContext context, SitePlan.Piece p, String name, double x, double y, double z, double tx, double ty, double tz) {
        double[] from = FlawTour.turn(p, x, y, z);
        double[] to = FlawTour.turn(p, tx, ty, tz);
        Guide.look(context, from[0], from[1], from[2], to[0], to[1], to[2]);
        context.takeScreenshot(TestScreenshotOptions.of("cellar-" + name).withSize(Guide.WIDTH, Guide.HEIGHT).disableCounterPrefix());
    }
}
