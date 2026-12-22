package dev.dynasty.terrain;

import java.util.List;

/**
 * Everything built at one settlement: which template stands where, and what covers the ground between.
 *
 * @param info settlement
 * @param pieces buildings, walls and towers
 * @param reach half the edge of the covered square
 * @param cover {@link Ground} ordinals over the square, row-major by z
 */
public record SitePlan(SettlementInfo info, List<Piece> pieces, int reach, byte[] cover) {
    /**
     * One placed template.
     *
     * @param blueprint template
     * @param x lowest x once turned
     * @param z lowest z once turned
     * @param y ground plane it stands on
     * @param turns clockwise quarter turns
     */
    public record Piece(Blueprint blueprint, int x, int z, int y, int turns) {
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
    }

    /** Defensive copy; the cover grid is handed over, not copied. */
    public SitePlan {
        pieces = List.copyOf(pieces);
    }

    Ground coverAt(int bx, int bz) {
        int dx = bx - info.site().x() + reach;
        int dz = bz - info.site().z() + reach;
        int w = 2 * reach + 1;
        return dx < 0 || dz < 0 || dx >= w || dz >= w ? Ground.WILD : Ground.of(cover[dz * w + dx]);
    }
}
