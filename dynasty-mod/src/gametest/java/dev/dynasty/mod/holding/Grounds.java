package dev.dynasty.mod.holding;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.BuildingType;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.terrain.SitePlan;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Finds plots and puts up plain houses, for whoever wants to see them registered. */
public final class Grounds {
    private Grounds() {
    }

    /** The first plot that will do, from the middle outwards. */
    static Optional<Plots.Verdict> plot(Campaign c, ServerLevel level, SitePlan plan, BuildingType t, String name, int turns) {
        Draft d = Draft.of(c.server(), name, turns, plan.look());
        int cx = plan.info().site().x();
        int cz = plan.info().site().z();
        int reach = plan.reach() + 16;
        for (int r = 0; r <= reach; r += 3) {
            for (int dx = -r; dx <= r; dx += 3) {
                for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 3 : Math.max(3, 2 * r)) {
                    int x = cx + dx;
                    int z = cz + dz;
                    if (Plots.owned(c, plan, t.id(), d, x, z)) {
                        for (int i = x - 16; i <= x + 40; i += 8) {
                            for (int j = z - 16; j <= z + 40; j += 8) {
                                level.getChunk(i >> 4, j >> 4);
                            }
                        }
                        Plots.Verdict v = Plots.look(c, level, plan, t.id(), d, x, z);
                        if (v.no().isEmpty()) {
                            return Optional.of(v);
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    /**
     * @param c campaign
     * @param at settlement
     * @param function kind of building
     * @param name blueprint
     * @param turns quarter turns of it
     * @return room for it, from the ground up; empty if there is none
     */
    public static Optional<Box> room(Campaign c, SettlementId at, String function, String name, int turns) {
        return plot(c, c.level(), c.plan(at), c.sim().stewardship().rules().building(function).orElseThrow(), name, turns).map(Plots.Verdict::box);
    }

    /**
     * Puts up an empty house of cobblestone.
     *
     * @param level level
     * @param b its floor, walls and roof
     */
    public static void hut(ServerLevel level, Box b) {
        for (int x = b.x0(); x <= b.x1(); x++) {
            for (int z = b.z0(); z <= b.z1(); z++) {
                for (int y = b.y0(); y <= b.y1(); y++) {
                    boolean wall = x == b.x0() || x == b.x1() || z == b.z0() || z == b.z1();
                    boolean shell = wall || y == b.y0() || y == b.y1();
                    level.setBlock(new BlockPos(x, y, z), shell ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
    }
}
