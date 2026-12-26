package dev.dynasty.mod.client.prefs;

import dev.dynasty.mod.DynastyMod;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Keeps what players have set, in {@code config/dynasty.properties}. Only what differs from the start is written down. */
public final class Prefs {
    /** What was set when the game was started, and since. Read when it is first asked for. */
    private static final class Kept {
        private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("dynasty.properties");
        private static final Map<Pref, Integer> SET = load(FILE);
    }

    private Prefs() {
    }

    static int get(Pref p) {
        return Kept.SET.getOrDefault(p, p.normal());
    }

    /**
     * Sets something and writes it down.
     *
     * @param p what
     * @param value one of its choices
     */
    public static void set(Pref p, int value) {
        if (!p.choices().contains(value)) {
            throw new IllegalArgumentException(p + " cannot be " + value);
        }
        if (value == p.normal()) {
            Kept.SET.remove(p);
        } else {
            Kept.SET.put(p, value);
        }
        try {
            save(Kept.FILE, Kept.SET);
        } catch (IOException e) {
            DynastyMod.LOG.warn("Could not write down the settings", e);
        }
    }

    /** What nobody can make sense of counts as never set. */
    static Map<Pref, Integer> load(Path file) {
        Map<Pref, Integer> out = new EnumMap<>(Pref.class);
        if (Files.notExists(file)) {
            return out;
        }
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            DynastyMod.LOG.warn("Could not read the settings", e);
            return out;
        }
        for (Pref pref : Pref.values()) {
            for (int choice : pref.choices()) {
                if (Integer.toString(choice).equals(p.getProperty(pref.key(), "").strip())) {
                    out.put(pref, choice);
                }
            }
        }
        return out;
    }

    static void save(Path file, Map<Pref, Integer> set) throws IOException {
        Properties p = new Properties();
        set.forEach((k, v) -> p.setProperty(k.key(), v.toString()));
        Files.createDirectories(file.toAbsolutePath().getParent());
        try (Writer out = Files.newBufferedWriter(file)) {
            p.store(out, "DYNASTY");
        }
    }
}
