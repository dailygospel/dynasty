package dev.dynasty.mod.vault;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the great ones under the ground throw at people besides their weapons. All of it shows where it will strike before it does. */
final class Perils {
    /** Ticks for which the floor glows before it bursts. */
    static final int WARNING = 26;
    private static final double PACE = 0.5;
    private static final double FAR = 15;

    private interface Peril {
        /** @return whether it goes on */
        boolean tick();
    }

    private final ServerLevel level;
    private final String hue;
    private final DamageType kind;
    private final List<Peril> all = new ArrayList<>();
    private final List<Peril> next = new ArrayList<>();

    /**
     * @param level level
     * @param hue whose colours it has, as the effects know them; empty for those of the drowned vault
     * @param kind what bursting ground does to people
     */
    Perils(ServerLevel level, String hue, DamageType kind) {
        this.level = level;
        this.hue = hue;
        this.kind = kind;
    }

    void tick() {
        all.addAll(next);
        next.clear();
        all.removeIf(p -> !p.tick());
    }

    void clear() {
        all.clear();
        next.clear();
    }

    /** @return whether anything is still under way */
    boolean isQuiet() {
        return all.isEmpty() && next.isEmpty();
    }

    /**
     * A ring of force runs outward along the floor. Whoever jumps in time, or dashes through, is not touched.
     *
     * @param by whose doing it is
     * @param force 1 for that of the warden of the first vault
     */
    void ring(HumanoidNpc by, double force) {
        next.add(new Ring(by.position(), by, force));
        Magic.show(level, new SpellFx(SpellFx.Kind.WAVE, hue, by.getId(), by.position(), (float) FAR));
        Magic.sound(level, by.position(), DynastySounds.WAVE, 1.6F);
    }

    /**
     * The floor glows, and a moment later something comes up through it.
     *
     * @param at where
     * @param by whose doing it is
     * @param wide radius
     * @param wait ticks until it begins to glow
     * @param harm damage
     * @param met whom others of the same volley have struck already; nobody is struck twice
     */
    void burst(Vec3 at, HumanoidNpc by, double wide, int wait, double harm, Set<LivingEntity> met) {
        next.add(new Burst(at, by, wide, wait, harm, met));
    }

    private final class Ring implements Peril {
        private final Vec3 from;
        private final HumanoidNpc by;
        private final double force;
        private final Set<LivingEntity> met = new HashSet<>();
        private double radius = 1.2;

        Ring(Vec3 from, HumanoidNpc by, double force) {
            this.from = from;
            this.by = by;
            this.force = force;
        }

        @Override
        public boolean tick() {
            radius += PACE;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(radius + 1, 2.5, radius + 1))) {
                double d = Math.hypot(e.getX() - from.x, e.getZ() - from.z);
                if (Math.abs(d - radius) < 0.75 && Math.abs(e.getY() - from.y) < 0.55 && by.isEnemy(e) && e.isAlive() && met.add(e)) {
                    Combat.strike(e, new Blow(new Damage(Map.of(DamageType.BLUNT, 14.0 * force, DamageType.ARCANE, 12.0 * force)), 30, 60, true, false, 180), by, by,
                            e.position().add(0, 0.8, 0));
                }
            }
            return radius < FAR;
        }
    }

    private final class Burst implements Peril {
        private final Vec3 at;
        private final HumanoidNpc by;
        private final double wide;
        private final double harm;
        private final Set<LivingEntity> met;
        private int age;

        Burst(Vec3 at, HumanoidNpc by, double wide, int wait, double harm, Set<LivingEntity> met) {
            this.at = at;
            this.by = by;
            this.wide = wide;
            this.age = -wait;
            this.harm = harm;
            this.met = met;
        }

        @Override
        public boolean tick() {
            if (age == 0) {
                Magic.show(level, new SpellFx(SpellFx.Kind.OMEN, hue, -1, at, (float) wide));
            }
            if (++age < WARNING) {
                return true;
            }
            Magic.show(level, new SpellFx(SpellFx.Kind.ERUPT, hue, -1, at, (float) wide));
            Magic.sound(level, at, DynastySounds.RUNE_BURST, 1.2F);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(wide, 2, wide))) {
                if (Math.hypot(e.getX() - at.x, e.getZ() - at.z) < wide && by.isEnemy(e) && e.isAlive() && met.add(e)) {
                    Combat.strike(e, new Blow(new Damage(Map.of(kind, harm)), 25, 60, true, false, 180), by, by, e.position().add(0, 0.8, 0));
                }
            }
            return false;
        }
    }
}
