package dev.dynasty.mod.client.combat;

import dev.dynasty.mod.client.mount.Canter;
import dev.dynasty.mod.combat.net.CombatFx;
import dev.dynasty.mod.combat.net.FighterState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Hooks the client's side of combat into the game. */
public final class ClientCombat {
    private ClientCombat() {
    }

    /** Registers keys, receivers and ticks. */
    public static void register() {
        OwnFight.register();
        FightHud.register();
        ClientPlayNetworking.registerGlobalReceiver(FighterState.TYPE, (s, context) -> Onlookers.hear(context.client(), s));
        ClientPlayNetworking.registerGlobalReceiver(CombatFx.TYPE, (fx, context) -> Feel.show(context.client(), fx));
        // The player moves within the tick, so a dash has to be there before it; what others did is known after it.
        ClientTickEvents.START_CLIENT_TICK.register(OwnFight::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Canter.tick(client);
            Onlookers.tick(client);
            if (!client.isPaused()) {
                Feel.tick();
            }
        });
    }
}
