package dev.dynasty.mod.holding;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Building;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.holding.Survey;
import dev.dynasty.strategy.sim.HoldingCommand;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Looks buildings over: soon after somebody touched one, and now and then for whatever nobody noticed. */
final class Inspector {
    /** Ticks after the last change before a building is looked at again. */
    static final int DEBOUNCE = 40;
    /** Ticks between two buildings on the round. */
    private static final int ROUND = 60;

    private static final Map<Builders.Key, Integer> DUE = new HashMap<>();
    private static final Map<Builders.Key, Map<String, Integer>> LACKING = new HashMap<>();
    private static int next;

    private Inspector() {
    }

    static void clear() {
        DUE.clear();
        LACKING.clear();
        next = 0;
    }

    /**
     * Somebody changed a block.
     *
     * @param c campaign
     * @param at where
     */
    static void touched(Campaign c, BlockPos at) {
        for (Estate e : c.sim().state().estates().values()) {
            for (Building b : e.buildings()) {
                Box x = b.box();
                // The ground just below may be the floor.
                if (x.has(at.getX(), at.getY(), at.getZ()) || x.has(at.getX(), at.getY() + 1, at.getZ())) {
                    DUE.put(new Builders.Key(e.settlement(), b.id()), c.server().getTickCount() + DEBOUNCE);
                }
            }
        }
    }

    static void tick(Campaign c, ServerLevel level, int now) {
        List<Builders.Key> due = DUE.entrySet().stream().filter(e -> e.getValue() <= now).map(Map.Entry::getKey).toList();
        due.forEach(k -> {
            DUE.remove(k);
            Estate e = c.sim().state().estates().get(k.at());
            if (e != null) {
                e.building(k.id()).ifPresent(b -> inspect(c, level, k, b));
            }
        });
        if (now % ROUND == 0) {
            List<Builders.Key> all = new ArrayList<>();
            c.sim().state().estates().values().forEach(e -> e.buildings().forEach(b -> all.add(new Builders.Key(e.settlement(), b.id()))));
            if (!all.isEmpty()) {
                Builders.Key k = all.get(next++ % all.size());
                inspect(c, level, k, c.sim().state().estates().get(k.at()).building(k.id()).orElseThrow());
            }
        }
    }

    private static void inspect(Campaign c, ServerLevel level, Builders.Key k, Building b) {
        if (b.state() == Building.State.RAISING || !Builders.isDone(c, k.at(), b) || !isHere(level, b.box())) {
            return;
        }
        Map<String, Integer> lacks = Survey.of(b.box(), Fittings.of(level)).missing(c.sim().stewardship().rules().building(b.function()).orElseThrow());
        LACKING.put(k, lacks);
        c.sim().apply(new HoldingCommand.Inspect(k.at(), k.id(), lacks.isEmpty()));
    }

    static boolean isHere(ServerLevel level, Box b) {
        return level.hasChunksAt(b.x0(), b.z0(), b.x1(), b.z1());
    }

    /**
     * @param k a building
     * @return what it lacked when it was last looked at
     */
    static Map<String, Integer> lacking(Builders.Key k) {
        return LACKING.getOrDefault(k, Map.of());
    }
}
