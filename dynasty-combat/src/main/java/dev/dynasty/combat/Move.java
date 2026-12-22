package dev.dynasty.combat;

import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Clip;

/**
 * One way of striking. The animation is the only source of timing: its markers say when the blade becomes dangerous, when
 * it stops being so, and from when the next move may cut the recovery short.
 *
 * @param id name in the data
 * @param heavy whether it is a heavy attack: wound up, telegraphed, breaks guards
 * @param clip animation
 * @param chargeTick tick at which a held heavy attack waits; 0 if it cannot be held
 * @param activeStart first dangerous tick
 * @param activeEnd first tick no longer dangerous
 * @param comboTick first tick at which another action may follow
 * @param length tick at which the fighter is ready again
 * @param stamina what it costs
 * @param force multiplies the weapon's damage
 * @param poiseDamage how much it batters whoever it hits
 * @param guardDamage how hard it is to block
 * @param lunge blocks the attacker is carried forward as the blow starts
 * @param hand the fist that strikes
 * @param type damage type it turns the weapon's damage into, or null to keep the weapon's own
 */
public record Move(String id, boolean heavy, Clip clip, int chargeTick, int activeStart, int activeEnd, int comboTick, int length,
                   double stamina, double force, double poiseDamage, double guardDamage, double lunge, Bone hand,
                   DamageType type) {
    /** Ticks in a second. */
    public static final int TICKS = 20;

    /** Checks the order of events. */
    public Move {
        if (!(chargeTick >= 0 && chargeTick < activeStart && activeStart < activeEnd && activeEnd <= comboTick && comboTick <= length)) {
            throw new IllegalArgumentException(id + ": charge " + chargeTick + ", active " + activeStart + " to " + activeEnd
                    + ", combo " + comboTick + ", length " + length);
        }
    }

    /**
     * @param weapon weapon swung
     * @return harm this move does with it, before armour
     */
    public Damage damage(Weapon weapon) {
        Damage d = weapon.damage().scaled(force);
        return type == null ? d : new Damage(java.util.Map.of(type, d.total()));
    }
}
