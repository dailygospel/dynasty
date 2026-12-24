package dev.dynasty.mod.gametest;

import dev.dynasty.combat.battle.Works;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.war.Battles;
import dev.dynasty.mod.war.FieldBattle;
import dev.dynasty.mod.war.Leaguer;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Curtain;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.level.GameType;

/**
 * Looks at sieges of real places through a real client: trebuchets at work, and an assault from its first ladder to its end.
 * {@code -Dtour.scenes=works,castle,town,breach} picks from them. Takes the pictures for docs/verification/M8.md.
 */
public final class SiegeTour implements FabricClientGameTest {
    /** Ticks for which an assault is watched at most. */
    private static final int LONGEST = Integer.getInteger("tour.longest", 6000);
    private static final int EVERY = Integer.getInteger("tour.every", 160);
    private static final int HOST = Integer.getInteger("tour.host", 100);

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("siege")) {
            Guide.finish(context);
            return;
        }
        context.getInput().resizeWindow(Guide.WIDTH, Guide.HEIGHT);
        Guide.begin(context, "Siege");
        // Nobody stirs for a spectator.
        Guide.onServer(context, (server, player) -> {
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        Curtain castle = walls(SettlementType.CASTLE, false);
        Curtain town = walls(SettlementType.TOWN, false);
        Map<String, Runnable> scenes = new LinkedHashMap<>();
        scenes.put("works", () -> works(context, walls(SettlementType.CASTLE, true)));
        scenes.put("castle", () -> storm(context, "castle", castle, ""));
        scenes.put("town", () -> storm(context, "town", town, ""));
        scenes.put("breach", () -> storm(context, "breach", walls(SettlementType.CASTLE, true), " breached"));
        String wanted = System.getProperty("tour.scenes", "");
        scenes.forEach((name, scene) -> {
            if (wanted.isEmpty() || Set.of(wanted.split(",")).contains(name)) {
                scene.run();
            }
        });
        Guide.leave(context);
    }

    /** The walls of a type of settlement nearest to the middle of the continent, if asked for with a stretch that can be brought down. */
    private static Curtain walls(SettlementType type, boolean weak) {
        Campaign c = CampaignManager.campaign();
        return c.sim().map().sites().stream().filter(s -> s.type() == type && !c.plan(s.id()).info().ruined())
                .sorted(Comparator.comparingDouble(s -> Math.hypot(s.x(), s.z()))).map(SettlementSite::id).map(id -> Leaguer.curtain(c, id))
                .filter(k -> k != null && k.high() > 0 && !(weak && Double.isNaN(k.weak()))).findFirst().orElseThrow();
    }

    /** Looks from one point before, behind or on a wall to another. */
    private static void look(ClientGameTestContext context, Curtain k, double u, double v, double y, double toU, double toV, double toY) {
        Guide.look(context, k.x(u, v), k.base() + y, k.z(u, v), k.x(toU, toV), k.base() + toY, k.z(toU, toV));
    }

    private static void command(ClientGameTestContext context, Curtain k, String what) {
        String line = String.format(Locale.ROOT, "execute positioned %.1f %d %.1f run %s", k.x(), k.base(), k.z(), what);
        Guide.onServer(context, (server, player) -> Guide.command(server, line));
    }

    private static void works(ClientGameTestContext context, Curtain k) {
        double w = k.weak();
        look(context, k, w + 16, -74, 17, w - 2, -20, 5);
        command(context, k, "dynasty siege works");
        context.waitTicks(60);
        shoot(context, "works-0");
        for (int i = 1; i <= 7; i++) {
            context.waitTicks(27);
            shoot(context, "works-" + i);
        }
        look(context, k, w + 9, -58, 3, w + 4, -50, 6);
        shoot(context, "works-near");
        look(context, k, w + 18, -26, 9, w, 0, 6);
        for (int i = 0; i < 5; i++) {
            context.waitTicks(36);
            shoot(context, "works-wall-" + i);
        }
        look(context, k, w - 8, 24, 14, w, 0, 5);
        shoot(context, "works-behind");
        command(context, k, "dynasty siege lift");
        context.waitTicks(60);
        look(context, k, w + 18, -26, 9, w, 0, 6);
        shoot(context, "works-mended");
    }

    private static void storm(ClientGameTestContext context, String name, Curtain k, String how) {
        double side = k.weak() < 0 ? -1 : 1;
        look(context, k, side * 30, -40, 24, side * 4, -4, 3);
        command(context, k, "dynasty siege " + HOST + how);
        context.waitFor(m -> battle() != null && battle().isReady(), 1200);
        context.waitTicks(40);
        shoot(context, name + "-drawn-up");
        command(context, k, "dynasty horn");
        FieldBattle b = battle();
        List<Works.Engine> engines = b.field().works().engines();
        DynastyMod.LOG.info("Tour {}: engines {}", name, engines.stream().map(e -> e.kind() + " " + e.u()).collect(Collectors.joining(", ")));
        double tower = engines.stream().filter(e -> e.kind() == Works.Kind.TOWER).mapToDouble(Works.Engine::u).findFirst().orElse(side * 12);
        double ladder = engines.stream().filter(e -> e.kind() == Works.Kind.LADDER).mapToDouble(Works.Engine::u).findFirst().orElse(side * 8);
        double[][] views = {{side * 30, -40, 24, side * 4, -4, 3}, {9, -26, 5, 0, -8, 3}, {ladder - 9, -13, 7, ladder, 0, 8}, {tower + 14, -24, 12, tower, -6, 7}, {side * -14, 26, 21, side * 3, 2, 6}};
        for (int t = 0, i = 0; t < LONGEST && b.stage() == FieldBattle.Stage.FIGHTING || i == 0; t += EVERY, i++) {
            double[] v = views[i % views.length];
            aim(context, k, v);
            context.waitTicks(EVERY);
            shoot(context, "%s-%02d-%s".formatted(name, i, List.of("wide", "gate", "ladder", "tower", "court").get(i % views.length)));
            DynastyMod.LOG.info("Tour {} at {} s: {} against {} fallen; gate {}; {}", name, b.field().time() / 20, b.fallen(0), b.fallen(1), b.field().works().opened(),
                    engines.stream().map(e -> "%s %.0f v=%.1f %.2f %s".formatted(e.kind(), e.u(), e.v(), e.raised(), e.way().open())).collect(Collectors.joining("; ")));
        }
        DynastyMod.LOG.info("Tour {}: side {} won after {} s", name, b.field().winner(), b.field().time() / 20);
        aim(context, k, views[0]);
        context.waitTicks(100);
        shoot(context, name + "-over");
        Guide.onServer(context, (server, player) -> Battles.all().forEach(Battles::drop));
        context.waitTicks(100);
        shoot(context, name + "-after");
    }

    /** Moves the camera without waiting for it to be drawn: a battle does not wait either. */
    private static void aim(ClientGameTestContext context, Curtain k, double[] v) {
        double x = k.x(v[0], v[1]);
        double y = k.base() + v[2];
        double z = k.z(v[0], v[1]);
        double dx = k.x(v[3], v[4]) - x;
        double dz = k.z(v[3], v[4]) - z;
        float pitch = (float) -Math.toDegrees(Math.atan2(k.base() + v[5] - y, Math.hypot(dx, dz)));
        Guide.onServer(context, (server, player) -> player.teleportTo(server.overworld(), x, y - player.getEyeHeight(), z, Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch, true));
    }

    private static FieldBattle battle() {
        return Battles.all().isEmpty() ? null : Battles.all().getLast();
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("m8-" + name).withSize(Guide.WIDTH, Guide.HEIGHT).disableCounterPrefix());
    }
}
