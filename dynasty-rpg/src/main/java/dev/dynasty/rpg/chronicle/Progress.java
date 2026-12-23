package dev.dynasty.rpg.chronicle;

import dev.dynasty.rpg.RpgContent;
import dev.dynasty.rpg.Saga;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.story.Quest;
import dev.dynasty.rpg.story.QuestLog;
import java.util.ArrayList;
import java.util.List;

/**
 * How far a player has come in one respect.
 *
 * @param of in which
 * @param have what they have reached
 * @param most what there is to reach
 */
public record Progress(Matter of, int have, int most) {
    /** The story everything else is told beside. */
    public static final String STORY = "bell";

    /** What one can get on with, in the order it is shown. */
    public enum Matter {
        /** Steps of the main story. */
        STORY,
        /** Side stories that ended well. */
        SIDES,
        /** Places one has been to. */
        PLACES,
        /** Renown on the way to the next rank. */
        RANK,
        /** Experience on the way to the next level, in per cent. */
        LEVEL,
        /** Perks learnt. */
        PERKS,
        /** Spells learnt. */
        SPELLS
    }

    /** @return share of it that is done, 0 to 1 */
    public double share() {
        return most <= 0 ? 1 : Math.clamp(have / (double) most, 0, 1);
    }

    /** @return whether there is nothing more to reach */
    public boolean isDone() {
        return have >= most;
    }

    /**
     * @param saga a player's part in the campaign, with a character
     * @param rules content
     * @param places how many places there are
     * @return how far they have come, in every matter
     */
    public static List<Progress> all(Saga saga, RpgContent rules, int places) {
        List<Progress> out = new ArrayList<>();
        Sheet sheet = saga.sheet().orElseThrow();
        Quest story = rules.quests().get(STORY);
        QuestLog.Entry e = saga.quests().entries().get(STORY);
        int steps = story.stages().size();
        out.add(new Progress(Matter.STORY, e == null ? 0 : e.state() == QuestLog.State.DONE ? steps : story.index(QuestLog.stage(story, e).id()), steps));
        out.add(new Progress(Matter.SIDES, (int) rules.quests().keySet().stream().filter(q -> !q.equals(STORY))
                .filter(q -> saga.quests().value(rules.quests(), "done", q) > 0).count(), rules.quests().size() - 1));
        out.add(new Progress(Matter.PLACES, saga.chronicle().visited(), Math.max(places, saga.chronicle().visited())));
        out.add(next(saga.rank()) == saga.rank() ? new Progress(Matter.RANK, 1, 1) : new Progress(Matter.RANK, sheet.renown(), next(saga.rank()).renown()));
        out.add(new Progress(Matter.LEVEL, (int) (100 * sheet.progress()), 100));
        out.add(new Progress(Matter.PERKS, sheet.perks().size(), rules.perks().size()));
        out.add(new Progress(Matter.SPELLS, sheet.spells().size(), rules.spells().size()));
        return out;
    }

    /**
     * @param rank a rank
     * @return the one after it; the same if there is none
     */
    public static Rank next(Rank rank) {
        return Rank.values()[Math.min(rank.ordinal() + 1, Rank.values().length - 1)];
    }
}
