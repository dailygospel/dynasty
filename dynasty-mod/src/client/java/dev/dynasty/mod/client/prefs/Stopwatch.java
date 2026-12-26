package dev.dynasty.mod.client.prefs;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.fx.ShaderPacks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Times every picture for a while as somebody plays, and says how it went: on the screen, and in a file next to the game. */
public final class Stopwatch {
    /** Seconds it runs. */
    public static final int SECONDS = 60;
    /** What was measured is added to this file in the folder of the game. */
    private static final String FILE = "dynasty-pace.txt";
    private static final int MOST = SECONDS * 1000;

    /**
     * How a measurement went.
     *
     * @param average pictures a second
     * @param low pictures a second in the slowest hundredth of all pictures
     * @param worst milliseconds the slowest picture took
     */
    record Result(double average, double low, double worst) {
        /** @param nanos how long each picture took */
        static Result of(long[] nanos) {
            long[] sorted = nanos.clone();
            Arrays.sort(sorted);
            int slow = Math.max(1, sorted.length / 100);
            double all = Arrays.stream(sorted).sum();
            double tail = Arrays.stream(sorted, sorted.length - slow, sorted.length).sum();
            return new Result(sorted.length / (all / 1e9), slow / (tail / 1e9), sorted[sorted.length - 1] / 1e6);
        }
    }

    private static long[] took = new long[0];
    private static int count;
    private static long begun;

    private Stopwatch() {
    }

    /** Starts to measure. */
    public static void start() {
        took = new long[MOST];
        count = 0;
        begun = System.nanoTime();
    }

    /** @return whether it is running */
    public static boolean isRunning() {
        return took.length > 0;
    }

    /** @return seconds that are left */
    public static int left() {
        return isRunning() ? (int) Math.max(0, SECONDS - (System.nanoTime() - begun) / 1_000_000_000L) : 0;
    }

    /** Whoever leaves the world has nothing left to measure. */
    static void stop() {
        took = new long[0];
    }

    /** @param nanos how long the last picture took */
    static void picture(Minecraft client, long nanos) {
        if (!isRunning()) {
            return;
        }
        if (count < took.length) {
            took[count++] = nanos;
        }
        if (left() == 0 || count == took.length) {
            long[] all = Arrays.copyOf(took, count);
            stop();
            tell(client, Result.of(all));
        }
    }

    private static void tell(Minecraft client, Result r) {
        String line = String.format(Locale.ROOT, "%.0f pictures a second on average, %.0f in the slowest hundredth, slowest picture %.0f ms", r.average, r.low, r.worst);
        Component words = Component.translatable("dynasty.pace.result", Math.round(r.average), Math.round(r.low), Math.round(r.worst));
        if (client.player != null) {
            client.player.sendSystemMessage(words);
        }
        Path file = FabricLoader.getInstance().getGameDir().resolve(FILE);
        String about = String.format(Locale.ROOT, "%s%n  %dx%d, %d chunks, shader pack %s, effects %d%%, detail %d%%, target %d, held back %d of %d, at %s%n", line, client.getWindow().getWidth(), client.getWindow().getHeight(),
                client.options.renderDistance().get(), ShaderPacks.inUse() ? "on" : "off", Pref.SPLENDOUR.get(), Pref.DETAIL.get(), Pref.PACE.get(), Pace.level(), Governor.MOST,
                client.player == null ? "?" : client.player.blockPosition().toShortString());
        try {
            Files.writeString(file, about, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            DynastyMod.LOG.warn("Could not write down how fast the pictures came", e);
        }
        DynastyMod.LOG.info("Pace: {}", about.strip());
    }
}
