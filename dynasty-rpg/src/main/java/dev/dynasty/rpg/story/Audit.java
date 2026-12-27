package dev.dynasty.rpg.story;

import dev.dynasty.content.Trait;
import dev.dynasty.rpg.RpgContent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;

/**
 * Reads every conversation as a graph and says what is wrong with it: lines nobody can hear, talks nobody can leave,
 * greetings that never get their turn, questions about things that do not exist and memories nobody ever makes.
 */
public final class Audit {
    /** Flags the game sets by itself. */
    private static final Set<String> REMEMBERED = Set.of("vane_beaten", "vesper_beaten");
    /** Things that happen in the world rather than in a conversation. */
    public static final Set<String> EVENTS = Set.of("take:journal", "open:vault", "slay:prelate", "slay:warden", "slay:drowned", "slay:thief", "spar:hit", "spar:block", "spar:dodge",
            "forge:fine", "work:done", "hold:neighbour", "wake:stone_1", "wake:stone_2", "wake:stone_3", "visit:castle", "visit:vault", "visit:den",
            "hold:village", "open:heart", "slay:caldren");
    private static final Set<String> PLAIN = Set.of("coin", "renown", "level", "night", "honour", "influence", "relation", "merit", "served", "hired", "sworn",
            "fiefs", "chest", "horse", "men", "silver", "room", "crowned", "delve");
    /** Topics that are asked about something, and what they can be asked about; null if that depends on the rest of the content. */
    private static final Map<String, Set<String>> TOPICS = topics();
    /** Names that can stand in braces. */
    private static final Set<String> NAMES = Set.of("player", "village", "neighbour", "town", "castle", "camp", "den", "lord", "here", "owner", "mood", "life", "dear", "gossip", "danger",
            "realm", "chat", "greeting", "self", "house", "crown", "ruler", "liege", "myhouse", "fief", "chest", "tax", "nature", "errand", "retainer", "march", "siege", "foe", "men", "foemen", "field", "hours", "pay", "spirit",
            "fine", "sentence", "silver", "goods", "who", "from", "friends", "delve", "stance", "match", "matches", "imperial", "barrow", "well", "archive", "heart");
    private static final Set<String> GESTURES = Set.of("", "talk");
    private static final Pattern GAP = Pattern.compile("\\{([^}]*)}");
    /** What people do for anybody who asks, whatever else is going on. */
    private static final Set<String> SERVICES = Set.of("shop", "board", "trade", "forge", "enchant", "rest", "hire", "heal", "tithe", "tax", "pawn");
    /** What is said along with one of these is not said again: the story moves on, or the pay is gone. */
    private static final Set<String> PASSING = Set.of("event", "collect");
    /** What fits on the screen. */
    private static final int LONGEST = 420;
    private static final int LONGEST_ANSWER = 130;
    private static final int LONGEST_LEAD = 60;
    private static final int MOST_ANSWERS = 7;

    private final Collection<Dialogue> dialogues;
    private final Collection<Lead> leads;
    private final Set<String> quests;
    private final Set<String> companions;
    private final Set<String> flags = new HashSet<>(REMEMBERED);
    private final Scenes scenes;
    private final List<String> problems = new ArrayList<>();

    private static Map<String, Set<String>> topics() {
        Map<String, Set<String>> m = new HashMap<>();
        for (String open : List.of("flag", "quest", "done", "failed", "item", "companion", "approval", "governs", "scene")) {
            m.put(open, null);
        }
        m.put("at", Set.of("home", "town", "neighbour", "fief", "inn"));
        m.put("work", Set.of("ready", "awaited", "escort", "lord"));
        // The notice that whoever one speaks to, or whatever one has found, belongs to.
        m.put("tale", null);
        m.put("job", Set.of("guarded", "dark"));
        m.put("trait", Arrays.stream(Trait.values()).map(t -> t.name().toLowerCase(Locale.ROOT)).collect(Collectors.toSet()));
        m.put("lord", Set.of("road", "errand", "met", "gifted", "match", "matchmaker", "willing", "brooch"));
        m.put("crown", Set.of("same", "land", "castle", "town"));
        m.put("throne", Set.of("ready"));
        m.put("crime", Set.of("payable", "blood", "bed"));
        m.put("host", Set.of("ours", "foe", "gathering", "marching", "waiting", "facing", "homeward", "joined", "leads", "beaten", "spoken", "besieging", "storms", "holds"));
        return m;
    }

    /**
     * @param dialogues conversations
     * @param quests names of the stories there are
     * @param companions names of the companions there are
     * @param leads what else the player is told to do
     * @param elsewhere what is done outside conversations, by quests
     * @param scenes where stories take place
     */
    public Audit(Collection<Dialogue> dialogues, Set<String> quests, Set<String> companions, Collection<Lead> leads, List<Deed> elsewhere, Scenes scenes) {
        this.scenes = scenes;
        flags.addAll(scenes.flags());
        this.dialogues = dialogues;
        this.quests = quests;
        this.companions = companions;
        this.leads = leads;
        remember(elsewhere);
        dialogues.forEach(d -> d.nodes().values().forEach(n -> remember(deeds(n))));
    }

    /**
     * @param rules all content
     * @return an audit of all its conversations
     */
    public static Audit of(RpgContent rules) {
        List<Deed> elsewhere = new ArrayList<>();
        rules.quests().values().forEach(q -> {
            elsewhere.addAll(q.reward());
            q.stages().forEach(s -> elsewhere.addAll(s.after()));
        });
        return new Audit(rules.dialogues().values(), rules.quests().keySet(), rules.companions().keySet(), rules.leads().values(), elsewhere, rules.scenes());
    }

    private void remember(List<Deed> deeds) {
        deeds.stream().filter(d -> d.verb().equals("set")).forEach(d -> flags.add(d.args().get(0)));
    }

    /**
     * @param n a node
     * @return everything that can happen there
     */
    public static List<Deed> deeds(Dialogue.Node n) {
        List<Deed> all = new ArrayList<>(n.deeds());
        for (Dialogue.Choice c : n.choices()) {
            all.addAll(c.deeds());
            c.gamble().ifPresent(g -> all.addAll(g.cost()));
        }
        return all;
    }

    private static List<String> ways(Dialogue.Node n) {
        List<String> out = new ArrayList<>();
        for (Dialogue.Choice c : n.choices()) {
            out.add(c.to());
            c.gamble().ifPresent(g -> out.add(g.otherwise()));
        }
        return out;
    }

    /** @return one line for everything that is wrong; empty if all is well */
    public List<String> problems() {
        problems.clear();
        dialogues.forEach(this::read);
        for (Lead l : leads) {
            String where = "lead " + l.id();
            text(where, l.text(), LONGEST_LEAD);
            text(where, l.how(), LONGEST_ANSWER + LONGEST_LEAD);
            l.when().forEach(c -> check(where, c));
        }
        scenes.parts().values().forEach(p -> p.when().forEach(all -> all.forEach(c -> check("part " + p.id(), c))));
        for (Scenes.Fight f : scenes.fights().values()) {
            String where = "fight " + f.id();
            f.when().forEach(c -> check(where, c));
            word(where, f.ready());
            word(where, f.lost());
            f.waves().forEach(w -> word(where, w.word()));
        }
        return List.copyOf(problems);
    }

    private void word(String where, Scenes.Word w) {
        text(where, w.title(), LONGEST_LEAD);
        text(where, w.text(), LONGEST_ANSWER);
    }

    private void read(Dialogue d) {
        Set<String> heard = new HashSet<>();
        ArrayDeque<String> open = new ArrayDeque<>();
        Set<List<Check>> before = new HashSet<>();
        for (Dialogue.Way w : d.greetings()) {
            w.when().forEach(c -> check(d.id(), c));
            // A later greeting needs something an earlier one did not already claim.
            if (before.stream().anyMatch(b -> w.when().containsAll(b))) {
                problems.add(d.id() + ": the greeting '" + w.to() + "' never gets its turn");
            }
            before.add(w.when());
            open.add(w.to());
        }
        hiding(d);
        while (!open.isEmpty()) {
            String at = open.poll();
            if (!at.equals(Dialogue.END) && heard.add(at)) {
                open.addAll(ways(d.nodes().get(at)));
            }
        }
        d.nodes().keySet().stream().filter(n -> !heard.contains(n)).sorted().forEach(n -> problems.add(d.id() + "/" + n + ": nobody will ever hear this"));
        Set<String> ending = ending(d);
        for (Dialogue.Node n : d.nodes().values()) {
            String where = d.id() + "/" + n.id();
            if (!ending.contains(n.id())) {
                problems.add(where + ": this talk never ends");
            }
            // Somebody with neither talent, coin nor friends must still be able to say something.
            if (n.choices().stream().noneMatch(c -> c.when().isEmpty() && c.needs().isEmpty() && c.gamble().isEmpty())) {
                problems.add(where + ": not everybody has an answer to this");
            }
            if (n.choices().size() > MOST_ANSWERS && most(n.choices()) > MOST_ANSWERS) {
                problems.add(where + ": more than " + MOST_ANSWERS + " answers at once");
            }
            if (!GESTURES.contains(n.gesture())) {
                problems.add(where + ": unknown gesture '" + n.gesture() + "'");
            }
            text(where, n.text(), LONGEST);
            for (Dialogue.Choice c : n.choices()) {
                text(where, c.text(), LONGEST_ANSWER);
                c.when().forEach(k -> check(where, k));
                c.needs().forEach(k -> check(where, k));
                for (Check k : c.needs()) {
                    if (!k.isPrice()) {
                        problems.add(where + ": '" + c.text() + "' is closed without saying why");
                    }
                }
            }
            for (Deed x : deeds(n)) {
                if (x.verb().equals("clear") && !flags.contains(x.args().get(0))) {
                    problems.add(where + ": forgets '" + x.args().get(0) + "', which nobody ever remembered");
                }
            }
        }
    }

    /** Whoever has news keeps on selling horses: a greeting that comes up again and again leads to all that a later one leads to. */
    private void hiding(Dialogue d) {
        Set<String> later = new HashSet<>();
        for (int i = d.greetings().size() - 1; i >= 0; i--) {
            Dialogue.Way w = d.greetings().get(i);
            Set<String> offered = offered(d, w.to());
            if (!isPassing(d.nodes().get(w.to()), w.when())) {
                later.stream().filter(s -> !offered.contains(s)).sorted()
                        .forEach(s -> problems.add(d.id() + ": while '" + w.to() + "' is the greeting, nobody can ask for '" + s + "'"));
            }
            later.addAll(offered);
        }
    }

    /** Whether a greeting is heard only once. */
    private static boolean isPassing(Dialogue.Node n, List<Check> when) {
        return n.deeds().stream().anyMatch(x -> PASSING.contains(x.verb())
                || x.verb().equals("set") && when.stream().anyMatch(c -> c.negated() && c.subject().equals("flag:" + x.args().get(0))));
    }

    /** What somebody does for the player, however many questions later. */
    private static Set<String> offered(Dialogue d, String from) {
        Set<String> out = new HashSet<>();
        Set<String> heard = new HashSet<>();
        ArrayDeque<String> open = new ArrayDeque<>(List.of(from));
        while (!open.isEmpty()) {
            String at = open.poll();
            if (!at.equals(Dialogue.END) && heard.add(at)) {
                Dialogue.Node n = d.nodes().get(at);
                // What comes with the greeting was not asked for.
                (at.equals(from) ? n.choices().stream().flatMap(c -> c.deeds().stream()) : deeds(n).stream()).filter(x -> SERVICES.contains(x.verb())).forEach(x -> out.add((x.verb() + " " + String.join(" ", x.verb().equals("tax") ? List.of() : x.args())).strip()));
                open.addAll(ways(n));
            }
        }
        return out;
    }

    /** The most answers that can be offered together, as far as conditions that exclude each other tell. */
    private static int most(List<Dialogue.Choice> choices) {
        int n = choices.size();
        long[] rivals = new long[n];
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < i; k++) {
                if (clash(choices.get(i), choices.get(k))) {
                    rivals[i] |= 1L << k;
                    rivals[k] |= 1L << i;
                }
            }
        }
        return most(rivals, (1L << n) - 1);
    }

    /** One of those that are left either is offered, and its rivals are not, or it is left out itself. */
    private static int most(long[] rivals, long left) {
        for (long l = left; l != 0; l &= l - 1) {
            int i = Long.numberOfTrailingZeros(l);
            if ((rivals[i] & left) != 0) {
                long rest = left & ~(1L << i);
                return Math.max(1 + most(rivals, rest & ~rivals[i]), most(rivals, rest));
            }
        }
        return Long.bitCount(left);
    }

    private static boolean clash(Dialogue.Choice one, Dialogue.Choice other) {
        return one.when().stream().anyMatch(a -> other.when().stream().anyMatch(b -> a.subject().equals(b.subject())
                && DoubleStream.of(0, 1, a.value() - 1, a.value(), a.value() + 1, b.value() - 1, b.value(), b.value() + 1)
                        .noneMatch(v -> a.holds(x -> v) && b.holds(x -> v))));
    }

    /** Nodes from which the end can be reached. */
    private static Set<String> ending(Dialogue d) {
        Set<String> out = new HashSet<>();
        boolean more = true;
        while (more) {
            more = false;
            for (Dialogue.Node n : d.nodes().values()) {
                if (!out.contains(n.id()) && ways(n).stream().anyMatch(w -> w.equals(Dialogue.END) || out.contains(w))) {
                    out.add(n.id());
                    more = true;
                }
            }
        }
        return out;
    }

    private void text(String where, String text, int longest) {
        if (text.isBlank()) {
            problems.add(where + ": says nothing");
        }
        if (text.length() > longest) {
            problems.add(where + ": " + text.length() + " letters do not fit: '" + text.substring(0, 30) + "...'");
        }
        Matcher m = GAP.matcher(text);
        while (m.find()) {
            if (!NAMES.contains(m.group(1)) && !scenes.places().containsKey(m.group(1))) {
                problems.add(where + ": nobody knows what {" + m.group(1) + "} stands for");
            }
        }
    }

    private void check(String where, Check c) {
        String s = c.subject();
        int colon = s.indexOf(':');
        String topic = colon < 0 ? s : s.substring(0, colon);
        String of = colon < 0 ? "" : s.substring(colon + 1);
        boolean known;
        if (colon < 0) {
            known = PLAIN.contains(s) || Check.TALENTS.contains(s);
        } else {
            known = TOPICS.containsKey(topic) && switch (topic) {
                case "flag" -> flags.contains(of);
                case "quest", "done", "failed" -> quests.contains(of);
                case "companion", "approval", "governs" -> companions.contains(of);
                case "scene" -> scenes.places().containsKey(of);
                case "item", "tale" -> !of.isEmpty();
                default -> TOPICS.get(topic).contains(of);
            };
        }
        if (!known) {
            problems.add(where + ": asks about '" + s + "', which can never be so");
        }
    }
}
