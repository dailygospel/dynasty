package dev.dynasty.mod.client.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.rpg.story.Quest;
import dev.dynasty.rpg.story.QuestLog;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Stories and work as the journal tells them. */
public final class Tales {
    /**
     * Something still to be done.
     *
     * @param text what
     * @param done whether it is done
     */
    public record Goal(Component text, boolean done) {
    }

    /**
     * A story, or work taken on.
     *
     * @param id quest or contract
     * @param icon emblem beside it
     * @param title title
     * @param text what is known so far
     * @param goals what to do now
     * @param state how it stands
     * @param work whether it is work from a board
     */
    public record Tale(String id, String icon, Component title, Component text, List<Goal> goals, QuestLog.State state, boolean work) {
    }

    /** The entry that says what else could be done. */
    public static final String NEXT = "next";

    private Tales() {
    }

    /** @return everything in the journal: what is under way first */
    public static List<Tale> all() {
        List<Tale> out = new ArrayList<>();
        QuestLog log = Known.saga().quests();
        for (QuestLog.State state : QuestLog.State.values()) {
            for (Map.Entry<String, QuestLog.Entry> e : log.entries().entrySet()) {
                Quest q = Campaign.rules().quests().get(e.getKey());
                if (q != null && e.getValue().state() == state) {
                    out.add(tale(q, e.getValue(), log.followed().equals(q.id())));
                }
            }
            if (state == QuestLog.State.ACTIVE) {
                Known.world().works().forEach(w -> out.add(work(w)));
                if (!Known.world().leads().isEmpty()) {
                    out.add(next(Known.world().leads(), 4));
                }
            }
        }
        return out;
    }

    /** @return what the compass is set on; null if there is nothing to do */
    public static @Nullable Tale followed() {
        Tale first = null;
        for (Tale t : all()) {
            if (t.state != QuestLog.State.ACTIVE) {
                break;
            }
            if (t.id.equals(Known.saga().quests().followed())) {
                return t;
            }
            first = first == null ? t : first;
        }
        // Without a story one thing at a time is enough; the journal has the rest.
        return first != null && first.id.equals(NEXT) ? next(Known.world().leads(), 1) : first;
    }

    private static Tale tale(Quest q, QuestLog.Entry e, boolean followed) {
        Map<String, String> names = Known.world().names();
        String key = "dynasty.quest." + q.id();
        Quest.Stage stage = QuestLog.stage(q, e);
        List<Goal> goals = new ArrayList<>();
        for (int i = 0; e.state() == QuestLog.State.ACTIVE && i < stage.goals().size(); i++) {
            Quest.Goal g = stage.goals().get(i);
            Component text = Line.fill(key + "." + stage.id() + ".goal." + i, g.text(), names).show();
            if (g.count() > 1) {
                text = Component.empty().append(text).append(" " + e.progress(i) + "/" + g.count());
            }
            goals.add(new Goal(text, e.progress(i) >= g.count()));
        }
        String icon = switch (e.state()) {
            case DONE -> "done";
            case FAILED -> "lost";
            default -> followed ? "quest" : "side";
        };
        return new Tale(q.id(), icon, Line.fill(key, q.title(), names).show(), Line.fill(key + "." + stage.id(), stage.text(), names).show(), goals, e.state(), false);
    }

    private static Tale next(List<Topics.Lead> leads, int most) {
        return new Tale(NEXT, "place", Component.translatable("dynasty.journal.next"), leads.getFirst().how().show(),
                leads.stream().limit(most).map(l -> new Goal(l.text().show(), false)).toList(), QuestLog.State.ACTIVE, false);
    }

    private static Tale work(Topics.Work w) {
        return new Tale(w.id(), "work", w.title().show(), w.text().show(),
                w.ready() ? List.of(new Goal(Component.translatable("dynasty.journal.fetch_pay"), false)) : List.of(new Goal(w.text().show(), false)), QuestLog.State.ACTIVE, true);
    }
}
