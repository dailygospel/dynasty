package dev.dynasty.mod.gametest;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/**
 * Finds out what pictures and ticks cost. Looks every other millisecond at what the thread that draws and the thread of the
 * server are doing, and writes the stacks to {@code pace-<name>.txt} and {@code pace-<name>-server.txt} for
 * {@code tools/verify/pace.py}.
 */
final class Stacks {
    private static final List<Long> PICTURES = new CopyOnWriteArrayList<>();
    private static final List<Long> TICKS = new CopyOnWriteArrayList<>();
    private static boolean listening;
    private static volatile boolean on;
    private static long begun;

    private Stacks() {
    }

    private static void listen() {
        if (listening) {
            return;
        }
        listening = true;
        LevelRenderEvents.END_MAIN.register(c -> {
            if (on) {
                PICTURES.add(System.nanoTime());
            }
        });
        ServerTickEvents.START_SERVER_TICK.register(s -> begun = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (on) {
                TICKS.add(System.nanoTime() - begun);
            }
        });
    }

    /**
     * Lets some time pass and writes down where it went.
     *
     * @param name name of the scene
     * @param ticks how long
     */
    static void sample(ClientGameTestContext context, String name, int ticks) {
        listen();
        Thread draws = context.computeOnClient(m -> Thread.currentThread());
        Thread serves = context.computeOnClient(m -> m.getSingleplayerServer().getRunningThread());
        Map<String, Integer> drawing = new TreeMap<>();
        Map<String, Integer> serving = new TreeMap<>();
        AtomicBoolean watching = new AtomicBoolean(true);
        Thread watch = Thread.ofPlatform().daemon().start(() -> {
            while (watching.get()) {
                look(draws, drawing);
                look(serves, serving);
                LockSupport.parkNanos(1_000_000);
            }
        });
        PICTURES.clear();
        TICKS.clear();
        long from = System.nanoTime();
        on = true;
        context.waitTicks(ticks);
        on = false;
        double all = (System.nanoTime() - from) / 1e6;
        watching.set(false);
        try {
            watch.join();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        double ms = all / Math.max(1, PICTURES.size());
        List<Long> gaps = java.util.stream.IntStream.range(1, PICTURES.size()).mapToObj(i -> PICTURES.get(i) - PICTURES.get(i - 1)).sorted().toList();
        List<Long> served = TICKS.stream().sorted().toList();
        double tick = served.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
        System.out.printf("[tour] %s: %d pictures, %.1f ms each, 99 of 100 within %.1f, longest %.1f; ticks of the server %.1f ms, longest %.1f%n", name, PICTURES.size(), ms,
                share(gaps, 0.99), share(gaps, 1), tick, share(served, 1));
        write(name, ms, drawing);
        write(name + "-server", tick, serving);
    }

    private static double share(List<Long> sorted, double share) {
        return sorted.isEmpty() ? 0 : sorted.get((int) Math.min(sorted.size() - 1, sorted.size() * share)) / 1e6;
    }

    private static void look(Thread at, Map<String, Integer> where) {
        StringJoiner stack = new StringJoiner(";");
        for (StackTraceElement e : at.getStackTrace()) {
            stack.add(e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName());
        }
        where.merge(stack.toString(), 1, Integer::sum);
    }

    private static void write(String name, double ms, Map<String, Integer> where) {
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of("pace-" + name + ".txt")))) {
            out.println(ms);
            where.forEach((k, n) -> out.println(n + " " + k));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
