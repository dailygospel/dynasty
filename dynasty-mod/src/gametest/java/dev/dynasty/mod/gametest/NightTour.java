package dev.dynasty.mod.gametest;

import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * The same few places at midnight under a full and a new moon, and at midday, to judge how dark a night is. With a shader pack
 * {@code -Dtour.nights="NIGHT_BRIGHTNESS=20.0,MIN_LIGHT=1.0;NIGHT_BRIGHTNESS=8.0"} takes all of them once for each group of
 * settings, laid over those the pack has. {@code -Dtour.views=street,country} goes to these places only.
 */
public final class NightTour implements FabricClientGameTest {
    private record View(String name, double x, double y, double z, double tx, double ty, double tz) {
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("nights")) {
            Guide.finish(context);
            return;
        }
        Guide.begin(context, "Nights");
        String only = System.getProperty("tour.views", "");
        List<View> views = views().stream().filter(v -> only.isEmpty() || List.of(only.split(",")).contains(v.name)).toList();
        List<String> variants = List.of(System.getProperty("tour.nights", "").split(";"));
        for (View v : views) {
            for (String[] hour : new String[][] {{"full", "18000"}, {"new", "114000"}, {"noon", "6000"}}) {
                Guide.onServer(context, (server, player) -> Guide.command(server, "time set " + hour[1]));
                Guide.look(context, v.x, v.y, v.z, v.tx, v.ty, v.tz);
                for (int i = 0; i < (hour[0].equals("noon") ? 1 : variants.size()); i++) {
                    if (!variants.get(i).isBlank()) {
                        String settings = variants.get(i);
                        context.runOnClient(m -> set(m, settings));
                    }
                    // Eyes need a while to get used to the dark.
                    context.waitTicks(30);
                    context.takeScreenshot(TestScreenshotOptions.of("night-" + v.name + "-" + hour[0] + "-" + i).withSize(Guide.WIDTH, Guide.HEIGHT).disableCounterPrefix());
                }
            }
        }
        Guide.leave(context);
    }

    private static List<View> views() {
        LandModel land = LiveLand.model();
        SitePlan town = land.plans().get(land.homeland().town().value());
        SitePlan village = land.plans().get(land.homeland().home().value());
        SitePlan.Piece gate = town.pieces().stream().filter(p -> p.blueprint().function().equals("gate")).findFirst().orElseThrow();
        SettlementSite t = town.info().site();
        SettlementSite v = village.info().site();
        double gx = (gate.x() + gate.maxX() + 1) / 2.0;
        double gz = (gate.z() + gate.maxZ() + 1) / 2.0;
        boolean along = Math.abs(gate.doorX() + 0.5 - gx) < Math.abs(gate.doorZ() + 0.5 - gz);
        double ox = along ? 0 : Math.signum(gx - t.x());
        double oz = along ? Math.signum(gz - t.z()) : 0;
        double eye = t.groundY() + 1.7;
        double out = village.reach() + 30;
        int ground = LiveLand.chunk((int) (v.x() + out) >> 4, v.z() >> 4).ground(LiveLand.column((int) (v.x() + out), v.z()));
        return List.of(new View("street", gx - 9 * ox, eye, gz - 9 * oz, gx - 40 * ox, eye + 2, gz - 40 * oz),
                new View("gate", gx + 26 * ox + 6 * oz, eye + 1, gz + 26 * oz + 6 * ox, gx, eye + 5, gz),
                new View("village", v.x() + 22, v.groundY() + 2, v.z() + 16, v.x() - 6, v.groundY() + 3, v.z() - 6),
                new View("country", v.x() + out, ground + 2.7, v.z(), v.x() + out + 60, ground + 4, v.z() + 30));
    }

    /** Writes settings over those of the pack in use, and has Iris read them. */
    private static void set(Minecraft game, String settings) {
        if (!FabricLoader.getInstance().isModLoaded("iris")) {
            return;
        }
        try (Stream<Path> files = Files.list(game.gameDirectory.toPath().resolve("shaderpacks"))) {
            List<String> ours = Arrays.stream(settings.split(",")).toList();
            for (Path file : files.filter(f -> f.toString().endsWith(".zip.txt")).toList()) {
                String kept = Files.readAllLines(file, StandardCharsets.ISO_8859_1).stream()
                        .filter(l -> ours.stream().noneMatch(o -> l.startsWith(o.substring(0, o.indexOf('=') + 1)))).collect(Collectors.joining("\n"));
                Files.writeString(file, kept + "\n" + String.join("\n", ours) + "\n", StandardCharsets.ISO_8859_1);
            }
            Class.forName("net.irisshaders.iris.Iris").getMethod("reload").invoke(null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Iris would not read its settings again", e);
        }
    }
}
