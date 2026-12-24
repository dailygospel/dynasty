package dev.dynasty.rpg.work;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything notices can be about.
 *
 * @param all tales by the work they go with
 * @param epithets what outlaws with a price on their head are called besides their name
 */
public record Tales(Map<Contract.Kind, List<Tale>> all, List<String> epithets) {
    /** Names that every contract of any kind can fill in. */
    private static final List<String> NAMES = List.of("who", "from", "to", "good", "place");
    private static final Pattern GAP = Pattern.compile("\\{([^}]*)}");
    /** What fits on a line of the board, and beside it. */
    private static final int LONGEST_TITLE = 40;
    private static final int LONGEST_TEXT = 130;

    /**
     * Checks that no kind of work goes without a tale, and none says what cannot be filled in.
     *
     * @throws IllegalArgumentException naming the tale at fault
     */
    public Tales {
        EnumMap<Contract.Kind, List<Tale>> copy = new EnumMap<>(Contract.Kind.class);
        all.forEach((k, v) -> copy.put(k, List.copyOf(v)));
        all = java.util.Collections.unmodifiableMap(copy);
        epithets = List.copyOf(epithets);
        for (Contract.Kind k : Contract.Kind.values()) {
            List<Tale> of = all.getOrDefault(k, List.of());
            if (of.size() < 3 || k == Contract.Kind.DELIVER && of.stream().noneMatch(t -> t.goods().isEmpty())) {
                throw new IllegalArgumentException("too few tales for " + k);
            }
            if (of.stream().map(Tale::id).distinct().count() < of.size()) {
                throw new IllegalArgumentException("two tales of the same name for " + k);
            }
            for (Tale t : of) {
                boolean things = k == Contract.Kind.SEARCH || k == Contract.Kind.FORAGE;
                if (t.title().length() > LONGEST_TITLE || t.text().length() > LONGEST_TEXT || things && (t.thing().isEmpty() || t.name().isEmpty() || t.units() < 1)) {
                    throw new IllegalArgumentException(t.key() + " is too long, or about nothing");
                }
                Matcher m = GAP.matcher(t.title() + t.text());
                while (m.find()) {
                    if (!NAMES.contains(m.group(1))) {
                        throw new IllegalArgumentException(t.key() + ": nobody knows what {" + m.group(1) + "} is");
                    }
                }
            }
        }
        if (epithets.isEmpty()) {
            throw new IllegalArgumentException("outlaws need epithets");
        }
    }

    /**
     * @param c a contract
     * @return what it is about; empty for a lord's errand, or work taken before notices told a story
     */
    public Optional<Tale> of(Contract c) {
        return all.get(c.kind()).stream().filter(t -> t.id().equals(c.tale())).findFirst();
    }
}
