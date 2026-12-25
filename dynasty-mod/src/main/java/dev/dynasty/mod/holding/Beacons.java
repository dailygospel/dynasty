package dev.dynasty.mod.holding;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Building;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.magic.Arcana;
import dev.dynasty.strategy.magic.Ritual;
import dev.dynasty.strategy.realm.StateView;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Mage towers that burn for as long as a ritual is held in them, and glow for as long as it works. */
final class Beacons {
    /** Ticks between two flares; the light of one lasts until the next. */
    private static final int BEAT = 40;
    /** Blocks from which one sees it. */
    private static final double SEEN = 260;
    /** Where the light comes from in each tower. */
    private static final Map<Builders.Key, Vec3> LIGHTS = new HashMap<>();

    private Beacons() {
    }

    static void clear() {
        LIGHTS.clear();
    }

    static void tick(Campaign c, int now) {
        StateView s = c.sim().state();
        if (now % BEAT != 0 || s.rituals().isEmpty()) {
            return;
        }
        if (now % (30 * BEAT) == 0) {
            // Somebody may have moved the crystal.
            LIGHTS.clear();
        }
        for (Estate e : s.estates().values()) {
            KingdomId crown = s.kingdomOf(s.settlements().get(e.settlement()));
            // What is being held outshines what is only at work.
            Ritual r = s.rituals().stream().filter(o -> o.by().equals(crown)).reduce((a, b) -> s.day() < b.wakes() ? b : a).orElse(null);
            if (r == null) {
                continue;
            }
            for (Building b : e.buildings()) {
                if (b.stands() && b.function().equals(Arcana.TOWER) && Builders.isDone(c, e.settlement(), b) && Inspector.isHere(c.level(), b.box())) {
                    Vec3 at = LIGHTS.computeIfAbsent(new Builders.Key(e.settlement(), b.id()), k -> light(c.level(), b.box()));
                    boolean held = s.day() < r.wakes();
                    Magic.show(c.level(), new SpellFx(SpellFx.Kind.BEACON, "rite_" + r.rite(), -1, at, held ? 2 : 1), SEEN);
                    if (held && now % (2 * BEAT) == 0) {
                        Magic.sound(c.level(), at, DynastySounds.BEACON, 4);
                    }
                }
            }
        }
    }

    /** The highest crystal of a tower; its roof if somebody has taken that away. */
    private static Vec3 light(ServerLevel level, Box x) {
        for (int y = x.y1(); y >= x.y0(); y--) {
            for (BlockPos p : BlockPos.betweenClosed(x.x0(), y, x.z0(), x.x1(), y, x.z1())) {
                if (Fittings.kind(level.getBlockState(p)).equals("ley")) {
                    return Vec3.atCenterOf(p);
                }
            }
        }
        return new Vec3((x.x0() + x.x1() + 1) / 2.0, x.y1() + 1, (x.z0() + x.z1() + 1) / 2.0);
    }
}
