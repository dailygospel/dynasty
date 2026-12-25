package dev.dynasty.mod.gametest;

import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.Spot;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.level.GameType;

/** Goes into one dungeon of every kind, wakes whoever is there and stands up to whoever it belongs to. {@code -Ddynasty.delves=vault,mine} picks kinds. */
public final class DelveTour implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("delves")) {
            Guide.finish(context);
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        Guide.begin(context, "Under the Land");
        for (String kind : System.getProperty("dynasty.delves", "vault,barrow,mine,lair,well,crypt").split(",")) {
            Delve d = LiveLand.model().delves().stream().filter(x -> x.kind().equals(kind)).findFirst().orElseThrow();
            visit(context, d);
        }
        Guide.leave(context);
    }

    private static void visit(ClientGameTestContext context, Delve d) {
        Spot step = d.step();
        mode(context, GameType.SPECTATOR);
        Spot in = d.rooms().getFirst().spots("way/in").stream().findFirst().orElse(new Spot(d.x(), d.y(), d.z(), 0));
        double dx = step.x() - d.x();
        double dz = step.z() - d.z();
        double far = Math.max(1, Math.hypot(dx, dz));
        Guide.look(context, step.x() + 0.5 + 13 * dx / far, step.y() + 6, step.z() + 0.5 + 13 * dz / far, in.x() + 0.5, step.y() + 2, in.z() + 0.5);
        shoot(context, d, "0-door");
        mode(context, GameType.SURVIVAL);
        String last = "";
        for (Delve.Room r : d.rooms()) {
            List<Spot> way = r.spots("way/in");
            if (r.sort().equals(last) || way.isEmpty() || r.sort().equals("lord")) {
                continue;
            }
            last = r.sort();
            stand(context, way.getFirst(), r);
            context.waitTicks(70);
            shoot(context, d, r.number() + "-" + r.sort());
        }
        Delve.Room end = d.last();
        Spot lord = end.spots("lord").getFirst();
        stand(context, end.spots("way/in").getFirst(), end);
        context.waitTicks(30);
        shoot(context, d, "9-lord-waits");
        Guide.onServer(context, (server, player) -> {
            double x = player.getX() - lord.x();
            double z = player.getZ() - lord.z();
            double l = Math.hypot(x, z);
            face(player, lord.x() + 0.5 + 8 * x / l, lord.y(), lord.z() + 0.5 + 8 * z / l, lord);
        });
        for (int i = 0; i < 10; i++) {
            int n = i;
            context.waitTicks(24);
            Guide.onServer(context, (server, player) -> {
                player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), e -> Math.hypot(e.getX() - lord.x(), e.getZ() - lord.z()) < 20 && e.getMaxHealth() > 200)
                        .stream().findFirst().ifPresent(e -> {
                            face(player, player.getX(), player.getY(), player.getZ(), new Spot(e.getBlockX(), e.getBlockY(), e.getBlockZ(), 0));
                            if (n == 3) {
                                e.setHealth(e.getMaxHealth() * 0.5F);
                            } else if (n == 6) {
                                e.setHealth(e.getMaxHealth() * 0.25F);
                            }
                        });
            });
            context.waitTicks(3);
            shoot(context, d, "9-lord-" + i);
        }
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), e -> e.getMaxHealth() > 200)
                .forEach(e -> e.kill(player.level())));
        context.waitTicks(40);
        stand(context, end.spots("home").getFirst(), end);
        context.waitTicks(30);
        shoot(context, d, "9-over");
    }

    private static void mode(ClientGameTestContext context, GameType type) {
        Guide.onServer(context, (server, player) -> {
            player.setGameMode(type);
            player.setPermanentlyInvulnerable(true);
        });
        context.waitTicks(2);
    }

    /** Stands at a place and looks across the room. */
    private static void stand(ClientGameTestContext context, Spot at, Delve.Room r) {
        Spot middle = new Spot((r.piece().x() + r.piece().maxX()) / 2, at.y(), (r.piece().z() + r.piece().maxZ()) / 2, 0);
        Guide.onServer(context, (server, player) -> face(player, at.x() + 0.5, at.y(), at.z() + 0.5, middle));
        context.waitTicks(30);
        for (int i = 0; i < 60 && !context.computeOnClient(m -> m.levelRenderer.hasRenderedAllSections()); i++) {
            context.waitTicks(5);
        }
    }

    private static void face(net.minecraft.server.level.ServerPlayer player, double x, double y, double z, Spot to) {
        double dx = to.x() + 0.5 - x;
        double dz = to.z() + 0.5 - z;
        player.teleportTo(player.level(), x, y, z, Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), 0, true);
    }

    private static void shoot(ClientGameTestContext context, Delve d, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("delve-" + d.kind() + "-" + name).withSize(1280, 720).disableCounterPrefix());
    }
}
