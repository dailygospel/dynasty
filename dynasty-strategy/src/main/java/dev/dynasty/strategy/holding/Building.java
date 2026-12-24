package dev.dynasty.strategy.holding;

/**
 * A building that somebody who plays had put up, or put up themselves.
 *
 * @param id number within its holding
 * @param function what it is for: a name in {@code holdings.json}
 * @param plan blueprint it follows; empty if it was built by hand
 * @param turns quarter turns of the blueprint, clockwise
 * @param box blocks it takes up
 * @param state whether it stands
 * @param begun strategic tick at which the work began
 * @param hours how long the work takes; 0 if it was built by hand
 * @param crew builders at work
 * @param laid blocks of the blueprint that have been laid in the world so far
 */
public record Building(int id, String function, String plan, int turns, Box box, State state, long begun, int hours, int crew, int laid) {
    /** How things stand with a building. */
    public enum State {
        /** Builders are at it. */
        RAISING,
        /** It does what it is for. */
        STANDING,
        /** Something it needs is gone. */
        BROKEN
    }

    /** @return whether it was built by hand */
    public boolean byHand() {
        return plan.isEmpty();
    }

    /** @return whether it does what it is for */
    public boolean stands() {
        return state == State.STANDING;
    }

    /**
     * @param tick strategic tick, with the part of the next one that has passed
     * @return share of the work that is done, from 0 to 1
     */
    public double progress(double tick) {
        return state != State.RAISING || hours <= 0 ? 1 : Math.clamp((tick - begun) / hours, 0.0, 1.0);
    }

    Building with(State next) {
        return new Building(id, function, plan, turns, box, next, begun, hours, crew, laid);
    }

    Building withLaid(int blocks) {
        return new Building(id, function, plan, turns, box, state, begun, hours, crew, blocks);
    }
}
