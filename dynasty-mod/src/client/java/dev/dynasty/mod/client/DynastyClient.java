package dev.dynasty.mod.client;

import dev.dynasty.mod.client.campaign.Atlas;
import dev.dynasty.mod.client.combat.ClientCombat;
import dev.dynasty.mod.client.fx.Spectacle;
import dev.dynasty.mod.client.hud.Overlay;
import dev.dynasty.mod.client.render.CombatRendering;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.screen.DefeatScreen;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.screen.PauseMenu;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;

/** Client-only entrypoint: rendering, UI, input. */
public final class DynastyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientCombat.register();
        CombatRendering.register();
        Known.register();
        Spectacle.register();
        Overlay.register();
        Atlas.register();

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
