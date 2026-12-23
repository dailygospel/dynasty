package dev.dynasty.terrain;

/** What people have made of a column. Anything but {@link #WILD} keeps trees and boulders away. */
public enum Ground {
    /** Untouched. */
    WILD,
    /** Kept clear beside roads and houses, still grass. */
    VERGE,
    /** Worn earth path. */
    TRACK,
    /** Gravel and packed earth road. */
    ROAD,
    /** Paved highway or town street. */
    HIGHWAY,
    /** Paved square. */
    PLAZA,
    /** Bridge deck over water. */
    BRIDGE,
    /** Edge of a bridge deck, which carries the parapet. */
    PARAPET,
    /** Under a building. */
    BUILDING,
    /** Ploughed land. */
    FIELD,
    /** Hedge around ploughed land. */
    HEDGE,
    /** Water before a wall. */
    MOAT;

    private static final Ground[] ALL = values();

    static Ground of(int ordinal) {
        return ALL[ordinal];
    }

    /** @return whether people and carts are meant to travel on it */
    public boolean isRoad() {
        return this == TRACK || this == ROAD || this == HIGHWAY || this == PLAZA || this == BRIDGE;
    }
}
