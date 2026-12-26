package dev.dynasty.mod;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

/**
 * Gives Velumbra the settings that DYNASTY is meant to be played with, the first time that it is found. Not every
 * launcher unpacks the settings of a modpack, and without them Velumbra starts at a quality that few graphics cards can
 * keep up with. Never touches settings that somebody has changed, and sets up each pack only once. Velumbra's own
 * nights are too dark to see a street in, so packs that were set up before DYNASTY knew better get the lighter nights
 * added, once too. The first of those were as bright as a rainy day; whoever still has them gets the ones of today. Runs before Iris reads its files, and lives with the common code because Fabric calls it on servers
 * too.
 */
public final class ShaderSetup implements PreLaunchEntrypoint {
    /** Follows the name of a pack that has got the lighter nights. */
    private static final String NIGHTS = " nights";
    /** Follows the name of a pack whose nights are neither black nor as bright as a rainy day. */
    private static final String MOONLIT = " moonlit";
    /** What DYNASTY itself once wrote into the settings and would not write any more. */
    private static final Set<String> OUTDATED = Set.of("NIGHT_BRIGHTNESS=100.0", "MIN_LIGHT=2.0");

    @Override
    public void onPreLaunch() {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.getEnvironmentType() != EnvType.CLIENT || !loader.isModLoaded("iris")) {
            return;
        }
        try {
            prepare(loader.getGameDir(), loader.getConfigDir(), read("/dynasty/velumbra.properties"), read("/dynasty/velumbra_night.properties"));
        } catch (IOException e) {
            // The game plays without it, only slower or without shaders.
            LoggerFactory.getLogger("dynasty").warn("Could not set up the shader pack", e);
        }
    }

    private static String read(String resource) throws IOException {
        try (InputStream in = ShaderSetup.class.getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * @param game the folder of the game
     * @param config the folder that mods keep their settings in
     * @param preset the settings for Velumbra
     * @param nights more of them, for lighter nights
     */
    static void prepare(Path game, Path config, String preset, String nights) throws IOException {
        Path done = config.resolve("dynasty_shaders.txt");
        List<String> known = Files.exists(done) ? Files.readAllLines(done) : List.of();
        for (String pack : velumbra(game.resolve("shaderpacks"))) {
            Path settings = game.resolve("shaderpacks").resolve(pack + ".txt");
            if (known.contains(pack)) {
                if (!known.contains(pack + NIGHTS)) {
                    lighten(settings, nights);
                    Files.writeString(done, pack + NIGHTS + "\n" + pack + MOONLIT + "\n", StandardOpenOption.APPEND);
                } else if (!known.contains(pack + MOONLIT)) {
                    darken(settings, nights);
                    Files.writeString(done, pack + MOONLIT + "\n", StandardOpenOption.APPEND);
                }
                continue;
            }
            if (untouched(settings)) {
                // Without its textures the materials would only cost time.
                boolean materials = !velumbra(game.resolve("resourcepacks")).isEmpty();
                Files.writeString(settings, preset + nights + "MATERIAL_MODE=" + (materials ? 1 : 0) + "\n");
            }
            Files.createDirectories(config);
            Path iris = config.resolve("iris.properties");
            if (Files.notExists(iris)) {
                Files.writeString(iris, "enableShaders=true\nshaderPack=" + pack + "\nmaxShadowRenderDistance=32\n");
            }
            Files.writeString(done, pack + "\n" + pack + NIGHTS + "\n" + pack + MOONLIT + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }

    /** Adds the settings for the night that nobody has chosen themselves. Iris does not write down what is left at its default. */
    private static void lighten(Path settings, String nights) throws IOException {
        String now = Files.exists(settings) ? Files.readString(settings, StandardCharsets.ISO_8859_1) : "";
        String missing = nights.lines().filter(n -> now.lines().noneMatch(l -> l.startsWith(n.substring(0, n.indexOf('=') + 1))))
                .map(n -> n + "\n").collect(Collectors.joining());
        String end = now.isEmpty() || now.endsWith("\n") ? "" : "\n";
        Files.writeString(settings, now + end + missing, StandardCharsets.ISO_8859_1);
    }

    /** Replaces what DYNASTY wrote there before. A value that somebody has moved since is theirs. */
    private static void darken(Path settings, String nights) throws IOException {
        if (Files.notExists(settings)) {
            return;
        }
        String now = Files.readAllLines(settings, StandardCharsets.ISO_8859_1).stream()
                .map(l -> OUTDATED.contains(l.strip()) ? nights.lines().filter(n -> n.startsWith(l.substring(0, l.indexOf('=') + 1))).findFirst().orElse(l) : l)
                .map(l -> l + "\n").collect(Collectors.joining());
        Files.writeString(settings, now, StandardCharsets.ISO_8859_1);
    }

    private static List<String> velumbra(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(f -> f.getFileName().toString())
                    .filter(n -> n.toLowerCase(Locale.ROOT).startsWith("velumbra") && !n.endsWith(".txt")).sorted().toList();
        }
    }

    /** Iris leaves a file without settings when a pack is only switched on. */
    private static boolean untouched(Path settings) throws IOException {
        if (Files.notExists(settings)) {
            return true;
        }
        try (Stream<String> lines = Files.lines(settings, StandardCharsets.ISO_8859_1)) {
            return lines.allMatch(l -> l.isBlank() || l.startsWith("#"));
        }
    }
}
