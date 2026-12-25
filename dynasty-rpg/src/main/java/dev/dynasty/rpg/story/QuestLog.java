package dev.dynasty.rpg.story;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Which stories are under way, and how far. Changed on the server only. */
public final class QuestLog {
    /** Where a story stands. */
    public enum State {
        /** Under way. */
        ACTIVE,
        /** Finished well. */
        DONE,
        /** Cannot be finished any more. */
        FAILED
    }

    /** One story. Mutable, as saved. */
    public static final class Entry {
        private State state = State.ACTIVE;
        private String stage;
        private int[] progress;

        private Entry() {
        }

        /** @return where it stands */
        public State state() {
            return state;
        }

        /** @return name of the stage it is at */
        public String stage() {
            return stage;
        }

        /**
         * @param goal position of a goal in the stage
         * @return how often it has been done
         */
        public int progress(int goal) {
            return progress != null && goal < progress.length ? progress[goal] : 0;
        }
    }

    /**
     * Something the player should hear about.
     *
     * @param quest story
     * @param kind what happened
     * @param goal the goal concerned; null unless one moved
     * @param deeds what the world must now do
     */
    public record Change(Quest quest, Kind kind, Quest.Goal goal, List<Deed> deeds) {
        /** Kinds of change. */
        public enum Kind {
            /** A new story. */
            STARTED,
            /** A goal came closer or was reached. */
            PROGRESS,
            /** The story moved on. */
            STAGE,
            /** The story is over. */
            FINISHED,
            /** The story is lost. */
            FAILED
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private String followed = "";

    /** @return stories by name, in the order they began */
    public Map<String, Entry> entries() {
        return java.util.Collections.unmodifiableMap(entries);
    }

    /** @return the story shown on the compass; empty if none */
    public String followed() {
        return followed;
    }

    /** @param quest story to show on the compass */
    public void follow(String quest) {
        Entry e = entries.get(quest);
        if (e != null && e.state == State.ACTIVE) {
            followed = quest;
        }
    }

    /**
     * @param q story to begin
     * @return what changed; nothing if it began before
     */
    public List<Change> start(Quest q) {
        if (entries.containsKey(q.id())) {
            return List.of();
        }
        Entry e = new Entry();
        entries.put(q.id(), e);
        enter(e, q.stages().get(0));
        followed = q.id();
        return List.of(new Change(q, Change.Kind.STARTED, null, List.of()));
    }

    private static void enter(Entry e, Quest.Stage s) {
        e.stage = s.id();
        e.progress = new int[s.goals().size()];
    }

    /**
     * Something happened that may count towards a goal.
     *
     * @param all every story there is
     * @param event what
     * @param times how often
     * @return what changed
     */
    public List<Change> hear(Map<String, Quest> all, String event, int times) {
        List<Change> out = new ArrayList<>();
        for (Map.Entry<String, Entry> x : List.copyOf(entries.entrySet())) {
            Quest q = all.get(x.getKey());
            Entry e = x.getValue();
            if (q == null || e.state != State.ACTIVE) {
                continue;
            }
            Quest.Stage stage = stage(q, e);
            boolean moved = false;
            for (int i = 0; i < stage.goals().size(); i++) {
                Quest.Goal g = stage.goals().get(i);
                if (g.event().equals(event) && e.progress[i] < g.count()) {
                    e.progress[i] = Math.min(g.count(), e.progress[i] + times);
                    moved = true;
                    out.add(new Change(q, Change.Kind.PROGRESS, g, List.of()));
                }
            }
            if (moved && complete(stage, e)) {
                out.add(advance(q, e, stage));
            }
        }
        return out;
    }

    /**
     * @param all every story there is
     * @param event something that happens
     * @return whether it would count towards a goal just now
     */
    public boolean awaits(Map<String, Quest> all, String event) {
        for (Map.Entry<String, Entry> x : entries.entrySet()) {
            Quest q = all.get(x.getKey());
            Entry e = x.getValue();
            if (q != null && e.state == State.ACTIVE) {
                List<Quest.Goal> goals = stage(q, e).goals();
                for (int i = 0; i < goals.size(); i++) {
                    if (goals.get(i).event().equals(event) && e.progress[i] < goals.get(i).count()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean complete(Quest.Stage s, Entry e) {
        for (int i = 0; i < s.goals().size(); i++) {
            if (e.progress[i] < s.goals().get(i).count()) {
                return false;
            }
        }
        return true;
    }

    private Change advance(Quest q, Entry e, Quest.Stage from) {
        int next = q.index(from.id()) + 1;
        if (next < q.stages().size()) {
            enter(e, q.stages().get(next));
            return new Change(q, Change.Kind.STAGE, null, from.after());
        }
        List<Deed> deeds = new ArrayList<>(from.after());
        deeds.addAll(q.reward());
        end(q, e, State.DONE);
        return new Change(q, Change.Kind.FINISHED, null, deeds);
    }

    private void end(Quest q, Entry e, State state) {
        e.state = state;
        if (followed.equals(q.id())) {
            followed = entries.entrySet().stream().filter(x -> x.getValue().state == State.ACTIVE).map(Map.Entry::getKey).findFirst().orElse("");
        }
    }

    /**
     * Jumps to a stage, whatever its predecessors still wanted.
     *
     * @param q story
     * @param stage stage name
     * @return what changed
     */
    public List<Change> jump(Quest q, String stage) {
        Entry e = entries.get(q.id());
        if (e == null || e.state != State.ACTIVE || q.index(stage) < 0 || q.index(stage) <= q.index(e.stage)) {
            return List.of();
        }
        enter(e, q.stages().get(q.index(stage)));
        return List.of(new Change(q, Change.Kind.STAGE, null, List.of()));
    }

    /**
     * @param q story
     * @param won whether it ended well
     * @return what changed
     */
    public List<Change> finish(Quest q, boolean won) {
        Entry e = entries.get(q.id());
        if (e == null || e.state != State.ACTIVE) {
            return List.of();
        }
        end(q, e, won ? State.DONE : State.FAILED);
        return List.of(new Change(q, won ? Change.Kind.FINISHED : Change.Kind.FAILED, null, won ? q.reward() : List.of()));
    }

    /**
     * The stage a story is at. If the data lost that stage since the save, the story resumes at its first.
     *
     * @param q story
     * @param e where it stands
     * @return the stage
     */
    public static Quest.Stage stage(Quest q, Entry e) {
        int i = q.index(e.stage);
        if (i < 0) {
            enter(e, q.stages().get(0));
            i = 0;
        }
        Quest.Stage s = q.stages().get(i);
        if (e.progress == null || e.progress.length != s.goals().size()) {
            e.progress = java.util.Arrays.copyOf(e.progress == null ? new int[0] : e.progress, s.goals().size());
        }
        return s;
    }

    /**
     * What stories ask about each other: {@code quest:x} is the stage, counted from 1, while it is under way;
     * {@code done:x} and {@code failed:x} are what they say.
     *
     * @param all every story there is
     * @param topic {@code quest}, {@code done} or {@code failed}
     * @param quest name
     * @return the answer
     */
    public double value(Map<String, Quest> all, String topic, String quest) {
        Entry e = entries.get(quest);
        if (e == null) {
            return 0;
        }
        return switch (topic) {
            case "quest" -> e.state == State.ACTIVE && all.containsKey(quest) ? all.get(quest).index(stage(all.get(quest), e).id()) + 1 : 0;
            case "done" -> e.state == State.DONE ? 1 : 0;
            case "failed" -> e.state == State.FAILED ? 1 : 0;
            default -> 0;
        };
    }
}
