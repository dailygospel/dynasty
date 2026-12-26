package dev.dynasty.terrain;

import java.util.List;
import java.util.Optional;

/**
 * Everything built at one settlement: which template stands where, and what covers the ground between.
 *
 * @param info settlement
 * @param look what its walls and streets are made of
 * @param pieces buildings, walls and towers
 * @param reach half the edge of the covered square
 * @param cover {@link Ground} ordinals over the square, row-major by z
 * @param lots level ground inside the walls on which nothing stands, for a lord to build on; empty before the fifth edition
 * @param below gaol or undercroft and the ways down to it, in the order in which they are built; never in the way of anything above
 * @param misplaced lamps that earlier versions of the game put in the way of people, and that are to be taken down where they stand
 */
public record SitePlan(SettlementInfo info, Look look, List<Piece> pieces, int reach, byte[] cover, List<Lot> lots, List<Piece> below, List<Piece> misplaced) {
    /**
     * A building plot.
     *
     * @param x lowest x
     * @param z lowest z
     * @param sizeX size along x
     * @param sizeZ size along z
     */
    public record Lot(int x, int z, int sizeX, int sizeZ) {
        /**
         * @param bx block x
         * @param bz block z
         * @return whether the column belongs to it
         */
        public boolean holds(int bx, int bz) {
            return bx >= x && bx < x + sizeX && bz >= z && bz < z + sizeZ;
        }
    }

    /**
     * One placed template.
     *
     * @param blueprint template
     * @param x lowest x once turned
     * @param z lowest z once turned
     * @param y ground plane it stands on
     * @param turns clockwise quarter turns
     * @param look what it is made of
     */
    public record Piece(Blueprint blueprint, int x, int z, int y, int turns, Look look) {
        /** @return highest x */
        public int maxX() {
            return x + blueprint.sizeX(turns) - 1;
        }

        /** @return highest z */
        public int maxZ() {
            return z + blueprint.sizeZ(turns) - 1;
        }

        /** @return x of the step in front of the door */
        public int doorX() {
            return x + blueprint.turnedX(blueprint.door(), blueprint.depth(), turns);
        }

        /** @return z of the step in front of the door */
        public int doorZ() {
            return z + blueprint.turnedZ(blueprint.door(), blueprint.depth(), turns);
        }

        /**
         * @param a one of the blueprint's anchors
         * @return where it is in the world
         */
        public Spot spot(Anchor a) {
            return new Spot(x + blueprint.turnedX(a.x(), a.z(), turns), y - blueprint.sink() + a.y(),
                    z + blueprint.turnedZ(a.x(), a.z(), turns), a.side() + turns & 3);
        }
    }

    /** Defensive copy; the cover grid is handed over, not copied. */
    public SitePlan {
        pieces = List.copyOf(pieces);
        lots = List.copyOf(lots);
        below = List.copyOf(below);
        misplaced = List.copyOf(misplaced);
    }

    /** The same place with something under it. */
    SitePlan over(List<Piece> under) {
        return new SitePlan(info, look, pieces, reach, cover, lots, under, misplaced);
    }

    /**
     * @param function what a room is for, e.g. {@code gaol}
     * @return the one below the ground that is for it, if there is any
     */
    public Optional<Piece> below(String function) {
        return below.stream().filter(p -> p.blueprint().function().equals(function)).findFirst();
    }

    /** Ordinal of the {@link LandChunk.Paving} of its streets. */
    byte paving() {
        return (byte) LandChunk.Paving.valueOf(look.stone().toUpperCase(java.util.Locale.ROOT)).ordinal();
    }

    /** Whether something from below comes up at a column or right beside it, so that no tree may grow there. */
    boolean surfaces(int bx, int bz) {
        for (Piece p : below) {
            if (p.y() - p.blueprint().sink() + p.blueprint().height() > info.site().groundY() && bx >= p.x() - 2 && bx <= p.maxX() + 2 && bz >= p.z() - 2 && bz <= p.maxZ() + 2
                    || p.blueprint().id().endsWith("drain_mouth") && bx >= p.x() - 1 && bx <= p.maxX() + 1 && bz >= p.z() - 1 && bz <= p.maxZ() + 1) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param bx block x
     * @param bz block z
     * @return what covers the ground there; {@link Ground#WILD} outside the plan
     */
    public Ground coverAt(int bx, int bz) {
        int dx = bx - info.site().x() + reach;
        int dz = bz - info.site().z() + reach;
        int w = 2 * reach + 1;
        return dx < 0 || dz < 0 || dx >= w || dz >= w ? Ground.WILD : Ground.of(cover[dz * w + dx]);
    }
}
