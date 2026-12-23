package dev.dynasty.mod.war;

import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.content.TroopKind;

/**
 * What ties a person in the world to a battle for as long as it lasts.
 *
 * @param battle the battle
 * @param soldier who they are in it
 * @param kind what they count as when the dead are counted; null for those who do not count, such as marshals and friends of a player
 */
public record Service(FieldBattle battle, Soldier soldier, TroopKind kind) {
    /** @return 0 or 1 */
    public int side() {
        return soldier.side();
    }
}
