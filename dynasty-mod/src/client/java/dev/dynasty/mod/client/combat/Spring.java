package dev.dynasty.mod.client.combat;

import net.minecraft.util.Mth;

/** Something that gives way to a push, swings back a little too far, and comes to rest. */
final class Spring {
    private final float stiffness;
    private final float damping;
    private float at;
    private float before;
    private float speed;

    /**
     * @param stiffness how hard it pulls back, below 1
     * @param damping share of its speed it loses every tick
     */
    Spring(float stiffness, float damping) {
        this.stiffness = stiffness;
        this.damping = damping;
    }

    void push(float force) {
        speed += force;
    }

    void tick() {
        before = at;
        speed = speed * (1 - damping) - at * stiffness;
        at += speed;
        if (Math.abs(at) + Math.abs(speed) < 1e-4F) {
            at = 0;
            speed = 0;
        }
    }

    float at(float partial) {
        return Mth.lerp(partial, before, at);
    }
}
