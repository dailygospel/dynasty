package dev.dynasty.mod.client.sound;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;

/** A long sound that is everywhere at once, swells in, and can be asked to leave. */
final class Track extends AbstractTickableSoundInstance {
    private final String name;
    private final float level;
    private int fade;
    private float gain;
    private float share = 1;
    private float lean = 1;
    private boolean leaving;
    private int age;

    Track(String name, SoundSource source, boolean loops, int fade, float level) {
        super(BuiltInRegistries.SOUND_EVENT.getValue(DynastyMod.id(name)), source, SoundInstance.createUnseededRandom());
        this.name = name;
        this.level = level;
        this.fade = Math.max(1, fade);
        looping = loops;
        delay = 0;
        relative = true;
        attenuation = Attenuation.NONE;
        volume = 0;
    }

    String name() {
        return name;
    }

    int age() {
        return age;
    }

    /** @param ticks how long the track takes to leave */
    void fade(int ticks) {
        fade = Math.max(1, ticks);
        leaving = true;
    }

    /** @param to share of its loudness that is let through from now on */
    void lean(float to) {
        lean = to;
    }

    @Override
    public void tick() {
        age++;
        gain = Math.clamp(gain + (leaving ? -1F : 1F) / fade, 0, 1);
        share += (lean - share) * 0.06F;
        volume = gain * gain * level * share;
        if (leaving && gain <= 0) {
            stop();
        }
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
