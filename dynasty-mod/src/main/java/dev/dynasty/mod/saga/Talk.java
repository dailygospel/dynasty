package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.rpg.story.Check;
import dev.dynasty.rpg.story.Dialogue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/** A conversation under way. */
final class Talk {
    private static final double EARSHOT = 7;

    private final Hero hero;
    private final Dialogue dialogue;
    private final HumanoidNpc who;
    private final Vec3 at;
    private final Line name;
    private final Line title;
    private final Runnable gone;
    private final Map<String, String> sayings = new HashMap<>();
    private final List<Runnable> after = new ArrayList<>();
    private Dialogue.Node node;

    /**
     * @param hero who talks
     * @param dialogue what about
     * @param who the other person; null for a thing
     * @param at where
     * @param name name of the other
     * @param title who that is
     * @param gone makes the other disappear
     */
    Talk(Hero hero, Dialogue dialogue, HumanoidNpc who, Vec3 at, Line name, Line title, Runnable gone) {
        this.hero = hero;
        this.dialogue = dialogue;
        this.who = who;
        this.at = at;
        this.name = name;
        this.title = title;
        this.gone = gone;
    }

    HumanoidNpc who() {
        return who;
    }

    Runnable gone() {
        return gone;
    }

    /** Whatever is agreed on happens once the talk is over. */
    void afterwards(Runnable deed) {
        after.add(deed);
    }

    boolean stands() {
        Vec3 there = who == null ? at : who.position();
        return hero.player().isAlive() && hero.player().position().distanceTo(there) < EARSHOT
                && (who == null || who.isAlive() && !who.isAggressive());
    }

    void open() {
        if (who != null) {
            who.converse(hero.player());
        }
        enter(dialogue.open(hero));
    }

    void close() {
        if (who != null && who.partner() == hero.player()) {
            who.converse(null);
        }
    }

    void finish() {
        List.copyOf(after).forEach(Runnable::run);
        after.clear();
    }

    private void enter(Dialogue.Node next) {
        node = next;
        next.deeds().forEach(d -> Deeds.perform(hero, d, this));
        if (hero.talk() != this) {
            return;
        }
        if (who != null) {
            who.pose(who.rest() == dev.dynasty.terrain.people.Stop.Rest.STAND ? next.gesture() : who.pastime(), who.rest());
        }
        Map<String, String> names = hero.names();
        Gossip.fill(hero, names, sayings, next.text());
        String key = "dynasty.talk." + dialogue.id() + "." + next.id();
        List<Topics.Answer> answers = new ArrayList<>();
        for (int i : Dialogue.offered(next, hero)) {
            Dialogue.Choice c = next.choices().get(i);
            String needs = "";
            for (Check k : c.needs()) {
                if (k.talent() != null || k.subject().equals("coin")) {
                    needs = k.subject() + " " + (int) k.value();
                }
            }
            answers.add(new Topics.Answer(i, Line.fill(key + "." + i, c.text(), names), Dialogue.all(c.needs(), hero), needs));
        }
        Topics.tell(hero.player(), new Topics.Say(who == null ? -1 : who.getId(), name, title, Line.fill(key, next.text(), names), answers));
    }

    void answer(int index) {
        if (index < 0) {
            hero.hush();
            return;
        }
        if (index >= node.choices().size()) {
            return;
        }
        Dialogue.Choice c = node.choices().get(index);
        if (!Dialogue.all(c.when(), hero) || !Dialogue.all(c.needs(), hero)) {
            return;
        }
        c.deeds().forEach(d -> Deeds.perform(hero, d, this));
        if (hero.talk() != this) {
            return;
        }
        if (c.to().equals(Dialogue.END)) {
            hero.hush();
        } else {
            enter(dialogue.nodes().get(c.to()));
        }
    }

    static Dialogue find(String id) {
        return Campaign.rules().dialogues().get(id);
    }
}
