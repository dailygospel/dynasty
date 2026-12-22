package dev.dynasty.mod.client.combat;

import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.net.FighterState;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/** Everybody within sight who fights by DYNASTY's rules. */
public final class Onlookers {
    private static final Map<Entity, Onlooker> SEEN = new ConcurrentHashMap<>();

    private Onlookers() {
    }

    /**
     * @param entity anybody
     * @return what is seen of them; null if they do not fight by DYNASTY's rules
     */
    public static @Nullable Onlooker of(Entity entity) {
        return Combat.fights(entity) ? SEEN.computeIfAbsent(entity, e -> new Onlooker((LivingEntity) e)) : null;
    }

    /** @return everybody currently followed */
    public static Iterable<Onlooker> all() {
        return SEEN.values();
    }

    static void hear(Minecraft client, FighterState s) {
        if (client.level == null || client.player == null) {
            return;
        }
        if (client.level.getEntity(s.entity()) == client.player) {
            OwnFight.correct(client.player, s);
        } else if (of(client.level.getEntity(s.entity())) instanceof Onlooker o) {
            o.hear(s);
        }
    }

    static void tick(Minecraft client) {
        SEEN.keySet().removeIf(e -> e.isRemoved() || e.level() != client.level);
        if (client.level == null || client.isPaused()) {
            return;
        }
        SEEN.values().forEach(o -> o.tick(o.body() == client.player));
    }
}
