package dev.dynasty.mod.war;

import dev.dynasty.mod.entity.Baggage;
import dev.dynasty.mod.people.Footing;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Tents, fires and a standard for a host that stays somewhere. All of it goes with the host, down to the ashes. */
public final class Encampment {
    /** Blocks from the middle to the fires, and from the fires to the tents behind them. */
    private static final double RING = 11;
    private static final double TENTS = 6.4;
    /** Blocks before the middle at which the marshal receives whoever comes. */
    private static final double DOOR = 4.6;
    /** Fires that burn in any level, so that none outlives the game it was lit in. */
    private static final Set<BlockPos> LIT = new HashSet<>();

    private final ServerLevel level;
    private final List<Baggage> things = new ArrayList<>();
    private final List<BlockPos> fires = new ArrayList<>();
    private final List<Vec3> messes = new ArrayList<>();
    private final Vec3 door;

    /**
     * Puts it all up.
     *
     * @param level level
     * @param at middle: x, z, heading x, heading z
     * @param arms whose colours it wears, see {@link Heraldry}
     * @param fires how many fires to light
     */
    Encampment(ServerLevel level, double[] at, String arms, int fires) {
        this.level = level;
        double hx = at[2];
        double hz = at[3];
        float yaw = (float) Math.toDegrees(Math.atan2(-hx, hz));
        door = on(at[0] + hx * DOOR, at[1] + hz * DOOR);
        trample(door, 5.5);
        put(Baggage.Kind.PAVILION, arms, at[0], at[1], yaw, 2.6);
        // Beside the tent and not before it: the marshal and whoever comes to talk need the room.
        put(Baggage.Kind.STANDARD, arms, at[0] + hx - hz * 4.6, at[1] + hz + hx * 4.6, yaw, 0.4);
        put(Baggage.Kind.RACK, arms, at[0] + hx + hz * 4.8, at[1] + hz - hx * 4.8, yaw, 0.8);
        for (int i = 0; i < fires; i++) {
            // Nobody lights a fire right before the marshal's door.
            double a = Math.atan2(hz, hx) + Math.PI * 2 * (i + 0.5) / fires;
            double x = at[0] + Math.cos(a) * RING;
            double z = at[1] + Math.sin(a) * RING;
            Vec3 fire = on(x, z);
            messes.add(fire);
            trample(fire, 3.6);
            light(BlockPos.containing(fire), arms, i * 50);
            float in = (float) Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a)));
            put(Baggage.Kind.TENT, arms, x + Math.cos(a) * TENTS, z + Math.sin(a) * TENTS, in, 1.6);
            if (i % 2 == 1) {
                put(Baggage.Kind.RACK, arms, x + Math.cos(a + 0.9) * 5, z + Math.sin(a + 0.9) * 5, in + 20, 0.8);
            }
        }
    }

    /** A single fire with a tent beside it. */
    private Encampment(ServerLevel level, Vec3 fire, String arms) {
        this.level = level;
        door = fire;
        trample(fire, 3.6);
        light(BlockPos.containing(fire), arms, 0);
        // Wherever the ground is level enough; one of these places nearly always is.
        for (int i = 0, tents = 0; i < 8 && tents < 2; i++) {
            double a = i * Math.PI * 3 / 4 + 0.4;
            int before = things.size();
            put(Baggage.Kind.TENT, arms, fire.x + Math.cos(a) * TENTS, fire.z + Math.sin(a) * TENTS, (float) Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a))), 1.6);
            tents += things.size() - before;
        }
    }

    /**
     * Puts up what a handful of people carry with them.
     *
     * @param level level
     * @param fire where they light a fire
     * @param arms whose colours their tents wear
     * @return their camp
     */
    public static Encampment bivouac(ServerLevel level, Vec3 fire, String arms) {
        return new Encampment(level, fire, arms);
    }

    /** @return where the fire of a small camp burns, or the marshal stands in a large one */
    public Vec3 middle() {
        return door;
    }

    /** @return where the marshal stands */
    Vec3 door() {
        return door;
    }

    /** @return places around which everybody sits, one per fire */
    List<Vec3> messes() {
        return messes;
    }

    /** Everything goes. */
    public void strike() {
        things.forEach(Entity::discard);
        fires.forEach(f -> douse(level, f));
        LIT.removeAll(fires);
    }

    /** Puts out every fire there is, before the world is saved for the last time. */
    static void douse(ServerLevel level) {
        LIT.forEach(f -> douse(level, f));
        LIT.clear();
    }

    private static void douse(ServerLevel level, BlockPos at) {
        if (level.getBlockState(at).is(Blocks.CAMPFIRE)) {
            level.removeBlock(at, false);
        }
    }

    private Vec3 on(double x, double z) {
        return Vec3.atBottomCenterOf(Footing.ground(level, (int) Math.floor(x), (int) Math.floor(z)));
    }

    /** Something stands only where the ground is level and nothing grows through it. */
    private void put(Baggage.Kind kind, String arms, double x, double z, float yaw, double half) {
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        List<BlockPos> under = new ArrayList<>();
        int r = (int) Math.ceil(half);
        for (int i = -r; i <= r; i++) {
            for (int j = -r; j <= r; j++) {
                BlockPos g = Footing.ground(level, (int) Math.floor(x) + i, (int) Math.floor(z) + j);
                low = Math.min(low, g.getY());
                high = Math.max(high, g.getY());
                under.add(g);
            }
        }
        if (high - low > (kind == Baggage.Kind.PAVILION ? 1 : 0)) {
            return;
        }
        for (BlockPos g : under) {
            for (int y = 0; y < 3; y++) {
                if (!free(g.above(y))) {
                    return;
                }
            }
        }
        // Whoever pitches a tent treads the grass down.
        under.forEach(this::tread);
        things.add(Baggage.put(level, kind, arms, new Vec3(Math.floor(x) + 0.5, low, Math.floor(z) + 0.5), yaw));
    }

    /** Where a host sits and queues for soup, nothing stays standing for long. */
    private void trample(Vec3 middle, double r) {
        for (int i = (int) -r; i <= r; i++) {
            for (int j = (int) -r; j <= r; j++) {
                if (i * i + j * j <= r * r) {
                    tread(Footing.ground(level, (int) Math.floor(middle.x) + i, (int) Math.floor(middle.z) + j));
                }
            }
        }
    }

    private boolean free(BlockPos at) {
        BlockState s = level.getBlockState(at);
        return s.getCollisionShape(level, at).isEmpty() && s.getFluidState().isEmpty();
    }

    private void tread(BlockPos at) {
        BlockState s = level.getBlockState(at);
        if (!s.isAir() && s.canBeReplaced() && s.getFluidState().isEmpty()) {
            level.removeBlock(at, false);
        }
    }

    private void light(BlockPos at, String arms, float yaw) {
        if (!free(at) || !level.getBlockState(at).canBeReplaced() && !level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) {
            return;
        }
        level.setBlockAndUpdate(at, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        fires.add(at);
        LIT.add(at);
        things.add(Baggage.put(level, Baggage.Kind.POT, arms, Vec3.atBottomCenterOf(at), yaw));
    }
}
