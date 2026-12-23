package dev.dynasty.terrain;

/**
 * A place inside a building where somebody can do something, in the building's own unturned coordinates.
 *
 * @param kind what it is for, e.g. {@code bed}, {@code seat}, {@code anvil}
 * @param x cell to be in
 * @param y layer of that cell
 * @param z cell to be in
 * @param side which way to look, clockwise from south
 * @param reachable whether one can walk there from the front door; lofts behind ladders are not
 */
public record Anchor(String kind, int x, int y, int z, int side, boolean reachable) {
}
