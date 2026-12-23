package dev.dynasty.mod;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

/**
 * Gives Velumbra the settings that DYNASTY is meant to be played with, the first time that it is found. Not every launcher
 * unpacks the settings of a modpack, and without them Velumbra starts at a quality that few graphics cards can keep up with.
 * Never touches settings that somebody has changed, and sets up each pack only once. Runs before Iris reads its files, and
 * lives with the common code because Fabric calls it on servers too.
 */
public final class ShaderSetup implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.getEnvironmentType() != EnvType.CLIENT || !loader.isModLoaded("iris")) {
            return;
        }
        try (InputStream in = ShaderSetup.class.getResourceAsStream("/dynasty/velumbra.properties")) {
            prepare(loader.getGameDir(), loader.getConfigDir(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            // The game plays without it, only slower or without shaders.
            LoggerFactory.getLogger("dynasty").warn("Could not set up the shader pack", e);
        }
    }

    /**
     * @param game the folder of the game
     * @param config the folder that mods keep their settings in
     * @param preset the settings for Velumbra
     */
    static void prepare(Path game, Path config, String preset) throws IOException {
        Path done = config.resolve("dynasty_shaders.txt");
        List<String> known = Files.exists(done) ? Files.readAllLines(done) : List.of();
        for (String pack : velumbra(game.resolve("shaderpacks"))) {
            if (known.contains(pack)) {
                continue;
            }
            Path settings = game.resolve("shaderpacks").resolve(pack + ".txt");
            if (untouched(settings)) {
                // Without its textures the materials would only cost time.
                boolean materials = !velumbra(game.resolve("resourcepacks")).isEmpty();
                Files.writeString(settings, preset + "MATERIAL_MODE=" + (materials ? 1 : 0) + "\n");
            }
            Files.createDirectories(config);
            Path iris = config.resolve("iris.properties");
            if (Files.notExists(iris)) {
                Files.writeString(iris, "enableShaders=true\nshaderPack=" + pack + "\nmaxShadowRenderDistance=32\n");
            }
            Files.writeString(done, pack + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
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
