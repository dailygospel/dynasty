package dev.dynasty.mod.gametest;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.world.level.gamerules.GameRules;

/** Keeps the creatures of the night out of the tests, where they blow holes in the ground and pick off whoever is being watched. */
public final class QuietNights implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (server instanceof GameTestServer) {
                server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            }
        });
    }
}
