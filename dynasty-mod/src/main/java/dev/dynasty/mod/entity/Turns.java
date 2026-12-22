package dev.dynasty.mod.entity;

import dev.dynasty.combat.WeaponClass;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;

/** A band's courtesy: few strike at once, the others circle and wait. Without it, three blades are a wall. */
final class Turns {
    private static final double NEAR = 9;

    private Turns() {
    }

    /**
     * @param self a fighter
     * @param foe its enemy
     * @return whether it is among those whose turn it is: the nearest, and a second one from four fighters up
     */
    static boolean mayAttack(HumanoidNpc self, LivingEntity foe) {
        double mine = rank(self, foe);
        List<HumanoidNpc> others = foe.level().getEntitiesOfClass(HumanoidNpc.class, foe.getBoundingBox().inflate(NEAR),
                n -> n.isAlive() && n.getTarget() == foe && n.role().weapon().type() != WeaponClass.BOW);
        int ahead = 0;
        for (HumanoidNpc n : others) {
            if (n != self && rank(n, foe) < mine) {
                ahead++;
            }
        }
        return ahead < (others.size() >= 4 ? 2 : 1);
    }

    private static double rank(HumanoidNpc n, LivingEntity foe) {
        // The id settles ties, so that two never wait for each other.
        return n.distanceTo(foe) + n.getId() * 1e-6;
    }
}
