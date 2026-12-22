package dev.dynasty.combat;

import dev.dynasty.combat.brain.Brain;
import dev.dynasty.combat.brain.Senses;
import dev.dynasty.combat.brain.Steps;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.joml.Vector3d;

/** A flat field on which fighters settle things without Minecraft. */
final class Duel {
    static final CombatContent CONTENT = CombatContent.loadBundled();

    interface Mind {
        Steps think(Side self, Side foe, double distance);
    }

    static final class Side {
        final Fighter fighter;
        final double size;
        final double speed;
        Mind mind;
        double health;
        double x;
        double z;
        double yaw;
        double vx;
        double vz;

        Side(Loadout loadout, double health, double speed, double size, double z) {
            fighter = new Fighter(CONTENT.rules(), loadout);
            this.health = health;
            this.speed = speed;
            this.size = size;
            this.z = z;
        }

        Swing.Stand stand() {
            return new Swing.Stand(x, 0, z, yaw, 0, size);
        }

        Box box() {
            return Box.standing(x, 0, z, 0.6 * size, 1.9 * size);
        }

        double angleTo(Side o) {
            double want = Math.toDegrees(Math.atan2(-(o.x - x), o.z - z));
            return Math.abs(Math.IEEEremainder(want - yaw, 360));
        }
    }

    final List<Side> foes = new ArrayList<>();
    final Side hero;

    final SplittableRandom random;
    int ticks;

    Duel(Loadout hero, Mind mind, List<String> roles, long seed) {
        random = new SplittableRandom(seed);
        this.hero = new Side(hero, 100, 0.2, 1, 0);
        this.hero.mind = mind;
        for (String id : roles) {
            Role r = CONTENT.roles().get(id);
            Side s = new Side(CONTENT.loadout(r), r.health(), r.speed() * 0.95, r.size(), 7);
            s.x = foes.size() * 2 - roles.size() + 1;
            Brain brain = new Brain(s.fighter, r.temper(), random.split());
            int index = foes.size();
            s.mind = (self, foe, d) -> brain.think(new Senses(d, foe.fighter, foe.angleTo(self), true, turn(index)));
            foes.add(s);
        }
    }

    /** One at a time, nearest first: the same courtesy the game's groups show. */
    private boolean turn(int index) {
        int best = -1;
        for (int i = 0; i < foes.size(); i++) {
            if (foes.get(i).health > 0 && (best < 0 || distance(foes.get(i)) < distance(foes.get(best)))) {
                best = i;
            }
        }
        return best == index;
    }

    private double distance(Side s) {
        return Math.hypot(s.x - hero.x, s.z - hero.z);
    }

    /** @return whether the hero won; null if nobody had within two minutes */
    Boolean fight() {
        while (ticks++ < 2400) {
            foes.removeIf(f -> f.health <= 0);
            if (hero.health <= 0) {
                return false;
            }
            if (foes.isEmpty()) {
                return true;
            }
            Side near = foes.stream().min(java.util.Comparator.comparingDouble(this::distance)).orElseThrow();
            step(hero, near);
            foes.forEach(f -> step(f, hero));
            foes.forEach(f -> cut(hero, f));
            foes.forEach(f -> cut(f, hero));
        }
        return null;
    }

    private void step(Side s, Side foe) {
        double dx = foe.x - s.x;
        double dz = foe.z - s.z;
        double d = Math.hypot(dx, dz);
        if (s.fighter.act() != Act.STAGGER && s.fighter.act() != Act.REEL) {
            double want = Math.toDegrees(Math.atan2(-dx, dz));
            double limit = s.fighter.isCutting() ? 4 : 24;
            s.yaw += Math.clamp(Math.IEEEremainder(want - s.yaw, 360), -limit, limit);
        }
        Steps w = s.mind.think(s, foe, d);
        s.fighter.tick();
        double fx = dx / d;
        double fz = dz / d;
        double forward = w.forward();
        double left = w.left();
        double n = Math.max(1, Math.hypot(forward, left));
        double v = s.speed * s.fighter.pace() * (w.run() ? 1.3 : 1) / n;
        for (FightEvent e : s.fighter.drainEvents()) {
            if (e instanceof FightEvent.Began(Act act) && act == Act.DODGE) {
                Direction to = s.fighter.dodging();
                s.vx = (fx * to.forward() + fz * to.left()) * Fighter.DODGE_DISTANCE / 7;
                s.vz = (fz * to.forward() - fx * to.left()) * Fighter.DODGE_DISTANCE / 7;
            } else if (e instanceof FightEvent.Swung(Move move) && d > 1.3) {
                s.vx += fx * move.lunge() * 0.4;
                s.vz += fz * move.lunge() * 0.4;
            }
        }
        s.x += (fx * forward + fz * left) * v + s.vx;
        s.z += (fz * forward - fx * left) * v + s.vz;
        double drag = s.fighter.act() == Act.DODGE && s.fighter.actTick() < 6 ? 1 : 0.55;
        s.vx *= drag;
        s.vz *= drag;
        double gap = Math.hypot(foe.x - s.x, foe.z - s.z);
        if (gap < 0.7) {
            s.x -= (foe.x - s.x) / Math.max(gap, 0.01) * (0.7 - gap);
            s.z -= (foe.z - s.z) / Math.max(gap, 0.01) * (0.7 - gap);
        }
    }

    private void cut(Side a, Side b) {
        if (!a.fighter.isCutting() || a.health <= 0) {
            return;
        }
        Swing.Blade[] last = new Swing.Blade[1];
        Vector3d[] hit = new Vector3d[1];
        Swing.path(a.fighter, a.stand(), blade -> {
            if (last[0] != null && hit[0] == null) {
                hit[0] = Swing.contact(last[0], blade, b.box(), a.fighter.loadout().weapon().girth());
            }
            last[0] = blade;
        });
        if (hit[0] != null && a.fighter.claim(b)) {
            Outcome o = b.fighter.receive(a.fighter.blow(b.angleTo(a)));
            b.health -= o.health();
            if (o.result() == Outcome.Result.PERFECT_BLOCK) {
                a.fighter.deflected();
            } else if (o.result() == Outcome.Result.BLOCKED) {
                a.fighter.rebuffed();
            }
        }
    }
}
