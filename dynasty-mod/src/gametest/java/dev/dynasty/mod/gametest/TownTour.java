package dev.dynasty.mod.gametest;

import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

/**
 * Pictures of one settlement after the other, to see whether any two look alike. {@code -Dtour.towns=4} takes only so many of a kind,
 * {@code -Dtour.sites=0,8} only those with these numbers, and
 * {@code -Dtour.walk=true} sees them on foot, the ones closest to home first.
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
        LandModel land = LiveLand.model();
        SettlementSite home = land.plans().get(land.homeland().home().value()).info().site();
        for (SettlementType type : List.of(SettlementType.TOWN, SettlementType.CASTLE, SettlementType.VILLAGE)) {
            // In the order in which somebody who sets out from home comes to them.
            List<SitePlan> plans = land.plans().stream().filter(p -> p.info().site().type() == type && !p.info().ruined())
                    .filter(p -> sites.isEmpty() || sites.contains(p.info().site().id().value()))
                    .sorted(Comparator.comparingDouble(p -> Math.hypot(p.info().site().x() - home.x(), p.info().site().z() - home.z()))).limit(most).toList();
            for (int i = 0; i < plans.size(); i++) {
                if (Boolean.getBoolean("tour.walk")) {
                    walk(context, plans.get(i), i);
                } else {
                    visit(context, plans.get(i));
                }
            }
        }
        Guide.leave(context);
    }

    private static void visit(ClientGameTestContext context, SitePlan plan) {
        SettlementSite s = plan.info().site();
        String name = "towns-" + s.type().name().toLowerCase(Locale.ROOT) + "-" + s.id().value() + "-" + plan.info().culture().path();
        double far = s.type() == SettlementType.VILLAGE ? 52 : 80;
        double ax = -far;
        double az = far;
        double up = far * 0.95;
        SitePlan.Piece gate = plan.pieces().stream().filter(p -> p.blueprint().function().equals("gate")).findFirst().orElse(null);
        if (s.type() == SettlementType.CASTLE && gate != null) {
            // Castles are to be seen the way one comes to them, and from lower down.
            double gx = gate.doorX() - s.x();
            double gz = gate.doorZ() - s.z();
            double d = Math.hypot(gx, gz);
            ax = (gx + 0.6 * gz) / d * 105;
            az = (gz - 0.6 * gx) / d * 105;
            up = 52;
        }
        // Land in the mountains is slow to appear, so look twice.
        for (int i = 0; i < 2; i++) {
            Guide.look(context, s.x() + 0.5 + ax, s.groundY() + up, s.z() + 0.5 + az, s.x(), s.groundY() + (up == 52 ? 16 : 0), s.z());
        }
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

    /** What somebody on foot sees: the gate from the road, the street behind it, the square, and a street of houses. */
    private static void walk(ClientGameTestContext context, SitePlan plan, int nth) {
        SettlementSite s = plan.info().site();
        String name = "walk-" + s.type().name().toLowerCase(Locale.ROOT) + "-" + nth + "-" + plan.info().culture().path();
        double eye = s.groundY() + 1.7;
        SitePlan.Piece gate = plan.pieces().stream().filter(p -> p.blueprint().function().equals("gate")).findFirst().orElse(null);
        if (gate != null) {
            double gx = (gate.x() + gate.maxX() + 1) / 2.0;
            double gz = (gate.z() + gate.maxZ() + 1) / 2.0;
            boolean along = Math.abs(gate.doorX() + 0.5 - gx) < Math.abs(gate.doorZ() + 0.5 - gz);
            double ox = along ? 0 : Math.signum(gx - s.x());
            double oz = along ? Math.signum(gz - s.z()) : 0;
            Guide.look(context, gx + 30 * ox + 9 * oz, eye + 1.5, gz + 30 * oz + 9 * ox, gx, eye + 6, gz);
            shoot(context, name + "-1-gate");
            Guide.look(context, gx - 9 * ox, eye, gz - 9 * oz, gx - 40 * ox, eye + 2, gz - 40 * oz);
            shoot(context, name + "-2-street");
        }
        SitePlan.Piece landmark = plan.pieces().stream().filter(p -> List.of("church", "keep", "chapel").contains(p.blueprint().function()))
                .findFirst().orElse(plan.pieces().getFirst());
        double dx = s.x() - landmark.doorX();
        double dz = s.z() - landmark.doorZ();
        double d = Math.max(1, Math.hypot(dx, dz));
        Guide.look(context, s.x() + 0.5 + 6 * dx / d, eye, s.z() + 0.5 + 6 * dz / d, landmark.doorX(), eye + 4, landmark.doorZ());
        shoot(context, name + "-3-square");
        if (Boolean.getBoolean("tour.pace")) {
            // People need a while to come out and go about their day.
            context.waitTicks(200);
            Stacks.sample(context, name, 160);
        }
        SitePlan.Piece keep = plan.pieces().stream().filter(p -> p.blueprint().function().equals("keep")).findFirst().orElse(null);
        Spot throne = keep == null ? null : keep.blueprint().anchors().stream().filter(a -> a.kind().equals("throne")).findFirst().map(keep::spot).orElse(null);
        if (throne != null) {
            // From the door of the throne hall, and what the lord sees from the foot of the steps.
            double fx = Math.signum(keep.doorX() - throne.x()) * (keep.doorX() == throne.x() ? 0 : 1);
            double fz = Math.signum(keep.doorZ() - throne.z()) * (keep.doorZ() == throne.z() ? 0 : 1);
            Guide.look(context, throne.x() + 0.5 + 15 * fx, throne.y() + 1, throne.z() + 0.5 + 15 * fz, throne.x() + 0.5, throne.y() + 2, throne.z() + 0.5);
            shoot(context, name + "-4-throne");
            Guide.look(context, keep.doorX() + 0.5 - 6 * fx, s.groundY() + 6.7, keep.doorZ() + 0.5 - 6 * fz, keep.doorX() + 0.5 + 30 * fx, s.groundY() + 7, keep.doorZ() + 0.5 + 30 * fz);
            shoot(context, name + "-5-court");
        }
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1280, 720).disableCounterPrefix());
    }
}
