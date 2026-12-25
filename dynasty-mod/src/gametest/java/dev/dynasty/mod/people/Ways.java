package dev.dynasty.mod.people;

import dev.dynasty.terrain.Trails;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec2;

/** Shows whoever takes pictures where people have worn the ground. */
public final class Ways {
    /** Steps of a way that are looked at together. */
    private static final int LONG = 12;

    private Ways() {
    }

    /**
     * @param kind who walks there
     * @param most how many places are wanted
     * @return for each a stretch of such a way in use that leads through open country: where it begins and where it goes on to; null while nobody knows yet
     */
    public static List<Vec2[]> open(Trails.Kind kind, int most) {
        WornGround w = WornGround.now();
        if (w == null || w.trails() == null) {
            return null;
        }
        List<Vec2[]> out = new ArrayList<>();
        for (int t = 0; t < w.trails().all().size() && out.size() < most; t++) {
            Trails.Trail way = w.trails().all().get(t);
            if (way.kind() != kind || w.use()[t] < 0.6) {
                continue;
            }
            for (int i = way.x().length / 3; i + LONG < way.x().length; i++) {
                boolean free = true;
                for (int j = i; j <= i + LONG; j++) {
                    int x = (int) Math.floor(way.x()[j]);
                    int z = (int) Math.floor(way.z()[j]);
                    free &= !way.road()[j] && w.wild(x >> 4, z >> 4).get((z & 15) << 4 | x & 15);
                }
                if (free) {
                    out.add(new Vec2[] {new Vec2((float) way.x()[i], (float) way.z()[i]), new Vec2((float) way.x()[i + LONG], (float) way.z()[i + LONG])});
                    break;
                }
            }
        }
        return out;
    }
}
