package dev.dynasty.combat.mounted;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Weapon;
import java.util.Map;

/** What speed does to whoever is in its way. */
public final class Impact {
    /** Degrees to either side of the horse's head within which a couched lance finds its mark. */
    public static final double AIM = 24;
    /** Blocks from the rider to the point of a couched lance. */
    public static final double LANCE = 3.1;

    /** How much more a blow hurts a horse, which cannot parry and does not know what is happening. */
    public static final double HORSEFLESH = 2.2;
    /** Share of its speed a horse keeps when it is hit. */
    public static final double CHECKED = 0.72;

    /** Ticks before the same horse can ride the same person down again. */
    public static final int AGAIN = 60;

    private Impact() {
    }

    /**
     * A couched lance strikes home with the weight of the horse behind it.
     *
     * @param lance weapon
     * @param steed horse
     * @param closing blocks per tick at which rider and victim approach each other
     * @param angle degrees between where the victim faces and where the strike comes from
     * @return the blow; it grows with the square of the speed
     */
    public static Blow lance(Weapon lance, Steed steed, double closing, double angle) {
        double v = Math.min(1.5, Math.max(0, closing) / 0.45);
        double force = 0.4 + 2.3 * v * v * Math.sqrt(steed.weight());
        return new Blow(lance.damage().scaled(force), 40 + 90 * v, 60 + 110 * v, true, false, angle);
    }

    /**
     * A blade carried along by a horse bites deeper.
     *
     * @param blow the strike as it would be on foot
     * @param closing blocks per tick at which rider and victim approach each other
     * @return the strike from the saddle
     */
    public static Blow carried(Blow blow, double closing) {
        double more = 1 + 0.6 * Math.clamp(closing / 0.5, 0, 1.4);
        return new Blow(blow.damage().scaled(more), blow.poiseDamage() * more, blow.guardDamage() * more, blow.heavy() || closing > 0.3, blow.missile(), blow.angle());
    }

    /**
     * Somebody is ridden down.
     *
     * @param steed horse
     * @param speed its speed, blocks per tick
     * @param angle degrees between where the victim faces and where the horse comes from
     * @return the blow; none to speak of below a trot
     */
    public static Blow trample(Steed steed, double speed, double angle) {
        double v = Math.max(0, speed) / 0.5;
        double force = v * v * steed.weight();
        return new Blow(new Damage(Map.of(DamageType.BLUNT, 24 * force)), 85 * v * steed.weight(), 75 * v * steed.weight(), true, false, angle);
    }

    /**
     * @param steed horse
     * @param braced whether whoever it hit stood behind a raised shield, shoulder to shoulder
     * @return share of its speed a horse keeps after running into somebody
     */
    public static double kept(Steed steed, boolean braced) {
        return braced ? 0.2 + 0.2 * (steed.weight() - 1) : 0.52 + 0.3 * (steed.weight() - 1);
    }
}
