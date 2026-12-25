package dev.dynasty.rpg.work;

import dev.dynasty.rpg.character.Skill;
import java.util.Collections;
import java.util.Map;

/**
 * A piece of work somebody does with their own hands, at an anvil or at an enchanter's table. The town's market gives what it takes and gets what it gives.
 *
 * @param id name in the data
 * @param skill what it takes and teaches
 * @param needs value of the skill without which nobody is let near it
 * @param teaches how much practice it is
 * @param takes trade goods used up, by path
 * @param gives trade good that is made of them; empty if the work is a service
 * @param pay pence for a service
 */
public record Toil(String id, Skill skill, int needs, double teaches, Map<String, Integer> takes, String gives, long pay) {
    /** Pieces of work of each kind that somebody can do in a day. */
    public static final int DAILY = 3;

    /** Checks that it is worth doing. */
    public Toil {
        takes = Collections.unmodifiableMap(takes);
        if (!(teaches > 0) || gives.isEmpty() == pay <= 0) {
            throw new IllegalArgumentException("Nobody would do '" + id + "'");
        }
    }

    /**
     * @param value value of the skill
     * @return how much better than a beginner somebody is paid
     */
    public static double worth(double value) {
        return 1 + value / Skill.MOST;
    }
}
