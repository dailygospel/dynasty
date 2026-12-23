package dev.dynasty.mod.gametest;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Films the game at the game's own speed: every tick gives {@link #PICTURES} pictures. A video must not be made of the harness's
 * screenshots, because the game runs on for two ticks while each of them is fetched from the graphics card. Every scene becomes a
 * file of its own, written by ffmpeg; what is heard goes into a list beside them. `tools/verify/reel.py` puts them together.
 */
final class Film {
    /** Pictures in a tick, and so 40 in a second. */
    static final int PICTURES = 2;
    private static final int WIDE = 1280;
    private static final int TALL = 720;
    private static final Path FOLDER = Path.of("screenshots");
    private final ClientGameTestContext context;
    private final AtomicInteger underway = new AtomicInteger();
    private final byte[] row = new byte[WIDE * TALL * 4];
    private volatile String scene = "";
    private volatile int tick;
    private Process ffmpeg;
    private OutputStream reel;
    private float yaw;
    private float pitch;

    Film(ClientGameTestContext context) {
        this.context = context;
        context.getInput().resizeWindow(WIDE, TALL);
        context.runOnClient(m -> m.getSoundManager().addListener((sound, event, range, loaded) -> hear(m, sound, range)));
    }

    /** From here on every {@link #tick} belongs to this scene. */
    void begin(String name) {
        try {
            Files.createDirectories(FOLDER);
            ffmpeg = new ProcessBuilder(List.of("ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", WIDE + "x" + TALL, "-r", "" + 20 * PICTURES,
                    "-i", "-", "-c:v", "libx264", "-preset", "ultrafast", "-crf", "12", "-pix_fmt", "yuv420p", FOLDER.resolve("reel-" + name + ".mkv").toString()))
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        reel = new BufferedOutputStream(ffmpeg.getOutputStream(), 1 << 20);
        context.runOnClient(m -> {
            yaw = m.player.getYRot();
            pitch = m.player.getXRot();
        });
        tick = 0;
        scene = name;
    }

    /** Takes the pictures of the last tick and lets the next one pass. */
    void tick() {
        context.runOnClient(m -> {
            float yawNow = m.player.getYRot();
            float pitchNow = m.player.getXRot();
            for (int k = 1; k <= PICTURES; k++) {
                float part = (float) k / PICTURES;
                // The game turns the eyes with the mouse, between ticks as well; here they turn once a tick.
                m.player.setYRot(Mth.rotLerp(part, yaw, yawNow));
                m.player.setXRot(Mth.lerp(part, pitch, pitchNow));
                shoot(m, new At(part));
            }
            m.player.setYRot(yawNow);
            m.player.setXRot(pitchNow);
            yaw = yawNow;
            pitch = pitchNow;
        });
        tick++;
        context.waitTick();
    }

    /** Ends the scene. */
    void cut() {
        scene = "";
        context.waitFor(m -> underway.get() == 0, 200);
        try {
            reel.close();
            if (ffmpeg.waitFor() != 0) {
                throw new IOException("ffmpeg failed");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private void shoot(Minecraft m, DeltaTracker at) {
        m.gameRenderer.update(at);
        m.gameRenderer.extract(at, true);
        m.gameRenderer.render();
        RenderSystem.getDevice().createCommandEncoder().submit();
        underway.incrementAndGet();
        Screenshot.takeScreenshot(m.gameRenderer.mainRenderTarget(), picture -> {
            try (NativeImage p = picture) {
                if (p.getWidth() != WIDE || p.getHeight() != TALL) {
                    throw new IllegalStateException("The window is " + p.getWidth() + "x" + p.getHeight());
                }
                ByteBuffer.wrap(row).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(p.getPixelsABGR());
                reel.write(row);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                underway.decrementAndGet();
            }
        });
    }

    /** Writes down what is heard: picture, file, loudness, how far to the right, pitch. */
    private void hear(Minecraft m, SoundInstance sound, float range) {
        if (scene.isEmpty() || m.player == null) {
            return;
        }
        Vec3 d = new Vec3(sound.getX(), sound.getY(), sound.getZ()).subtract(sound.isRelative() ? Vec3.ZERO : m.player.getEyePosition());
        boolean everywhere = sound.isRelative() || sound.getAttenuation() == SoundInstance.Attenuation.NONE;
        double gain = Math.min(1, sound.getVolume()) * (everywhere ? 1 : Math.max(0, 1 - d.length() / range));
        double turn = Math.toRadians(m.player.getYRot());
        double right = everywhere ? 0 : (-d.x * Math.cos(turn) - d.z * Math.sin(turn)) / Math.max(1, d.length());
        try {
            Files.writeString(FOLDER.resolve("reel-sounds.txt"), "%s-%d %s %.3f %.3f %.3f%n".formatted(scene, tick * PICTURES, sound.getSound().getPath(), gain, right,
                    Math.clamp(sound.getPitch(), 0.5F, 2F)), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A moment between two ticks. */
    private record At(float part) implements DeltaTracker {
        @Override
        public float getGameTimeDeltaTicks() {
            return 1F / PICTURES;
        }

        @Override
        public float getGameTimeDeltaPartialTick(boolean ignoreFrozenGame) {
            return part;
        }

        @Override
        public float getRealtimeDeltaTicks() {
            return 1F / PICTURES;
        }
    }
}
