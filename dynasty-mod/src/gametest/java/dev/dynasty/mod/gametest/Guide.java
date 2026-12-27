package dev.dynasty.mod.gametest;

import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.client.campaign.NewCampaignScreen;
import dev.dynasty.mod.client.screen.CreationScreen;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.TextField;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** What all tours need: a camera, a hand on the menus and a word with the server. */
final class Guide {
    private Guide() {
    }

    /** How wide the window and the pictures are. {@code -Dtour.width=640} spares a machine that draws shader packs in software. */
    static final int WIDTH = Integer.getInteger("tour.width", 1920);
    /** The height that goes with {@link #WIDTH}. */
    static final int HEIGHT = WIDTH * 9 / 16;

    /**
     * Tours can be picked with {@code -Ddynasty.tour=wanderer,combat}; without it all of them run.
     *
     * @param name a tour
     * @return whether it should run
     */
    static boolean wants(String name) {
        String only = System.getProperty("dynasty.tour", "");
        return only.isEmpty() || List.of(only.split(",")).contains(name);
    }

    /** Starts a campaign through the menus and floats over it, unseen, on a clear morning. */
    static void begin(ClientGameTestContext context, String name) {
        context.runOnClient(m -> {
            m.options.renderDistance().set(10);
            m.gui.setScreen(new DynastyTitleScreen());
        });
        context.waitTicks(10);
        press(context, "dynasty.menu.new_campaign");
        context.waitFor(m -> m.gui.screen() instanceof NewCampaignScreen);
        context.runOnClient(m -> {
            List<TextField> fields = widgets(m.gui.screen(), TextField.class);
            fields.get(0).setValue(name);
            fields.get(1).setValue(System.getProperty("tour.seed", "3"));
        });
        context.waitTicks(20);
        press(context, "dynasty.new_campaign.begin");
        context.waitFor(m -> m.gui.screen() instanceof CreationScreen, 6000);
        create(context);
        press(context, "dynasty.creation.begin");
        context.waitFor(m -> m.gui.screen() == null, 200);
        onServer(context, (server, player) -> {
            player.setGameMode(GameType.SPECTATOR);
            command(server, "time set 3000");
            command(server, "gamerule minecraft:advance_time false");
            command(server, "weather clear");
        });
        context.runOnClient(m -> m.gui.hud.toggle());
    }

    /** Leaves the campaign that {@link #begin} started. */
    static void leave(ClientGameTestContext context) {
        context.runOnClient(m -> {
            m.gui.hud.toggle();
            m.disconnectFromWorld(Component.empty());
        });
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
        finish(context);
    }

    /** Ends a tour. The harness insists on vanilla's title screen, which the game itself always replaces. */
    static void finish(ClientGameTestContext context) {
        context.setScreen(() -> new TitleScreen() { });
    }

    static void look(ClientGameTestContext context, double x, double y, double z, double tx, double ty, double tz) {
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

    static void press(ClientGameTestContext context, String key) {
        String label = Component.translatable(key).getString();
        context.runOnClient(m -> {
            OakButton button = widgets(m.gui.screen(), OakButton.class).stream().filter(b -> b.getMessage().getString().equals(label))
                    .findFirst().orElseThrow(() -> new AssertionError("No button '" + label + "'"));
            if (!button.active) {
                throw new AssertionError("The button '" + label + "' is off");
            }
            button.onPress(null);
        });
    }

    static <T extends GuiEventListener> List<T> widgets(Screen screen, Class<T> type) {
        return screen.children().stream().filter(type::isInstance).map(type::cast).toList();
    }

    interface Deed {
        void run(MinecraftServer server, ServerPlayer player);
    }

    static void onServer(ClientGameTestContext context, Deed deed) {
        context.runOnClient(m -> {
            MinecraftServer server = m.getSingleplayerServer();
            server.execute(() -> deed.run(server, server.getPlayerList().getPlayers().getFirst()));
        });
    }

    static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** Fills in the creation screen, one more point in each of the six gifts, and turns to its second page. */
    static void create(ClientGameTestContext context) {
        for (int i = 0; i < 6; i++) {
            int n = i;
            context.runOnClient(m -> widgets(m.gui.screen(), OakButton.class).stream().filter(b -> b.getMessage().getString().equals("+")).toList().get(n).onPress(null));
            context.waitTick();
        }
        press(context, "dynasty.creation.next");
        context.waitTicks(5);
    }
}
