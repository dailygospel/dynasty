package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Terrain;
import dev.dynasty.strategy.id.RegionId;
import dev.dynasty.strategy.id.SettlementId;
import java.util.List;
import java.util.Optional;

/**
 * The immutable physical truth of a campaign: terrain, rivers, regions, settlement sites, roads and places of
 * interest. Safe to read from any thread, so chunk generation can sample it directly.
 */
public final class ContinentMap {
    /** Height grid units per block. */
    public static final int HEIGHT_SCALE = 16;
    /** Region grid value for cells outside every region. */
    public static final int NO_REGION = 255;

    private static final Terrain[] TERRAINS = Terrain.values();

    private final CampaignSettings settings;
    private final MapGrid grid;
    private final Grids grids;
    private final List<Region> regions;
    private final List<River> rivers;
    private final List<SettlementSite> sites;
    private final List<Road> roads;
    private final List<PointOfInterest> pointsOfInterest;

    /**
     * Raw sample grids, row-major by z. For codecs only: a map takes ownership of the arrays it is given.
     *
     * @param height surface height, {@link #HEIGHT_SCALE} units per block
     * @param water water surface height in the same units, 0 where dry
     * @param terrain {@link Terrain} ordinals
     * @param region region ids or {@link #NO_REGION}
     * @param temperature 0 (frozen) to 255 (hot), unsigned
     * @param moisture 0 (dry) to 255 (wet), unsigned
     * @param ley ley intensity 0 to 255, unsigned
     */
    public record Grids(short[] height, short[] water, byte[] terrain, byte[] region, byte[] temperature,
                        byte[] moisture, byte[] ley) {
    }

    /**
     * @param settings settings that produced the map
     * @param grids sample grids
     * @param regions regions, position = id
     * @param rivers rivers
     * @param sites settlement sites, position = id
     * @param roads roads
     * @param pointsOfInterest other places
     */
    public ContinentMap(CampaignSettings settings, Grids grids, List<Region> regions, List<River> rivers,
                        List<SettlementSite> sites, List<Road> roads, List<PointOfInterest> pointsOfInterest) {
        this.settings = settings;
        this.grid = MapGrid.of(settings);
        this.grids = grids;
        int n = grid.count();
        if (grids.height.length != n || grids.water.length != n || grids.terrain.length != n || grids.region.length != n
                || grids.temperature.length != n || grids.moisture.length != n || grids.ley.length != n) {
            throw new IllegalArgumentException("Grid size does not match settings");
        }
        this.regions = List.copyOf(regions);
        this.rivers = List.copyOf(rivers);
        this.sites = List.copyOf(sites);
        this.roads = List.copyOf(roads);
        this.pointsOfInterest = List.copyOf(pointsOfInterest);
    }

    /** @return settings that produced this map */
    public CampaignSettings settings() {
        return settings;
    }

    /** @return grid geometry */
    public MapGrid grid() {
        return grid;
    }

    /** @return the backing grids; callers must not modify them */
    public Grids grids() {
        return grids;
    }

    /** @return regions, position = id */
    public List<Region> regions() {
        return regions;
    }

    /** @return rivers */
    public List<River> rivers() {
        return rivers;
    }

    /** @return settlement sites, position = id */
    public List<SettlementSite> sites() {
        return sites;
    }

    /**
     * @param id settlement id
     * @return its site
     */
    public SettlementSite site(SettlementId id) {
        return sites.get(id.value());
    }

    /** @return roads */
    public List<Road> roads() {
        return roads;
    }

    /** @return ruins, dungeons and other places */
    public List<PointOfInterest> pointsOfInterest() {
        return pointsOfInterest;
    }

    /**
     * Surface height, interpolated between samples.
     *
     * @param blockX block x
     * @param blockZ block z
     * @return height in blocks
     */
    public double heightAt(int blockX, int blockZ) {
        double fx = (blockX + 0.5 - MapGrid.CELL / 2.0) / MapGrid.CELL + grid.cells() / 2;
        double fz = (blockZ + 0.5 - MapGrid.CELL / 2.0) / MapGrid.CELL + grid.cells() / 2;
        int x = (int) Math.floor(fx);
        int z = (int) Math.floor(fz);
        double a = Noise.lerp(fx - x, height(x, z), height(x + 1, z));
        double b = Noise.lerp(fx - x, height(x, z + 1), height(x + 1, z + 1));
        return Noise.lerp(fz - z, a, b);
    }

    private double height(int cx, int cz) {
        int i = grid.index(Math.clamp(cx, 0, grid.cells() - 1), Math.clamp(cz, 0, grid.cells() - 1));
        return (double) grids.height[i] / HEIGHT_SCALE;
    }

    /**
     * @param blockX block x
     * @param blockZ block z
     * @return terrain there; ocean beyond the map
     */
    public Terrain terrainAt(int blockX, int blockZ) {
        return TERRAINS[grids.terrain[cellAt(blockX, blockZ)]];
    }

    /**
     * @param blockX block x
     * @param blockZ block z
     * @return the region there, or empty at sea and on outlying islands
     */
    public Optional<Region> regionAt(int blockX, int blockZ) {
        int r = grids.region[cellAt(blockX, blockZ)] & 0xff;
        return r == NO_REGION ? Optional.empty() : Optional.of(regions.get(r));
    }

    /**
     * @param id region id
     * @return the region
     */
    public Region region(RegionId id) {
        return regions.get(id.value());
    }

    /**
     * @param blockX block x
     * @param blockZ block z
     * @return ley intensity, 0..1
     */
    public double leyAt(int blockX, int blockZ) {
        return (grids.ley[cellAt(blockX, blockZ)] & 0xff) / 255.0;
    }

    private int cellAt(int blockX, int blockZ) {
        return grid.index(grid.toCell(blockX), grid.toCell(blockZ));
    }
}
