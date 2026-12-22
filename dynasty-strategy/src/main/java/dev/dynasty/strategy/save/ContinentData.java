package dev.dynasty.strategy.save;

import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.ContinentMap;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.strategy.worldgen.Region;
import dev.dynasty.strategy.worldgen.River;
import dev.dynasty.strategy.worldgen.Road;
import dev.dynasty.strategy.worldgen.SettlementSite;
import java.util.Base64;
import java.util.List;

/**
 * Saved form of a {@link ContinentMap}. The map is stored rather than regenerated from the seed, so a later version of
 * the generator can never shift the ground under an existing campaign. Grids are horizontal deltas in Base64, which
 * the store's compression shrinks well.
 */
record ContinentData(CampaignSettings settings, String height, String water, String terrain, String region,
                     String temperature, String moisture, String ley, List<Region> regions, List<River> rivers,
                     List<SettlementSite> sites, List<Road> roads, List<PointOfInterest> pointsOfInterest) {
    static ContinentData of(ContinentMap m) {
        ContinentMap.Grids g = m.grids();
        return new ContinentData(m.settings(), pack(g.height()), pack(g.water()), pack(g.terrain()), pack(g.region()),
                pack(g.temperature()), pack(g.moisture()), pack(g.ley()), m.regions(), m.rivers(), m.sites(), m.roads(),
                m.pointsOfInterest());
    }

    ContinentMap toMap() {
        ContinentMap.Grids g = new ContinentMap.Grids(shorts(height), shorts(water), bytes(terrain), bytes(region),
                bytes(temperature), bytes(moisture), bytes(ley));
        return new ContinentMap(settings, g, regions, rivers, sites, roads, pointsOfInterest);
    }

    private static String pack(byte[] v) {
        byte[] out = new byte[v.length];
        byte prev = 0;
        for (int i = 0; i < v.length; i++) {
            out[i] = (byte) (v[i] - prev);
            prev = v[i];
        }
        return Base64.getEncoder().encodeToString(out);
    }

    /** High and low bytes in separate planes; the high plane is almost all zeroes after the delta. */
    private static String pack(short[] v) {
        byte[] out = new byte[v.length * 2];
        short prev = 0;
        for (int i = 0; i < v.length; i++) {
            int delta = v[i] - prev;
            out[i] = (byte) (delta >> 8);
            out[v.length + i] = (byte) delta;
            prev = v[i];
        }
        return Base64.getEncoder().encodeToString(out);
    }

    private static byte[] bytes(String s) {
        byte[] v = Base64.getDecoder().decode(s);
        for (int i = 1; i < v.length; i++) {
            v[i] = (byte) (v[i] + v[i - 1]);
        }
        return v;
    }

    private static short[] shorts(String s) {
        byte[] b = Base64.getDecoder().decode(s);
        short[] v = new short[b.length / 2];
        short prev = 0;
        for (int i = 0; i < v.length; i++) {
            prev = (short) (prev + (b[i] << 8 | b[v.length + i] & 0xff));
            v[i] = prev;
        }
        return v;
    }
}
