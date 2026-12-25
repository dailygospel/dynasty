package dev.dynasty.rpg.story;

import java.util.List;
import java.util.Map;

/**
 * Something a story does, written as a verb with arguments: {@code start bell}, {@code give dynasty:bell_seal 1}.
 *
 * @param verb what
 * @param args with what
 */
public record Deed(String verb, List<String> args) {
    /** Verbs and how many arguments they take. */
    public static final Map<String, Integer> VERBS = Map.ofEntries(
            // memory and quests
            Map.entry("set", 1), Map.entry("clear", 1), Map.entry("start", 1), Map.entry("event", 1), Map.entry("stage", 2),
            Map.entry("finish", 1), Map.entry("fail", 1),
            // things and people
            Map.entry("give", 2), Map.entry("award", 1), Map.entry("take", 2), Map.entry("coin", 1), Map.entry("renown", 1), Map.entry("teach", 1),
            Map.entry("join", 1), Map.entry("leave", 1), Map.entry("practise", 2),
            // standing: with everybody, with whoever is spoken to, and with those who walk along
            Map.entry("honour", 1), Map.entry("influence", 1), Map.entry("relation", 1), Map.entry("mood", 1), Map.entry("approve", 2), Map.entry("gift", 1),
            // service to a crown and what it brings
            Map.entry("errand", 0), Map.entry("enlist", 0), Map.entry("discharge", 0), Map.entry("swear", 0), Map.entry("fief", 0), Map.entry("tithe", 0),
            Map.entry("tax", 1),
            // ruling: a castle or a town of one's own, and its books
            Map.entry("seat", 1), Map.entry("holding", 0), Map.entry("recall", 1),
            // a crown of one's own: putting it on, winning lords over, and a wedding
            Map.entry("crown", 0), Map.entry("woo", 0), Map.entry("wed", 0),
            // war: beside a marshal, and at the head of some of their people
            Map.entry("muster", 0), Map.entry("horn", 0), Map.entry("speech", 1), Map.entry("command", 1),
            // with the watch: pay it, go along, run for it, be let off; sit it out or break out; and selling silver
            Map.entry("fine", 0), Map.entry("jail", 0), Map.entry("resist", 0), Map.entry("pardon", 0), Map.entry("serve", 0), Map.entry("breakout", 0), Map.entry("pawn", 0),
            // work from a board: it is done, given up for something else, a prisoner is free, one waits for the night, or speaks of other things
            Map.entry("fulfil", 0), Map.entry("forfeit", 0), Map.entry("free", 0), Map.entry("dusk", 0), Map.entry("aside", 0),
            // what the world does next
            Map.entry("trade", 0), Map.entry("shop", 1), Map.entry("forge", 0), Map.entry("enchant", 0), Map.entry("hire", 0), Map.entry("board", 0), Map.entry("room", 0), Map.entry("rest", 0), Map.entry("heal", 0), Map.entry("fight", 0),
            Map.entry("vanish", 0), Map.entry("collect", 0), Map.entry("cue", 1),
            // the last emperor's crown: its splinters go into one piece of work
            Map.entry("crownforge", 0),
            // whole peoples: how all their lords think of the player; and an order that lends out those it has trained
            Map.entry("favour", 2), Map.entry("enrol", 1));

    /** Checks the verb and the number of arguments. */
    public Deed {
        args = List.copyOf(args);
        Integer wanted = VERBS.get(verb);
        if (wanted == null || wanted != args.size()) {
            throw new IllegalArgumentException("Cannot do '" + verb + " " + String.join(" ", args) + "'");
        }
    }

    /**
     * @param text deed
     * @return the deed
     * @throws IllegalArgumentException if it makes no sense
     */
    public static Deed parse(String text) {
        List<String> words = List.of(text.strip().split("\\s+"));
        return new Deed(words.get(0), words.subList(1, words.size()));
    }

    /**
     * @param i position
     * @return that argument as a number
     */
    public int number(int i) {
        return Integer.parseInt(args.get(i));
    }
}
