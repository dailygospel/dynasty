package dev.dynasty.mod.worldgen;

import dev.dynasty.strategy.worldgen.SettlementSite;
import dev.dynasty.terrain.LandModel;
import net.minecraft.world.level.ChunkPos;

/** Picks where a wanderer's story begins. */
final class StartingPlace {
    private StartingPlace() {
    }

    static ChunkPos find(LandModel land) {
        SettlementSite home = land.map().site(land.homeland().home());
        return new ChunkPos(home.x() >> 4, home.z() >> 4);
    }
}
