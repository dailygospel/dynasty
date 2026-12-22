package dev.dynasty.rpg.story;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A conversation as a graph of nodes. It opens at the first of its greetings whose conditions hold.
 *
 * @param id name in the data
 * @param greetings ways to begin, most particular first; the last one has no conditions
 * @param nodes nodes by name
 */
public record Dialogue(String id, List<Way> greetings, Map<String, Node> nodes) {
    /** Where nodes and choices lead when the talk is over. */
    public static final String END = "end";

    /** Defensive copies, and a check that every way leads somewhere. */
    public Dialogue {
        greetings = List.copyOf(greetings);
        nodes = Map.copyOf(nodes);
        for (Way w : greetings) {
            known(id, nodes, w.to());
        }
        if (greetings.isEmpty() || !greetings.get(greetings.size() - 1).when().isEmpty()) {
            throw new IllegalArgumentException(id + " has no greeting for everybody");
        }
        for (Node n : nodes.values()) {
            for (Choice c : n.choices()) {
                known(id + "/" + n.id(), nodes, c.to());
                if (c.gamble().isPresent()) {
                    known(id + "/" + n.id(), nodes, c.gamble().get().otherwise());
                }
            }
            if (n.choices().stream().allMatch(c -> !c.when().isEmpty())) {
                throw new IllegalArgumentException(id + "/" + n.id() + " can leave the player without an answer");
            }
        }
    }

    private static void known(String where, Map<String, Node> nodes, String to) {
        if (!to.equals(END) && !nodes.containsKey(to)) {
            throw new IllegalArgumentException(where + " leads to unknown '" + to + "'");
        }
    }

    /**
     * A conditional way in.
     *
     * @param when conditions, all of which must hold
     * @param to node
     */
    public record Way(List<Check> when, String to) {
    }

    /**
     * Something the other person says.
     *
     * @param id name
     * @param text what they say, with names in braces
     * @param deeds what happens as they say it
     * @param choices what can be answered
     * @param gesture animation to say it with, or empty
     */
    public record Node(String id, String text, List<Deed> deeds, List<Choice> choices, String gesture) {
    }

    /**
     * An answer.
     *
     * @param text what the player says
     * @param when conditions under which it is offered
     * @param needs conditions under which it can be chosen; it is shown greyed out otherwise
     * @param deeds what happens
     * @param to next node, or {@link #END}
     * @param gamble the odds, if it may fail
     */
    public record Choice(String text, List<Check> when, List<Check> needs, List<Deed> deeds, String to, Optional<Gamble> gamble) {
    }

    /**
     * @param facts what is the case
     * @return the node to begin with
     */
    public Node open(Facts facts) {
        return greetings.stream().filter(w -> all(w.when(), facts)).findFirst().map(w -> nodes.get(w.to())).orElseThrow();
    }

    /**
     * @param node node
     * @param facts what is the case
     * @return positions of the answers on offer
     */
    public static List<Integer> offered(Node node, Facts facts) {
        return java.util.stream.IntStream.range(0, node.choices().size()).filter(i -> all(node.choices().get(i).when(), facts)).boxed().toList();
    }

    /**
     * @param checks conditions
     * @param facts what is the case
     * @return whether all hold
     */
    public static boolean all(List<Check> checks, Facts facts) {
        return checks.stream().allMatch(c -> c.holds(facts));
    }
}
