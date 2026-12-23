package dev.dynasty.mod.client.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import org.joml.Vector2f;

/** The wind that everything made of cloth agrees on: it turns within minutes, comes in gusts, and is stronger in the rain. */
final class Breeze {
    private Breeze() {
    }

    /**
     * @param level where
     * @param partial share of the tick that has passed
     * @return blocks per tick along X and Z
     */
    static Vector2f at(ClientLevel level, float partial) {
        // A day is long enough for floats to lose the small steps between two frames.
        float t = Math.floorMod(level.getGameTime(), 1 << 19) + partial;
        float way = 0.7F + 0.8F * Mth.sin(t / 3100) + 0.25F * Mth.sin(t / 410);
        float force = 0.105F + 0.03F * Mth.sin(t / 73) + 0.022F * Mth.sin(t / 31 + 2) + 0.09F * level.getRainLevel(partial);
        return new Vector2f(Mth.cos(way) * force, Mth.sin(way) * force);
    }
}
