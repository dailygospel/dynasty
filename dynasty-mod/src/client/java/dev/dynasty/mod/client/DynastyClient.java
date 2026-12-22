package dev.dynasty.mod.client;

import dev.dynasty.mod.client.combat.ClientCombat;
import dev.dynasty.mod.client.render.CombatRendering;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.TitleScreen;

/** Client-only entrypoint: rendering, UI, input. */
public final class DynastyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientCombat.register();
        CombatRendering.register();

        // Spike D: replace the vanilla main menu whenever it would be shown (startup, after leaving a world).
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen.getClass() == TitleScreen.class) {
                client.gui.setScreen(new DynastyTitleScreen());
            }
        });
    }
}
