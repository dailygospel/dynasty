package dev.dynasty.mod.worldgen;

import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.LandModel;
import dev.dynasty.terrain.SettlementInfo;
import dev.dynasty.terrain.SitePlan;
import java.util.Comparator;
import net.minecraft.world.level.ChunkPos;

/** Picks where a wanderer's story begins. */
final class StartingPlace {
    private StartingPlace() {
    }

    static ChunkPos find(LandModel land) {
        SettlementInfo home = land.plans().stream().map(SitePlan::info).filter(s -> !s.ruined())
                .min(Comparator.comparingDouble((SettlementInfo s) -> rank(land, s)).thenComparing(s -> s.site().id()))
                .orElseThrow();
        return new ChunkPos(home.site().x() >> 4, home.site().z() >> 4);
    }

    /** Villages first, gentle country first, then the shortest way from the middle. */
    private static double rank(LandModel land, SettlementInfo s) {
        double d = Math.hypot(s.site().x(), s.site().z()) / land.map().settings().size();
        double country = switch (land.terrainAt(s.site().x(), s.site().z())) {
            case HEARTLAND -> 0;
            case TEMPERATE_FOREST, COAST, STEPPE -> 1;
            default -> 2;
        };
        return d + country + (s.site().type() == SettlementType.VILLAGE ? 0 : 5);
    }
}
