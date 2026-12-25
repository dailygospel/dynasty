package dev.dynasty.combat;

import java.util.Locale;
import java.util.Optional;

/** How well a piece of gear is made. The smith can better any piece, one grade at a time. */
public enum Grade {
    /** What lies in every shop. */
    PLAIN(1, 1, 0, 1),
    /** Good steel, properly hardened. */
    FINE(1.12, 0.94, 6, 0.92),
    /** Steel of the old Imperium in it. */
    SUPERB(1.25, 0.88, 12, 0.84),
    /** As good as hands can make it. */
    MASTERWORK(1.4, 0.82, 18, 0.76),
    /** With a splinter of the Crown of Ley in it. No smith can do this, and there is only ever one. */
    CROWNFORGED(1.6, 0.74, 26, 0.66);

    private final double harm;
    private final double through;
    private final double poise;
    private final double felt;

    Grade(double harm, double through, double poise, double felt) {
        this.harm = harm;
        this.through = through;
        this.poise = poise;
        this.felt = felt;
    }

    /**
     * @param number any number
     * @return the grade of that number, or the nearest there is
     */
    public static Grade of(int number) {
        return values()[Math.clamp(number, 0, values().length - 1)];
    }

    /** @return the grade above that a smith can reach; empty if there is none */
    public Optional<Grade> next() {
        return compareTo(MASTERWORK) >= 0 ? Optional.empty() : Optional.of(of(ordinal() + 1));
    }

    /**
     * @param w a plain weapon
     * @return the same weapon, made this well
     */
    public Weapon make(Weapon w) {
        return this == PLAIN ? w : new Weapon(w.id(), w.type(), w.damage().scaled(harm), w.haft(), w.reach(), w.girth(), w.guard(), w.moves(), w.couched());
    }

    /**
     * @param g a plain shield
     * @return the same shield, made this well
     */
    public Guard make(Guard g) {
        return this == PLAIN ? g : new Guard(g.arc(), 1 - (1 - g.stability()) * felt, g.leak(), g.stopsArrows());
    }

    /**
     * @param resistance share of some harm that a plain piece stops
     * @return share that a piece of this grade stops; what stops nothing goes on stopping nothing
     */
    double stops(double resistance) {
        return resistance <= 0 ? resistance : 1 - (1 - resistance) * through;
    }

    /** @return poise that a full set of this grade adds */
    double poise() {
        return poise;
    }

    /** @return name in the language file */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
