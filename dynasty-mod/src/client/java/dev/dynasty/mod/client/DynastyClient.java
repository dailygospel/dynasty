package dev.dynasty.mod.client;

import dev.dynasty.mod.client.campaign.Atlas;
import dev.dynasty.mod.client.combat.ClientCombat;
import dev.dynasty.mod.client.fx.Ruin;
import dev.dynasty.mod.client.fx.Spectacle;
import dev.dynasty.mod.client.holding.Siting;
import dev.dynasty.mod.client.hud.Overlay;
import dev.dynasty.mod.client.prefs.Pace;
import dev.dynasty.mod.client.render.CombatRendering;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.screen.DefeatScreen;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.screen.Gaze;
import dev.dynasty.mod.client.screen.PauseMenu;
import dev.dynasty.mod.client.screen.Vow;
import dev.dynasty.mod.client.sound.Score;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;

/** Client-only entrypoint: rendering, UI, input. */
public final class DynastyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Pace.register();
        Siting.register();
        ClientCombat.register();
        CombatRendering.register();
        Known.register();
        Spectacle.register();
        Ruin.register();
        Overlay.register();
        Score.register();
        Atlas.register();
        ClientTickEvents.END_CLIENT_TICK.register(Vow::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Gaze::tick);

        // Spike D: replace the vanilla main menu whenever it would be shown (startup, after leaving a world).
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen.getClass() == TitleScreen.class) {
                client.gui.setScreen(new DynastyTitleScreen());
            } else if (screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
                client.gui.setScreen(new PauseMenu());
            } else if (DefeatScreen.replaces(screen)) {
                client.gui.setScreen(new DefeatScreen(client.level != null && client.level.getLevelData().isHardcore()));
            }
        });
    }
}
