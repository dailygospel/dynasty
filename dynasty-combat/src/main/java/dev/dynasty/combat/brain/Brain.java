package dev.dynasty.combat.brain;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Direction;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Guard;
import dev.dynasty.combat.WeaponClass;
import java.util.random.RandomGenerator;

/**
 * Fights for a {@link Fighter}: keeps its distance, circles, waits for an opening, answers attacks it has had time to see,
 * and gets out of the way when out of breath. Somebody who swings without pause teaches it the rhythm and gets blocked for it.
 */
public final class Brain {
    /** Blocks from the middle of the body to a fist held out. */
    private static final double ARM = 0.6;
    /** Where those wait who may not attack yet. */
    private static final double WAITING = 4.2;
    private static final double BOW_NEAR = 7;
    private static final double BOW_FAR = 20;
    /** Degrees within which an arrow is meant for oneself, and how near an archer has to be for cutting them down to be the better answer. */
    private static final double AIMED = 14;
    private static final double SHELTER = 3.5;

    /** How much of a good day goes into the arms. */
    static final double EAGER = 0.6;

    private enum Answer { NONE, BLOCK, DODGE }

    private final Fighter self;
    private final Temper nature;
    private Temper temper;
    /** How long it takes its time between two blows; more on a bad day. */
    private double doubt = 1;
    private final RandomGenerator random;

    private double circle = 1;
    private int circleFor;
    private int patience;
    private int hold;
    private int combo;
    private int guardFor;
    private boolean sharp;
    private int nerve;
    private int steady;
    private double range = BOW_FAR;

    /** How predictable the enemy has become: grows with every blow that follows hard on another, fades in a pause. */
    private double rhythm;
    private boolean seen;
    private int seenFor;
    /** Whether it has seen the arrow that is pointed at it, and what it will do about it. */
    private boolean watched;
    private Answer arrow = Answer.NONE;
    private Answer answer = Answer.NONE;
    private int answerAt;

    /**
     * @param self fighter to steer
     * @param temper its character
     * @param random dice
     */
    public Brain(Fighter self, Temper temper, RandomGenerator random) {
        this.self = self;
        this.nature = temper;
        this.temper = temper;
        this.random = random;
    }

    /**
     * Archers in a battle shoot over the heads of others at a crowd, further than anybody would aim at one person.
     *
     * @param blocks how far away an enemy may be to be shot at
     */
    public void range(double blocks) {
        range = blocks;
    }

    /**
     * What sort of day it is: whoever expects to win strikes sooner and keeps their guard up, and whoever expects to lose
     * thinks about it for too long.
     *
     * @param spirit 1 on a day like any other
     */
    public void cheer(double spirit) {
        temper = nature.on(spirit);
        doubt = Math.pow(spirit, -EAGER);
    }

    /** Forgets the fight. */
    public void rest() {
        self.release();
        self.guard(false);
        seen = false;
        hold = 0;
        guardFor = 0;
        combo = 0;
    }

    /**
     * Thinks for one tick. Call before {@link Fighter#tick()}.
     *
     * @param s what the fighter sees
     * @return where to step
     */
    public Steps think(Senses s) {
        patience--;
        if (--circleFor <= 0) {
            circle = random.nextBoolean() ? 1 : -1;
            circleFor = 25 + random.nextInt(50);
        }
        if (hold > 0 && --hold == 0) {
            self.release();
        }
        if (self.loadout().weapon().type() == WeaponClass.BOW) {
            return shoot(s);
        }
        shelter(s);
        defend(s);
        self.guard(guardFor-- > 0, sharp);
        return duel(s);
    }

    private double reach(Fighter f) {
        return ARM + f.loadout().weapon().reach();
    }

    // ---- answering attacks

    /** An archer takes aim: a shield goes up, and whoever has none steps out of the way as the string sings. Not everybody pays attention. */
    private void shelter(Senses s) {
        Fighter foe = s.foe();
        boolean aimed = foe != null && s.foeFacing() < AIMED && s.distance() > SHELTER && (foe.act() == Act.DRAW || foe.act() == Act.LOOSE);
        if (!aimed) {
            arrow = Answer.NONE;
            watched = false;
            return;
        }
        boolean shield = self.loadout().guard().filter(Guard::stopsArrows).isPresent();
        if (!watched) {
            watched = true;
            arrow = random.nextDouble() >= (shield ? temper.defence() : 0.2 + 0.5 * temper.dodging()) ? Answer.NONE : shield ? Answer.BLOCK : Answer.DODGE;
            answerAt = temper.reaction() + random.nextInt(6);
        }
        double flight = s.distance() / 2.4;
        if (arrow == Answer.BLOCK && (foe.act() == Act.LOOSE || foe.actTick() > answerAt)) {
            guardFor = Math.max(guardFor, 3 + (int) flight);
        } else if (arrow == Answer.DODGE && foe.act() == Act.LOOSE && foe.actTick() >= flight - 3 && self.stamina() > 30) {
            self.dodge(circle > 0 ? Direction.LEFT : Direction.RIGHT);
            arrow = Answer.NONE;
        }
    }

    private void defend(Senses s) {
        Fighter foe = s.foe();
        boolean threat = foe != null && foe.isWindingUp() && s.distance() < reach(foe) + 1.6 && s.foeFacing() < 60;
        if (!threat) {
            seen = false;
            rhythm = Math.max(0, rhythm - 0.018);
            return;
        }
        if (!seen) {
            seen = true;
            rhythm = Math.min(1, rhythm + 0.45);
            seenFor = 0;
            answer = choose(foe);
            answerAt = temper.reaction() + random.nextInt(3);
        }
        seenFor++;
        // A light attack that turns into a heavy one is a new thing to think about.
        if (foe.move().heavy() && foe.actTick() == 1) {
            seenFor = 0;
            answer = choose(foe);
        }
        if (seenFor < answerAt || answer == Answer.NONE) {
            return;
        }
        int left = foe.move().activeStart() - foe.actTick();
        if (answer == Answer.DODGE) {
            if (left <= 2 && !foe.isHolding()) {
                self.dodge(random.nextInt(3) == 0 ? Direction.BACK : circle > 0 ? Direction.LEFT : Direction.RIGHT);
                answer = Answer.NONE;
            }
        } else {
            guardFor = Math.max(guardFor, foe.move().activeEnd() - foe.actTick() + 5 + random.nextInt(8));
        }
    }

    private Answer choose(Fighter foe) {
        if (random.nextDouble() >= temper.defence() + (1 - temper.defence()) * Math.max(0, rhythm - 0.25)) {
            return Answer.NONE;
        }
        boolean canDodge = !self.isExhausted() && self.stamina() > 30;
        boolean mustDodge = foe.move().heavy() && self.stamina() < 60 || self.loadout().guard().isEmpty();
        if (canDodge && (mustDodge || random.nextDouble() < temper.dodging())) {
            return Answer.DODGE;
        }
        sharp = random.nextDouble() < temper.timing() + 1.6 * Math.max(0, rhythm - 0.45) + 2 * Math.max(0, rhythm - 0.7);
        if (sharp) {
            // Waits for the last moment, which is what turns a blow.
            answerAt = Math.max(answerAt, foe.move().activeStart() - foe.actTick() - 1);
        }
        return Answer.BLOCK;
    }

    // ---- attacking

    private Steps duel(Senses s) {
        Fighter foe = s.foe();
        double reach = reach(self);
        boolean opening = foe != null && (foe.act() == Act.REEL || foe.act() == Act.STAGGER || foe.isExhausted()
                || foe.act() == Act.STRIKE && foe.actTick() >= foe.move().activeEnd());
        if (self.act() == Act.STRIKE) {
            return strike(s, opening);
        }
        if (self.isExhausted() || self.stamina() < 25 || nerve > 0) {
            nerve = self.stamina() > 70 ? 0 : 1;
            if (s.distance() < reach + 1 && self.act() == Act.READY && random.nextInt(12) == 0) {
                guardFor = 15;
            }
            return new Steps(s.distance() < 5 ? -0.8 : 0, circle * 0.6, false);
        }
        if (!s.turn()) {
            double off = s.distance() - WAITING;
            return new Steps(off > 0.8 ? 0.8 : off < -0.4 ? -0.8 : 0, circle * 0.7, off > 6);
        }
        if (s.distance() > reach + 0.35) {
            return new Steps(1, s.distance() < 5 ? circle * 0.35 : 0, s.distance() > 5 || opening);
        }
        boolean free = self.act() == Act.READY || self.act() == Act.GUARD && (guardFor < 3 || opening && rhythm > 0.4);
        if (s.clear() && free && (patience <= 0 || opening && (foe.isExhausted() || self.act() == Act.GUARD && rhythm > 0.4)) && (opening || random.nextDouble() < temper.aggression())) {
            attack(opening && foe.act() == Act.REEL ? 0.55 : temper.heavy());
            combo = 1 + random.nextInt(temper.combo());
        }
        // Stands off as far as its blade still bites, so that both can see what the other is doing.
        double off = s.distance() - reach;
        return new Steps(off > 0.2 ? 0.5 : off < -0.2 ? -0.7 : 0, circle * 0.6, false);
    }

    private Steps strike(Senses s, boolean opening) {
        if (self.actTick() == self.move().activeEnd() && combo > 1 && s.distance() < reach(self) + 0.5
                && self.stamina() > (opening ? 20 : 40)) {
            combo--;
            attack(0);
        } else if (self.actTick() == self.move().activeEnd() && combo <= 1) {
            patience = (int) (doubt * (10 + random.nextInt(22)));
        }
        return new Steps(s.distance() > reach(self) * 0.9 ? 1 : 0, 0, false);
    }

    private void attack(double heavy) {
        double d = random.nextDouble();
        Direction way = d < 0.3 ? Direction.FORWARD : d < 0.42 ? Direction.BACK : d < 0.7 ? Direction.LEFT : Direction.NONE;
        self.press(way);
        if (random.nextDouble() < heavy) {
            hold = Fighter.HOLD + 10 + random.nextInt(9);
        } else {
            hold = 2;
        }
    }

    // ---- shooting

    private Steps shoot(Senses s) {
        self.guard(false);
        boolean close = s.distance() < BOW_NEAR;
        if (self.act() == Act.DRAW) {
            // Lets go once the draw is full and the arm has settled.
            if (self.actTick() >= Fighter.FULL_DRAW + steady && s.clear() || close && self.actTick() > 15) {
                self.release();
            }
            return new Steps(close ? -0.6 : 0, circle * 0.3, false);
        }
        if (close && s.distance() < 3 && self.stamina() > 40 && random.nextInt(14) == 0) {
            self.dodge(Direction.BACK);
        } else if (self.act() == Act.READY && patience <= 0 && s.clear() && s.distance() < range + 4 && !self.isExhausted()) {
            self.press(Direction.NONE);
            steady = 2 + random.nextInt(10);
        } else if (self.act() == Act.LOOSE && patience <= 0) {
            patience = (int) (doubt * (14 + random.nextInt(26)));
        }
        // Walking backwards is slower than running forwards: whoever makes it to the archer has earned a few blows.
        return new Steps(close ? -0.75 : s.distance() > range || !s.clear() ? 0.9 : 0, circle * 0.4, false);
    }
}
