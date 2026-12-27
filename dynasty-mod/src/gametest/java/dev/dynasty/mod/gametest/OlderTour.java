package dev.dynasty.mod.gametest;

import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.worldgen.Cellars;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.rpg.Sagas;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SitePlan;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * Opens a world that an earlier version of DYNASTY has made: {@code -Dtour.world=/path/to/saves/World}. Whoever went to bed in
 * the old version has to wake up as the same person in this one, with whatever has been dug since under the places they knew;
 * and has to do so again after the first save by the new version.
 */
public final class OlderTour implements FabricClientGameTest {
    private static final int LOAD_TICKS = 6000;

    @Override
    public void runTest(ClientGameTestContext context) {
        String world = System.getProperty("tour.world", "");
        if (!Guide.wants("older") || world.isEmpty()) {
            Guide.finish(context);
            return;
        }
        context.runOnClient(m -> {
            m.options.renderDistance().set(10);
            copy(Path.of(world), m.getLevelSource().getBaseDir().resolve("Older"));
        });
        open(context);
        String before = ask(context, OlderTour::who);
        say("woke up as " + before);
        context.waitTicks(100);
        shoot(context, "older-woken");
        // Nobody comes out for a ghost, and nobody else could look at two castles in a minute.
        Guide.onServer(context, (server, player) -> {
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        context.runOnClient(m -> m.gui.hud.toggle());
        for (SettlementType type : new SettlementType[] {SettlementType.VILLAGE, SettlementType.CASTLE, SettlementType.TOWN}) {
            SitePlan plan = type == SettlementType.CASTLE ? home() : FlawTour.near(type);
            SitePlan.Piece room = plan.below("gaol").or(() -> plan.below("undercroft")).orElse(null);
            say(type + " " + plan.info().name() + (room == null ? " has no room for anything below" : ": " + room.blueprint().id()));
            if (room == null) {
                continue;
            }
            double[] at = FlawTour.turn(room, room.blueprint().width() / 2.0, 14, room.blueprint().depth() / 2.0);
            double up = type == SettlementType.CASTLE ? 50 : 24;
            Guide.look(context, at[0], at[1] + up, at[2] + up, at[0], at[1], at[2]);
            context.waitFor(m -> Cellars.isOpen(plan), 1200);
            shoot(context, "older-" + type.name().toLowerCase(java.util.Locale.ROOT));
        }
        context.runOnClient(m -> m.gui.hud.toggle());
        Guide.onServer(context, (server, player) -> player.setGameMode(GameType.SURVIVAL));
        context.waitTicks(40);
        String left = ask(context, OlderTour::who);
        shut(context);
        open(context);
        String found = ask(context, OlderTour::who);
        if (!left.equals(found)) {
            throw new AssertionError("Left as " + left + "\nbut came back as " + found);
        }
        say("came back as " + found);
        shut(context);
        Guide.finish(context);
    }

    private static SitePlan home() {
        LandModel land = LiveLand.model();
        return land.plans().get(land.homeland().castle().value());
    }

    /** Everything about somebody that has to outlast a new version. */
    private static String who(MinecraftServer server, ServerPlayer player) {
        Hero h = Heroes.of(player);
        List<String> pack = Stream.iterate(0, i -> i < player.getInventory().getContainerSize(), i -> i + 1).map(player.getInventory()::getItem)
                .filter(s -> !s.isEmpty()).map(Object::toString).sorted().toList();
        var saga = Sagas.single(h.saga()).getAsJsonObject();
        // Mana comes back by itself.
        saga.remove("mana");
        return saga + "\n" + pack + "\nin year " + CampaignManager.simulation().orElseThrow().clock().date().year();
    }

    private static void open(ClientGameTestContext context) {
        context.runOnClient(m -> m.gui.setScreen(new DynastyTitleScreen()));
        String label = Component.translatable("dynasty.menu.continue").getString();
        context.waitFor(m -> m.gui.screen() instanceof DynastyTitleScreen s && Guide.widgets(s, OakButton.class).stream()
                .anyMatch(b -> b.getMessage().getString().equals(label) && b.active), 400);
        Guide.press(context, "dynasty.menu.continue");
        context.waitFor(m -> m.level != null && m.player != null && m.gui.screen() == null, LOAD_TICKS);
    }

    private static void shut(ClientGameTestContext context) {
        context.runOnClient(m -> m.disconnectFromWorld(Component.empty()));
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
    }

    private static String ask(ClientGameTestContext context, BiFunction<MinecraftServer, ServerPlayer, String> what) {
        AtomicReference<String> out = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> out.set(what.apply(server, player)));
        context.waitFor(m -> out.get() != null, 400);
        return out.get();
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).withSize(Guide.WIDTH, Guide.HEIGHT).disableCounterPrefix());
    }

    private static void copy(Path from, Path to) {
        try (Stream<Path> all = Files.walk(from)) {
            for (Path p : all.toList()) {
                Path there = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(there);
                } else if (!p.getFileName().toString().equals("session.lock")) {
                    Files.copy(p, there);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void say(String what) {
        System.out.println("[tour] " + what);
    }
}
