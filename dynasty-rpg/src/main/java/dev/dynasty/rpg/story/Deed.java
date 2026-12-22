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
            Map.entry("give", 2), Map.entry("take", 2), Map.entry("coin", 1), Map.entry("renown", 1), Map.entry("teach", 1),
            Map.entry("join", 1), Map.entry("leave", 1), Map.entry("practise", 2),
            // what the world does next
            Map.entry("trade", 0), Map.entry("shop", 1), Map.entry("hire", 0), Map.entry("board", 0), Map.entry("rest", 0), Map.entry("heal", 0), Map.entry("fight", 0),
            Map.entry("vanish", 0), Map.entry("collect", 0), Map.entry("cue", 1));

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
