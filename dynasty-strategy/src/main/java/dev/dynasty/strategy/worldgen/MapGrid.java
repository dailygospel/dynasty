package dev.dynasty.strategy.worldgen;

/**
 * The strategic sample grid: one cell per {@value #CELL} blocks, centred on world origin, row-major by z.
 *
 * @param cells cells along one edge
 */
public record MapGrid(int cells) {
    /** Blocks per cell edge. */
    public static final int CELL = 16;
    static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
    static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};
    static final double DIAGONAL = 1.4142135623730951;

    static MapGrid of(CampaignSettings s) {
        return new MapGrid(s.size() / CELL);
    }

    /** @return total number of cells */
    public int count() {
        return cells * cells;
    }

    /**
     * @param cx cell x
     * @param cz cell z
     * @return array index
     */
    public int index(int cx, int cz) {
        return cz * cells + cx;
    }

    /**
     * @param cx cell x
     * @param cz cell z
     * @return whether the cell exists
     */
    public boolean contains(int cx, int cz) {
        return cx >= 0 && cz >= 0 && cx < cells && cz < cells;
    }

    /**
     * @param cell cell coordinate along either axis
     * @return block coordinate of the cell centre
     */
    public int toBlock(int cell) {
        return (cell - cells / 2) * CELL + CELL / 2;
    }

    /**
     * @param block block coordinate along either axis
     * @return cell coordinate, clamped to the grid
     */
    public int toCell(int block) {
        return Math.clamp(Math.floorDiv(block, CELL) + cells / 2, 0, cells - 1);
    }

    /** Index of the neighbour in direction {@code d} (0..7, odd = diagonal), or -1 off the grid. */
    int neighbour(int index, int d) {
        int x = index % cells + DX[d];
        int z = index / cells + DZ[d];
        return contains(x, z) ? index(x, z) : -1;
    }

    static double step(int d) {
        return (d & 1) == 0 ? 1 : DIAGONAL;
    }

    double distance(int a, int b) {
        double dx = a % cells - b % cells;
        double dz = a / cells - b / cells;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
