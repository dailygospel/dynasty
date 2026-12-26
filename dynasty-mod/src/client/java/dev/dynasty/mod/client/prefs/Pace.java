package dev.dynasty.mod.client.prefs;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;

/** Watches how fast pictures come, and lets everything that may cost less know how much less that is. */
public final class Pace {
    /** Sparks and smoke that are left, by what the {@link Governor} says. */
    private static final float[] SPARKS = {1, 0.75F, 0.55F, 0.4F, 0.25F};
    /** Distances from which people are drawn more simply. */
    private static final float[] SIGHT = {1, 0.85F, 0.7F, 0.55F, 0.45F};
    /** Nanoseconds over which pictures are counted, and a picture that took longer than this was no picture but a halt. */
    private static final long SPAN = 500_000_000L;
    private static final long HALT = 400_000_000L;
    /** Ticks after coming into the world in which it is still being built up. */
    private static final int ARRIVAL = 200;

    private static final Governor GOVERNOR = new Governor();
    private static int level;
    private static int pictures;
    private static long from;
    private static long last;
    private static int here;

    private Pace() {
    }

    /** Starts watching. */
    public static void register() {
        LevelRenderEvents.END_MAIN.register(c -> picture(System.nanoTime()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null) {
                here = 0;
                Stopwatch.stop();
                level = 0;
                GOVERNOR.forget();
            } else {
                here++;
            }
        });
    }

    private static void picture(long now) {
        Minecraft client = Minecraft.getInstance();
        // In the background and behind menus the game slows down on purpose, or shows something else.
        if (client.gui.screen() == null && last != 0) {
            Stopwatch.picture(client, now - last);
        }
        boolean counts = here > ARRIVAL && client.isWindowActive() && client.gui.screen() == null && now - last < HALT;
        last = now;
        if (!counts) {
            from = now;
            pictures = 0;
            return;
        }
        pictures++;
        if (now - from >= SPAN) {
            level = GOVERNOR.look((now - from) / 1e9, pictures, target(client));
            from = now;
            pictures = 0;
        }
    }

    /** Nobody can have more pictures than they allow, or than their screen shows. */
    private static int target(Minecraft client) {
        int most = client.options.framerateLimit().get();
        if (client.options.enableVsync().get()) {
            int shown = Math.round(client.getWindow().findBestMonitor().currentMode().getRefreshRate());
            most = shown > 0 ? Math.min(most, shown) : most;
        }
        return Math.min(Pref.PACE.get(), most);
    }

    /** @return share of all sparks, smoke and dust that there should be */
    public static float sparks() {
        return Pref.SPLENDOUR.share() * SPARKS[level];
    }

    /** @return what to multiply squared distances with from which people and things are drawn more simply */
    public static float sight() {
        float k = Pref.DETAIL.share() * SIGHT[level];
        return k * k;
    }

    /** @return how much is taken away at the moment, 0 for nothing */
    public static int level() {
        return level;
    }
}
