package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.work.Worksites;
import dev.dynasty.rpg.story.Check;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.rpg.story.Dialogue;
import dev.dynasty.rpg.story.Facts;
import dev.dynasty.rpg.story.Gamble;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.strategy.id.LordId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.world.phys.Vec3;

/** A conversation under way. */
final class Talk implements Facts {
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
    private final LordId lord;
    private final Contract about;
    private Dialogue.Node node;

    /**
     * @param hero who talks
     * @param dialogue what about
     * @param who the other person; null for a thing
     * @param at where
     * @param name name of the other
     * @param title who that is
     * @param gone makes the other disappear
     * @param about work it is about; null if it is about anything else
     */
    Talk(Hero hero, Dialogue dialogue, HumanoidNpc who, Vec3 at, Line name, Line title, Runnable gone, Contract about) {
        this.hero = hero;
        this.dialogue = dialogue;
        this.who = who;
        this.at = at;
        this.name = name;
        this.title = title;
        this.gone = gone;
        this.about = about;
        this.lord = who == null ? null : who.purpose().lord();
    }

    /** @return the lord one speaks to; null if it is anybody else */
    LordId lord() {
        return lord;
    }

    /** @return the work it is about; null if it is about anything else */
    Contract about() {
        return about;
    }

    @Override
    public double value(String subject) {
        if (about != null && subject.startsWith("tale:")) {
            return about.tale().equals(subject.substring(5)) ? 1 : 0;
        }
        if (about != null && subject.startsWith("job:")) {
            return (subject.endsWith("dark") ? hero.campaign().isNight() : Worksites.isGuarded(hero, about)) ? 1 : 0;
        }
        if (lord != null && subject.startsWith("host:")) {
            return Warpath.is(hero, lord, who, subject.substring(5)) ? 1 : 0;
        }
        double v = lord == null ? Double.NaN : Court.value(hero, lord, subject);
        return Double.isNaN(v) ? hero.value(subject) : v;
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
        Dialogue.Node first = dialogue.open(this);
        if (lord != null) {
            hero.saga().standing().meet(lord.value());
        }
        enter(first);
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
        if (lord != null) {
            Court.names(hero, lord, names);
            Warpath.names(hero, lord, who, names);
        }
        if (about != null) {
            names.putAll(Counters.names(hero, about));
        }
        Gossip.fill(hero, names, sayings, next.text());
        String key = "dynasty.talk." + dialogue.id() + "." + next.id();
        List<Topics.Answer> answers = new ArrayList<>();
        for (int i : Dialogue.offered(next, this)) {
            Dialogue.Choice c = next.choices().get(i);
            String needs = c.needs().stream().filter(Check::isPrice).map(k -> k.subject() + " " + (int) k.value()).collect(Collectors.joining(","));
            boolean spent = c.gamble().isPresent() && hero.saga().isSpent(attempt(i), hero.campaign().day());
            answers.add(new Topics.Answer(i, Line.fill(key + "." + i, c.text(), names), Dialogue.all(c.needs(), this) && !spent, needs,
                    c.gamble().map(g -> g.way().key()).orElse(""), spent ? 0 : c.gamble().map(g -> g.odds(this)).orElse(0)));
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
        if (!Dialogue.all(c.when(), this) || !Dialogue.all(c.needs(), this)) {
            return;
        }
        List<Deed> deeds = c.deeds();
        String to = c.to();
        if (c.gamble().isPresent()) {
            Gamble g = c.gamble().get();
            if (hero.saga().isSpent(attempt(index), hero.campaign().day())) {
                return;
            }
            // Whatever comes of it, the same words will not work twice.
            boolean won = hero.player().getRandom().nextInt(100) < g.odds(this);
            hero.saga().spend(attempt(index), hero.campaign().day());
            hero.notice(won ? "won" : "unmoved", Line.of(won ? "dynasty.notice.won" : "dynasty.notice.unmoved", name.nested()), Line.of("dynasty.way.speech." + g.way().key()));
            if (!won) {
                deeds = g.cost();
                to = g.otherwise();
            }
        }
        deeds.forEach(d -> Deeds.perform(hero, d, this));
        if (hero.talk() != this) {
            return;
        }
        if (to.equals(Dialogue.END)) {
            hero.hush();
        } else {
            enter(dialogue.nodes().get(to));
        }
    }

    Dialogue dialogue() {
        return dialogue;
    }

    /** @return what has just been said */
    Dialogue.Node node() {
        return node;
    }

    /** Name of an attempt to convince this very person. */
    private String attempt(int index) {
        return dialogue.id() + "/" + (lord == null ? "" : lord.value()) + "/" + node.id() + "/" + index;
    }

    static Dialogue find(String id) {
        Dialogue d = Campaign.rules().dialogues().get(id);
        if (d == null && id != null && !id.isEmpty()) {
            throw new IllegalStateException("Nobody has written what is said in '" + id + "'");
        }
        return d;
    }
}
