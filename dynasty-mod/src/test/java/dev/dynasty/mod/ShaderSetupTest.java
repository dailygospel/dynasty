package dev.dynasty.mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShaderSetupTest {
    private static final String PRESET = "GI_MODE=0\n";
    private static final String NIGHTS = "NIGHT_BRIGHTNESS=35.0\nMOON_INTENSITY=2.0\nMIN_LIGHT=1.0\n";

    @TempDir
    Path game;
    private Path settings;
    private Path iris;

    @BeforeEach
    void install() throws IOException {
        Files.createDirectories(game.resolve("shaderpacks"));
        Files.createDirectories(game.resolve("resourcepacks"));
        Files.createFile(game.resolve("shaderpacks/Velumbra-Shaders-v1.0.0.zip"));
        settings = game.resolve("shaderpacks/Velumbra-Shaders-v1.0.0.zip.txt");
        iris = game.resolve("config/iris.properties");
    }

    private void start() throws IOException {
        ShaderSetup.prepare(game, game.resolve("config"), PRESET, NIGHTS);
    }

    @Test
    void firstStartSwitchesVelumbraOnWithOurSettings() throws IOException {
        start();
        assertEquals("GI_MODE=0\nNIGHT_BRIGHTNESS=35.0\nMOON_INTENSITY=2.0\nMIN_LIGHT=1.0\nMATERIAL_MODE=0\n", Files.readString(settings));
        assertTrue(Files.readString(iris).contains("shaderPack=Velumbra-Shaders-v1.0.0.zip"));
    }

    @Test
    void materialsAreUsedWhenTheirTexturesAreThere() throws IOException {
        Files.createFile(game.resolve("resourcepacks/Velumbra-Materials-1.0.0.zip"));
        start();
        assertTrue(Files.readString(settings).contains("MATERIAL_MODE=1"));
    }

    @Test
    void packThatWasOnlySwitchedOnGetsOurSettings() throws IOException {
        Files.writeString(settings, "#Tue Dec 22 20:58:00 EST 2026\n");
        Files.createDirectories(iris.getParent());
        Files.writeString(iris, "enableShaders=false\n");
        start();
        assertTrue(Files.readString(settings).startsWith("GI_MODE=0"));
        assertEquals("enableShaders=false\n", Files.readString(iris));
    }

    @Test
    void changedSettingsStay() throws IOException {
        Files.writeString(settings, "GI_RAYS=4\n");
        start();
        assertEquals("GI_RAYS=4\n", Files.readString(settings));
    }

    @Test
    void choosingThePacksDefaultsLaterStays() throws IOException {
        start();
        Files.writeString(settings, "#nothing changed\n");
        start();
        assertEquals("#nothing changed\n", Files.readString(settings));
    }

    @Test
    void earlierInstallGetsLighterNightsOnceAndKeepsItsOwnSettings() throws IOException {
        Files.createDirectories(iris.getParent());
        Files.writeString(game.resolve("config/dynasty_shaders.txt"), "Velumbra-Shaders-v1.0.0.zip\n");
        Files.writeString(settings, "GI_RAYS=4\nMIN_LIGHT=0.25");
        start();
        assertEquals("GI_RAYS=4\nMIN_LIGHT=0.25\nNIGHT_BRIGHTNESS=35.0\nMOON_INTENSITY=2.0\n", Files.readString(settings));
        Files.writeString(settings, "GI_RAYS=4\n");
        start();
        assertEquals("GI_RAYS=4\n", Files.readString(settings));
    }

    @Test
    void brightNightsOfAnEarlierVersionAreDarkenedOnce() throws IOException {
        Files.createDirectories(iris.getParent());
        Files.writeString(game.resolve("config/dynasty_shaders.txt"), "Velumbra-Shaders-v1.0.0.zip\nVelumbra-Shaders-v1.0.0.zip nights\n");
        Files.writeString(settings, "GI_RAYS=4\nNIGHT_BRIGHTNESS=100.0\nMOON_INTENSITY=0.45\nMIN_LIGHT=2.0\n");
        start();
        assertEquals("GI_RAYS=4\nNIGHT_BRIGHTNESS=35.0\nMOON_INTENSITY=0.45\nMIN_LIGHT=1.0\n", Files.readString(settings));
        Files.writeString(settings, "NIGHT_BRIGHTNESS=100.0\n");
        start();
        assertEquals("NIGHT_BRIGHTNESS=100.0\n", Files.readString(settings));
    }

    @Test
    void nightsThatSomebodyHasChangedStay() throws IOException {
        Files.createDirectories(iris.getParent());
        Files.writeString(game.resolve("config/dynasty_shaders.txt"), "Velumbra-Shaders-v1.0.0.zip\nVelumbra-Shaders-v1.0.0.zip nights\n");
        Files.writeString(settings, "NIGHT_BRIGHTNESS=3.0\n");
        start();
        assertEquals("NIGHT_BRIGHTNESS=3.0\n", Files.readString(settings));
    }

    @Test
    void nothingHappensWithoutVelumbra() throws IOException {
        Files.delete(game.resolve("shaderpacks/Velumbra-Shaders-v1.0.0.zip"));
        Files.createFile(game.resolve("shaderpacks/Other.zip"));
        start();
        assertFalse(Files.exists(iris));
    }
}
