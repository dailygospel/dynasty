package dev.dynasty.mod.client.fx;

import dev.dynasty.mod.client.fx.Glow.Cell;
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
    private static final RandomSource RANDOM = RandomSource.create();

    private Motes() {
    }

    /** @return dice for everything that is only seen */
    public static RandomSource random() {
        return RANDOM;
    }

    /**
     * How many specks to make: all of them, or fewer if the player asked for fewer particles.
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
        double n = full * k;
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
        return add(new Mote(cell, false, at));
    }

    /**
     * Raises a puff.
     *
     * @param cell picture
     * @param at where
     * @return the puff
     */
    public static Mote mist(Cell cell, Vec3 at) {
        return add(new Mote(cell, true, at));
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
        if (level == null || ALL.isEmpty()) {
            return;
        }
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var camera = context.levelState().cameraRenderState;
        Vec3 eye = camera.pos;
        float day = 1 - level.getSkyDarken() / 15F;
        for (Mote m : ALL) {
            m.draw(m.mist ? MIST : LIGHT, eye, camera.orientation, partial, m.mist ? brightness(level, m.at(), day) : 1);
        }
        MIST.submit(Glow.MIST, context.poseStack(), context.submitNodeCollector());
        LIGHT.submit(Glow.LIGHT, context.poseStack(), context.submitNodeCollector());
    }

    private static float brightness(ClientLevel level, Vec3 at, float day) {
        BlockPos p = BlockPos.containing(at);
        float l = Math.max(level.getBrightness(LightLayer.BLOCK, p), level.getBrightness(LightLayer.SKY, p) * day) / 15F;
        return 0.16F + 0.84F * l;
    }
}
