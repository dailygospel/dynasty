package dev.dynasty.mod.gametest;

import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.screen.LoadScreen;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.OakButton;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;

/**
 * Deletes campaigns from a full list and goes on with the newest that is left: {@code -Ddynasty.tour=saves -Dtour.world=/path/to/saves/World}.
 * The world is copied under several names; only one copy is whole, for it is the one that is opened.
 */
public final class SavesTour implements FabricClientGameTest {
    private static final int SAVES = 8;
    private static final int LOAD_TICKS = 6000;

    @Override
    public void runTest(ClientGameTestContext context) {
        String world = System.getProperty("tour.world", "");
        if (!Guide.wants("saves") || world.isEmpty()) {
            Guide.finish(context);
            return;
        }
        context.runOnClient(m -> lay(Path.of(world), m.getLevelSource().getBaseDir()));
        context.runOnClient(m -> m.gui.setScreen(new DynastyTitleScreen()));
        resumable(context);
        Guide.press(context, "dynasty.menu.load_campaign");
        context.waitFor(m -> m.gui.screen() instanceof LoadScreen && !names(m.gui.screen()).isEmpty(), 400);
        int rows = context.computeOnClient(m -> names(m.gui.screen()).size());
        if (rows >= SAVES) {
            throw new AssertionError("All " + SAVES + " campaigns fit on one page, so nothing is tested");
        }
        // The newest goes first, then the oldest ones from the bottom of the list, until fewer are left than fit.
        List<String> left = new ArrayList<>();
        for (int i = SAVES - 1; i >= 0; i--) {
            left.add("Save " + i);
        }
        delete(context, left, left.getFirst());
        while (left.size() >= rows) {
            context.runOnClient(m -> {
                for (int i = 0; i < SAVES; i++) {
                    m.gui.screen().mouseScrolled(0, 0, 0, -1);
                }
            });
            delete(context, left, left.getLast());
            List<String> shown = context.computeOnClient(m -> names(m.gui.screen()));
            if (shown.size() != Math.min(rows, left.size())) {
                throw new AssertionError("Of " + left + " only " + shown + " are shown");
            }
        }
        context.takeScreenshot(TestScreenshotOptions.of("saves-left").withSize(Guide.WIDTH, Guide.HEIGHT).disableCounterPrefix());
        Guide.press(context, "gui.back");
        context.waitFor(m -> m.gui.screen() instanceof DynastyTitleScreen, 100);
        // It looks again which is the newest.
        context.waitTicks(60);
        resumable(context);
        Guide.press(context, "dynasty.menu.continue");
        context.waitFor(m -> m.level != null && m.player != null && m.gui.screen() == null, LOAD_TICKS);
        String opened = context.computeOnClient(m -> m.getSingleplayerServer().getWorldData().getLevelName());
        if (!opened.equals(left.getFirst())) {
            throw new AssertionError("Went on with " + opened + " instead of " + left.getFirst());
        }
        System.out.println("[tour] went on with " + opened + " after deleting " + (SAVES - left.size()) + " of " + SAVES);
        context.runOnClient(m -> m.disconnectFromWorld(Component.empty()));
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
        Guide.finish(context);
    }

    private static void resumable(ClientGameTestContext context) {
        String label = Component.translatable("dynasty.menu.continue").getString();
        context.waitFor(m -> m.gui.screen() instanceof DynastyTitleScreen s && Guide.widgets(s, OakButton.class).stream()
                .anyMatch(b -> b.getMessage().getString().equals(label) && b.active), 400);
    }

    private static void delete(ClientGameTestContext context, List<String> left, String name) {
        // The newest is chosen when the list opens, and a second click on it would open it.
        if (!name.equals(left.getFirst())) {
            context.runOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).stream().filter(a -> a.getMessage().getString().equals(name)).findFirst()
                    .orElseThrow(() -> new AssertionError(name + " is not on the list: " + names(m.gui.screen()))).onPress(null));
        }
        context.waitTicks(2);
        Guide.press(context, "dynasty.load.delete");
        context.waitTicks(2);
        Guide.press(context, "dynasty.load.sure");
        left.remove(name);
        context.waitTicks(40);
        context.runOnClient(m -> {
            if (names(m.gui.screen()).contains(name) || Files.exists(m.getLevelSource().getBaseDir().resolve(name))) {
                throw new AssertionError(name + " is still there");
            }
        });
    }

    private static List<String> names(net.minecraft.client.gui.screens.Screen screen) {
        return Guide.widgets(screen, Area.class).stream().map(a -> a.getMessage().getString()).toList();
    }

    /** Lays out copies under names of their own, the last one played most recently. */
    private static void lay(Path world, Path saves) {
        try {
            for (int i = 0; i < SAVES; i++) {
                Path to = saves.resolve("Save " + i);
                if (i == SAVES - 2) {
                    OlderTour.copy(world, to);
                }
                Files.createDirectories(to);
                CompoundTag level = NbtIo.readCompressed(world.resolve("level.dat"), NbtAccounter.unlimitedHeap());
                CompoundTag data = level.getCompoundOrEmpty("Data");
                data.putString("LevelName", "Save " + i);
                data.putLong("LastPlayed", 1_700_000_000_000L + i * 86_400_000L);
                NbtIo.writeCompressed(level, to.resolve("level.dat"));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
