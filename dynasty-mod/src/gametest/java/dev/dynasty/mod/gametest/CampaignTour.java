package dev.dynasty.mod.gametest;

import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.client.campaign.NewCampaignScreen;
import dev.dynasty.mod.client.screen.CreationScreen;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.ui.TextField;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Plays the M2 checklist with a real client: sets up a campaign in the wizard, enters it, visits a village, a castle, a
 * town and an outlaws' camp, and takes the pictures for docs/verification. Needs a display, so it runs on request only:
 * {@code ./gradlew :dynasty-mod:runClientGameTest}.
 */
public final class CampaignTour implements FabricClientGameTest {
    private static final int LOAD_TICKS = 6000;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("campaign")) {
            Guide.finish(context);
            return;
        }
        context.runOnClient(m -> {
            m.options.renderDistance().set(14);
            m.gui.setScreen(new DynastyTitleScreen());
        });
        context.waitTicks(10);
        context.takeScreenshot(TestScreenshotOptions.of("m2-title").disableCounterPrefix());
        Guide.press(context, "dynasty.menu.new_campaign");
        context.waitFor(m -> m.gui.screen() instanceof NewCampaignScreen);
        context.runOnClient(m -> {
            List<TextField> fields = Guide.widgets(m.gui.screen(), TextField.class);
            fields.get(0).setValue("Tour");
            fields.get(1).setValue(System.getProperty("tour.seed", "3"));
        });
        // Long enough for the slowest preview; the picture shows whether it arrived.
        context.waitTicks(300);
        context.takeScreenshot(TestScreenshotOptions.of("m2-new-campaign").disableCounterPrefix());
        Guide.press(context, "dynasty.new_campaign.begin");
        context.waitFor(m -> m.gui.screen() instanceof CreationScreen, LOAD_TICKS);
        Guide.create(context);
        Guide.press(context, "dynasty.creation.begin");
        context.waitFor(m -> m.gui.screen() == null, 200);
        Guide.onServer(context, (server, player) -> {
            player.setGameMode(GameType.SPECTATOR);
            Guide.command(server, "time set 3000");
            Guide.command(server, "gamerule minecraft:advance_time false");
            Guide.command(server, "weather clear");
        });
        context.runOnClient(m -> m.gui.hud.toggle());

        for (SettlementType type : SettlementType.values()) {
            SitePlan plan = plan(type);
            SettlementSite site = plan.info().site();
            int back = type == SettlementType.VILLAGE ? 48 : type == SettlementType.CASTLE ? 58 : 84;
            String name = type.name().toLowerCase(java.util.Locale.ROOT);
            Guide.look(context, site.x() - back, site.groundY() + 0.6 * back, site.z() - back, site.x(), site.groundY() + 4, site.z());
            shoot(context, name);
            SitePlan.Piece home = plan.pieces().stream().filter(p -> p.blueprint().door() >= 0)
                    .max(Comparator.comparingInt(p -> p.blueprint().width() * p.blueprint().depth())).orElseThrow();
            double ex = home.doorX() + 0.5 + 9 * Math.signum(home.doorX() - (home.x() + home.maxX()) / 2.0);
            double ez = home.doorZ() + 0.5 + 9 * Math.signum(home.doorZ() - (home.z() + home.maxZ()) / 2.0);
            Guide.look(context, ex, home.y() + 2.5, ez, home.doorX(), home.y() + 3.5, home.doorZ());
            shoot(context, name + "-street");
        }
        // M3: a hideout has its camp and its band. Nobody stirs for a spectator, so it takes a visitor in the flesh.
        PointOfInterest den = CampaignManager.simulation().orElseThrow().state().outlaws().values().stream().filter(b -> b.strength() >= 3)
                .map(b -> LiveLand.model().map().pointsOfInterest().get(b.hideout())).min(Comparator.comparingDouble(p -> Math.hypot(p.x(), p.z()))).orElseThrow();
        Guide.onServer(context, (server, player) -> {
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        Guide.look(context, den.x() - 40, 120, den.z(), den.x(), 90, den.z());
        int ground = context.computeOnClient(m -> m.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, den.x() + 1, den.z() + 1));
        Guide.look(context, den.x() - 5.5, ground + 4, den.z() - 6, den.x() + 0.5, ground, den.z() + 0.5);
        context.takeScreenshot(TestScreenshotOptions.of("m3-camp").withSize(Guide.WIDTH, Guide.HEIGHT).disableCounterPrefix());
        long band = context.computeOnClient(m -> (long) m.level.getEntitiesOfClass(HumanoidNpc.class, m.player.getBoundingBox().inflate(40)).size());
        if (band < 3) {
            throw new AssertionError("Only " + band + " outlaws at " + den);
        }
        context.runOnClient(m -> {
            m.gui.hud.toggle();
            m.disconnectFromWorld(Component.empty());
        });
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
        Guide.finish(context);
    }

    /** The settlement of a type nearest to the middle of the continent. */
    private static SitePlan plan(SettlementType type) {
        LandModel land = LiveLand.model();
        return land.plans().stream().filter(p -> p.info().site().type() == type && !p.info().ruined())
                .min(Comparator.comparingDouble(p -> Math.hypot(p.info().site().x(), p.info().site().z()))).orElseThrow();
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("m2-" + name).withSize(Guide.WIDTH, Guide.HEIGHT).disableCounterPrefix());
    }
}
