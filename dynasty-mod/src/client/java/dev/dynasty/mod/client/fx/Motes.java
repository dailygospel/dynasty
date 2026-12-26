package dev.dynasty.mod.client.fx;

import dev.dynasty.mod.client.fx.Glow.Cell;
import dev.dynasty.mod.client.fx.Glow.Film;
import dev.dynasty.mod.client.prefs.Pace;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** Everything that glows or drifts at the moment. */
public final class Motes {
    /** More than this is never in the air at once. */
    private static final int MOST = 2600;
    private static final List<Mote> ALL = new ArrayList<>();
    private static final Glow.Batch LIGHT = new Glow.Batch();
    private static final Glow.Batch MIST = new Glow.Batch();
    private static final Glow.Batch VAPOUR = new Glow.Batch();
    private static final Glow.Batch FIRE = new Glow.Batch();
    private static final RandomSource RANDOM = RandomSource.create();

    private Motes() {
    }

    /** @return dice for everything that is only seen */
    public static RandomSource random() {
        return RANDOM;
    }

    /**
     * How many specks to make: all of them, or fewer if the player asked for fewer particles or the machine cannot keep up.
     *
     * @param full number at full splendour
     * @return number to make
     */
    public static int share(double full) {
        double k = switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 1;
            case DECREASED -> 0.5;
            case MINIMAL -> 0.25;
        };
        double n = full * k * Pace.sparks();
        return (int) n + (RANDOM.nextDouble() < n - (int) n ? 1 : 0);
    }

    /**
     * Lights a speck.
     *
     * @param cell picture
     * @param at where
     * @return the speck, to be told what to do
     */
    public static Mote light(Cell cell, Vec3 at) {
        return add(new Mote(cell, null, false, at));
    }

    /**
     * Raises a puff.
     *
     * @param cell picture
     * @param at where
     * @return the puff
     */
    public static Mote mist(Cell cell, Vec3 at) {
        return add(new Mote(cell, null, true, at));
    }

    /**
     * Lights a fire.
     *
     * @param film how it burns
     * @param at where
     * @return the fire
     */
    public static Mote fire(Film film, Vec3 at) {
        return add(new Mote(null, film, false, at));
    }

    /**
     * Lets a cloud unfold.
     *
     * @param at where
     * @return the cloud
     */
    public static Mote cloud(Vec3 at) {
        return add(new Mote(null, Film.CLOUD, true, at));
    }

    /**
     * Lets a cloud of the kind that hangs over a battle unfold.
     *
     * @param at where
     * @return the cloud
     */
    static Mote haze(Vec3 at) {
        Mote m = cloud(at);
        m.haze = true;
        return m;
    }

    /** @return how many clouds hang over a battle */
    static int hazes() {
        int n = 0;
        for (Mote m : ALL) {
            n += m.haze ? 1 : 0;
        }
        return n;
    }

    private static Mote add(Mote m) {
        if (ALL.size() < MOST) {
            ALL.add(m);
        }
        return m;
    }

    /** @return how many there are */
    public static int count() {
        return ALL.size();
    }

    static void clear() {
        ALL.clear();
    }

    static void tick() {
        ALL.removeIf(m -> !m.tick(RANDOM));
    }

    static void submit(LevelSubmitContext context) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        var camera = context.levelState().cameraRenderState;
        Vec3 eye = camera.pos;
        Glow.look(level, eye);
        if (ALL.isEmpty()) {
            return;
        }
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float day = 1 - level.getSkyDarken() / 15F;
        for (Mote m : ALL) {
            m.draw(m.film == null ? m.mist ? MIST : LIGHT : m.mist ? VAPOUR : FIRE, eye, camera.orientation, partial, m.mist ? brightness(level, m.at(), day) : 1);
        }
        MIST.submit(Glow.MIST, context.poseStack(), context.submitNodeCollector());
        VAPOUR.submit(Glow.VAPOUR, context.poseStack(), context.submitNodeCollector());
        FIRE.submit(Glow.FIRE, context.poseStack(), context.submitNodeCollector());
        LIGHT.submit(Glow.LIGHT, context.poseStack(), context.submitNodeCollector());
    }

    private static float brightness(ClientLevel level, Vec3 at, float day) {
        BlockPos p = BlockPos.containing(at);
        float l = Math.max(level.getBrightness(LightLayer.BLOCK, p), level.getBrightness(LightLayer.SKY, p) * day) / 15F;
        return 0.16F + 0.84F * l;
    }
}
