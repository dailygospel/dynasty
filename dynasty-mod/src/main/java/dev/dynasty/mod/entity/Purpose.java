package dev.dynasty.mod.entity;

import dev.dynasty.combat.Role;
import dev.dynasty.strategy.id.LordId;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Why somebody is here. The world's people are never saved with their chunks: whoever keeps track of them, a village, an
 * outlaw band or a player's company, puts them back where they belong and gives them their purpose again.
 */
public interface Purpose {
    /** Nobody's business but their own. */
    Purpose NONE = new Purpose() {
    };

    /**
     * @param who the person
     * @param other somebody they would normally fight
     * @return whether they leave each other alone for now
     */
    default boolean truce(HumanoidNpc who, LivingEntity other) {
        return false;
    }

    /**
     * @param who the person
     * @param other somebody they would normally leave alone
     * @return whether they are out to hurt them all the same
     */
    default boolean hostile(HumanoidNpc who, LivingEntity other) {
        return false;
    }

    /**
     * Somebody with whom there was a truce, or who should be a friend, struck them.
     *
     * @param who the person
     * @param by who struck
     */
    default void provoked(HumanoidNpc who, LivingEntity by) {
    }

    /**
     * They would die now.
     *
     * @param who the person
     * @param by who struck; may be null
     * @return whether they live on after all, beaten
     */
    default boolean spared(HumanoidNpc who, LivingEntity by) {
        return false;
    }

    /**
     * They died.
     *
     * @param who the person
     * @param by who killed them; may be null
     */
    default void fallen(HumanoidNpc who, LivingEntity by) {
    }

    /**
     * @param who the person
     * @param player who would like to talk
     * @return name of the conversation, or empty if there is nothing to say
     */
    default String talk(HumanoidNpc who, ServerPlayer player) {
        return "";
    }

    /** @return blocks per tick at which they run after an enemy; 0 for no faster than others of their kind */
    default double haste() {
        return 0;
    }

    /** @return how hard their blows land, 1 for in earnest */
    default double restraint() {
        return 1;
    }

    /**
     * @param who the person
     * @return whose side they are on
     */
    default Role.Side side(HumanoidNpc who) {
        return who.role().side();
    }

    /** @return which lord of the realm this is; null for everybody else */
    default LordId lord() {
        return null;
    }

    /** @return text key of what they are called besides their name, if that is not their role; null otherwise */
    default String title() {
        return null;
    }

    /**
     * A tick passed.
     *
     * @param who the person
     */
    default void tick(HumanoidNpc who) {
    }

    /**
     * @param who somebody
     * @param enemy somebody they are out to hurt
     * @return whether it is worth going after them, or going on with it
     */
    default boolean pursues(HumanoidNpc who, LivingEntity enemy) {
        return true;
    }
}
