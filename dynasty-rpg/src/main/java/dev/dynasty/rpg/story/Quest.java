package dev.dynasty.rpg.story;

import java.util.List;

/**
 * A story told in stages. Each stage waits for its goals and then gives way to the next.
 *
 * @param id name in the data
 * @param title display name
 * @param stages stages in order
 * @param reward what finishing brings
 */
public record Quest(String id, String title, List<Stage> stages, List<Deed> reward) {
    /** Defensive copies. */
    public Quest {
        stages = List.copyOf(stages);
        reward = List.copyOf(reward);
        if (stages.isEmpty()) {
            throw new IllegalArgumentException(id + " has no stages");
        }
    }

    /**
     * One step of the story.
     *
     * @param id stable name, by which progress is saved
     * @param text what the journal says
     * @param goals what must be done, in any order
     * @param after what happens once all is done
     */
    public record Stage(String id, String text, List<Goal> goals, List<Deed> after) {
        /** Defensive copies. */
        public Stage {
            goals = List.copyOf(goals);
            after = List.copyOf(after);
        }
    }

    /**
     * Something to do.
     *
     * @param text what the journal says
     * @param event what counts towards it, e.g. {@code reach:vault} or {@code slay:warden}
     * @param count how often
     * @param mark place shown on the map and compass, or empty
     */
    public record Goal(String text, String event, int count, String mark) {
    }

    /**
     * @param stage stage name
     * @return its position, or -1
     */
    public int index(String stage) {
        for (int i = 0; i < stages.size(); i++) {
            if (stages.get(i).id().equals(stage)) {
                return i;
            }
        }
        return -1;
    }
}
