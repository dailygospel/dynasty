package dev.dynasty.mod.gametest;

import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.SitePlan;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

/**
 * Pictures of one settlement after the other, to see whether any two look alike. {@code -Dtour.towns=4} takes only so many of a kind,
 * {@code -Dtour.sites=0,8} only those with these numbers.
 */
public final class TownTour implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("towns")) {
            Guide.finish(context);
            return;
        }
        Guide.begin(context, "Towns");
        String only = System.getProperty("tour.sites", "");
        List<Integer> sites = only.isEmpty() ? List.of() : Arrays.stream(only.split(",")).map(Integer::valueOf).toList();
        int most = Integer.getInteger("tour.towns", 100);
        for (SettlementType type : List.of(SettlementType.TOWN, SettlementType.CASTLE, SettlementType.VILLAGE)) {
            LiveLand.model().plans().stream().filter(p -> p.info().site().type() == type && !p.info().ruined())
                    .filter(p -> sites.isEmpty() || sites.contains(p.info().site().id().value())).limit(most).forEach(p -> visit(context, p));
        }
        Guide.leave(context);
    }

    private static void visit(ClientGameTestContext context, SitePlan plan) {
        SettlementSite s = plan.info().site();
        String name = "towns-" + s.type().name().toLowerCase(Locale.ROOT) + "-" + s.id().value() + "-" + plan.info().culture().path();
        double far = s.type() == SettlementType.TOWN ? 80 : 52;
        Guide.look(context, s.x() + 0.5 - far, s.groundY() + far * 0.95, s.z() + 0.5 + far, s.x(), s.groundY(), s.z());
        shoot(context, name + "-above");
        // From the edge of the square, at the height of a rider's eyes.
        SitePlan.Piece church = plan.pieces().stream().filter(p -> List.of("church", "hall", "inn", "chapel").contains(p.blueprint().function()))
                .findFirst().orElse(plan.pieces().getFirst());
        double dx = s.x() - church.doorX();
        double dz = s.z() - church.doorZ();
        double d = Math.max(1, Math.hypot(dx, dz));
        Guide.look(context, s.x() + 7 * dx / d, s.groundY() + 5.5, s.z() + 7 * dz / d, church.doorX(), s.groundY() + 6, church.doorZ());
        shoot(context, name + "-square");
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1280, 720).disableCounterPrefix());
    }
}
