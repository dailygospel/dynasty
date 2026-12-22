package dev.dynasty.strategy.worldgen;

import dev.dynasty.content.Terrain;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.id.RegionId;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * A region of the continent.
 *
 * @param id region id; also the value stored in the region grid
 * @param name display name
 * @param x block x of the centre
 * @param z block z of the centre
 * @param cells area in grid cells
 * @param terrain dominant terrain
 * @param coastal whether it touches the sea
 * @param leyIntensity mean ley intensity, 0..100
 * @param resources its three most valuable products, best first
 * @param neighbours adjacent regions
 */
public record Region(RegionId id, String name, int x, int z, int cells, Terrain terrain, boolean coastal,
                     int leyIntensity, List<DynastyId> resources, Set<RegionId> neighbours) {
    /** Defensive copies with stable order. */
    public Region {
        resources = List.copyOf(resources);
        neighbours = java.util.Collections.unmodifiableSet(new TreeSet<>(neighbours));
    }
}
