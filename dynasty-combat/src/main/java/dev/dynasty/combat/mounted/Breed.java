package dev.dynasty.combat.mounted;

import java.util.SplittableRandom;

/**
 * What sets one horse apart from others of its kind, in per cent.
 *
 * @param speed faster at a full gallop
 * @param start quicker to get there
 * @param health harder to bring down
 * @param weight more force behind it
 */
public record Breed(int speed, int start, int health, int weight) {
    /** A horse like any other of its kind. */
    public static final Breed PLAIN = new Breed(0, 0, 0, 0);
    /** Most per cent of speed. It counts for less than the rest because a lance strikes with its square. */
    public static final int FLEET = 8;
    /** Most per cent of everything else. */
    public static final int FAR = 15;

    /** Checks that no horse leaves its kind behind. */
    public Breed {
        if (Math.abs(speed) > FLEET || Math.abs(start) > FAR || Math.abs(health) > FAR || Math.abs(weight) > FAR) {
            throw new IllegalArgumentException("No horse is bred like that: " + speed + ", " + start + ", " + health + ", " + weight);
        }
    }

    /**
     * @param random dice
     * @return a horse as they come: most are near the middle, few are far from it
     */
    public static Breed any(SplittableRandom random) {
        return new Breed(roll(random, FLEET), roll(random, FAR), roll(random, FAR), roll(random, FAR));
    }

    private static int roll(SplittableRandom random, int most) {
        return (random.nextInt(2 * most + 1) + random.nextInt(2 * most + 1)) / 2 - most;
    }

    /** @return the opposite: strong where this one is weak */
    public Breed opposite() {
        return new Breed(-speed, -start, -health, -weight);
    }

    /** @return per cent that it is worth more than others of its kind */
    public double worth() {
        return speed * 1.5 + (start + health + weight) * 0.5;
    }

    /**
     * @param kind kind of horse
     * @return this horse
     */
    public Steed of(Steed kind) {
        return equals(PLAIN) ? kind : new Steed(kind.id(), more(kind.health(), health), more(kind.speed(), speed), more(kind.acceleration(), start),
                more(kind.weight(), weight), kind.armour());
    }

    private static double more(double value, int percent) {
        return value * (100 + percent) / 100;
    }

    /** @return all of it in one number */
    public int packed() {
        return (speed & 0xFF) << 24 | (start & 0xFF) << 16 | (health & 0xFF) << 8 | weight & 0xFF;
    }

    /**
     * @param packed what {@link #packed()} said
     * @return the breed
     */
    public static Breed unpacked(int packed) {
        return new Breed((byte) (packed >> 24), (byte) (packed >> 16), (byte) (packed >> 8), (byte) packed);
    }
}
