package dev.dynasty.mod.gametest;

import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.client.campaign.NewCampaignScreen;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.ui.OakButton;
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
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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
        context.runOnClient(m -> {
            m.options.renderDistance().set(14);
            m.gui.setScreen(new DynastyTitleScreen());
        });
        context.waitTicks(10);
        context.takeScreenshot(TestScreenshotOptions.of("m2-title").disableCounterPrefix());
        press(context, "dynasty.menu.new_campaign");
        context.waitFor(m -> m.gui.screen() instanceof NewCampaignScreen);
        context.runOnClient(m -> {
            List<TextField> fields = widgets(m.gui.screen(), TextField.class);
            fields.get(0).setValue("Tour");
            fields.get(1).setValue(System.getProperty("tour.seed", "3"));
        });
        // Long enough for the slowest preview; the picture shows whether it arrived.
        context.waitTicks(300);
        context.takeScreenshot(TestScreenshotOptions.of("m2-new-campaign").disableCounterPrefix());
        press(context, "dynasty.new_campaign.begin");
        context.waitFor(m -> m.level != null && m.player != null, LOAD_TICKS);
        onServer(context, (server, player) -> {
            player.setGameMode(GameType.SPECTATOR);
            command(server, "time set 3000");
            command(server, "gamerule minecraft:advance_time false");
            command(server, "weather clear");
        });
        context.runOnClient(m -> m.gui.hud.toggle());

        for (SettlementType type : SettlementType.values()) {
            SitePlan plan = plan(type);
            SettlementSite site = plan.info().site();
            int back = type == SettlementType.VILLAGE ? 48 : type == SettlementType.CASTLE ? 58 : 84;
            String name = type.name().toLowerCase(java.util.Locale.ROOT);
            look(context, site.x() - back, site.groundY() + 0.6 * back, site.z() - back, site.x(), site.groundY() + 4, site.z());
            shoot(context, name);
            SitePlan.Piece home = plan.pieces().stream().filter(p -> p.blueprint().door() >= 0)
                    .max(Comparator.comparingInt(p -> p.blueprint().width() * p.blueprint().depth())).orElseThrow();
            double ex = home.doorX() + 0.5 + 9 * Math.signum(home.doorX() - (home.x() + home.maxX()) / 2.0);
            double ez = home.doorZ() + 0.5 + 9 * Math.signum(home.doorZ() - (home.z() + home.maxZ()) / 2.0);
            look(context, ex, home.y() + 2.5, ez, home.doorX(), home.y() + 3.5, home.doorZ());
            shoot(context, name + "-street");
        }
        // M3: a hideout has its camp and its band.
        PointOfInterest den = LiveLand.model().map().pointsOfInterest().stream().filter(p -> p.kind() == PointOfInterest.Kind.BANDIT_HIDEOUT)
                .min(Comparator.comparingDouble(p -> Math.hypot(p.x(), p.z()))).orElseThrow();
        look(context, den.x() - 40, 120, den.z(), den.x(), 90, den.z());
        int ground = context.computeOnClient(m -> m.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, den.x() + 1, den.z() + 1));
        look(context, den.x() - 5.5, ground + 4, den.z() - 6, den.x() + 0.5, ground, den.z() + 0.5);
        context.takeScreenshot(TestScreenshotOptions.of("m3-camp").withSize(1920, 1080).disableCounterPrefix());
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
        // The harness insists on ending at vanilla's title screen, which the game itself always replaces.
        context.setScreen(() -> new TitleScreen() { });
    }

    /** The settlement of a type nearest to the middle of the continent. */
    private static SitePlan plan(SettlementType type) {
        LandModel land = LiveLand.model();
        return land.plans().stream().filter(p -> p.info().site().type() == type && !p.info().ruined())
                .min(Comparator.comparingDouble(p -> Math.hypot(p.info().site().x(), p.info().site().z()))).orElseThrow();
    }

    private static void look(ClientGameTestContext context, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(ty - y, Math.hypot(dx, dz)));
        // The camera sits at eye height above the given feet.
        onServer(context, (server, player) -> player.teleportTo(server.overworld(), x, y - player.getEyeHeight(), z, Set.of(), yaw, pitch, true));
        context.waitTicks(40);
        int last = -1;
        for (int i = 0, same = 0; i < 90 && same < 4; i++) {
            context.waitTicks(10);
            int chunks = context.computeOnClient(m -> m.level.getChunkSource().getLoadedChunksCount());
            boolean drawn = context.computeOnClient(m -> m.levelRenderer.hasRenderedAllSections());
            same = drawn && chunks == last ? same + 1 : 0;
            last = chunks;
        }
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("m2-" + name).withSize(1920, 1080).disableCounterPrefix());
    }

    private static void press(ClientGameTestContext context, String key) {
        String label = Component.translatable(key).getString();
        context.runOnClient(m -> widgets(m.gui.screen(), OakButton.class).stream().filter(b -> b.getMessage().getString().equals(label))
                .findFirst().orElseThrow(() -> new AssertionError("No button '" + label + "'")).onPress(null));
    }

    private static <T extends GuiEventListener> List<T> widgets(Screen screen, Class<T> type) {
        return screen.children().stream().filter(type::isInstance).map(type::cast).toList();
    }

    private interface Deed {
        void run(MinecraftServer server, ServerPlayer player);
    }

    private static void onServer(ClientGameTestContext context, Deed deed) {
        context.runOnClient(m -> {
            MinecraftServer server = m.getSingleplayerServer();
            server.execute(() -> deed.run(server, server.getPlayerList().getPlayers().getFirst()));
        });
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
