package dev.dynasty.mod.gametest;

import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.client.campaign.CampaignLauncher;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.worldgen.ContinentGenerator;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.worldgen.Difficulty;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

/** Leaves a campaign and returns to it with the Continue button: the realms must be exactly as they were left. */
public final class ResumeCampaign implements FabricClientGameTest {
    private static final int LOAD_TICKS = 6000;
    private static final int DAYS = 40;

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(m -> {
            m.options.renderDistance().set(5);
            try {
                CampaignLauncher.create(m, new DynastyTitleScreen(), "Resume", 11,
                        new ContinentGenerator.Choices(4096, 3, 20, Difficulty.STANDARD), GameType.SURVIVAL);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        context.waitFor(m -> m.level != null && m.player != null, LOAD_TICKS);
        String left = realms(context, 24 * DAYS);
        context.runOnClient(m -> m.disconnectFromWorld(Component.empty()));
        // The harness puts the disconnection off until after this tick, so the title screen has to be opened once it is through.
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
        context.runOnClient(m -> m.gui.setScreen(new DynastyTitleScreen()));
        String label = Component.translatable("dynasty.menu.continue").getString();
        context.waitFor(m -> m.gui.screen() instanceof DynastyTitleScreen && resume(m, label).active, 400);
        context.runOnClient(m -> resume(m, label).onPress(null));
        context.waitFor(m -> m.level != null && m.player != null, LOAD_TICKS);
        String found = realms(context, 0);
        if (!left.equals(found)) {
            throw new AssertionError("Left " + left + "\nbut found " + found);
        }
        context.runOnClient(m -> m.disconnectFromWorld(Component.empty()));
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
        // The harness insists on ending at vanilla's title screen, which the game itself always replaces.
        context.setScreen(() -> new TitleScreen() { });
    }

    private static OakButton resume(Minecraft client, String label) {
        return client.gui.screen().children().stream().filter(OakButton.class::isInstance).map(OakButton.class::cast)
                .filter(b -> b.getMessage().getString().equals(label)).findFirst().orElseThrow();
    }

    /** Lets some hours pass, then describes the realms. The test harness steps client and server in turn, so neither may wait. */
    private static String realms(ClientGameTestContext context, int hours) {
        AtomicReference<String> out = new AtomicReference<>();
        context.runOnClient(m -> m.getSingleplayerServer().execute(() -> {
            Simulation sim = CampaignManager.simulation().orElseThrow();
            sim.advance(hours);
            var state = sim.state();
            out.set("day " + state.day() + " " + state.kingdoms() + state.settlements());
        }));
        context.waitFor(m -> out.get() != null, 400);
        return out.get();
    }
}
