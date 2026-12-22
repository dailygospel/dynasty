package dev.dynasty.strategy.realm;

import dev.dynasty.content.Culture;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

/** Draws unique names in a culture's language. */
public final class Names {
    private final Set<String> used = new HashSet<>();

    /** @param taken names that must not be drawn again */
    public Names(Collection<String> taken) {
        used.addAll(taken);
    }

    static <T> T pick(List<T> list, SplittableRandom rng) {
        return list.get(rng.nextInt(list.size()));
    }

    /**
     * @param c culture
     * @param rng randomness
     * @return a new place name
     */
    public String place(Culture c, SplittableRandom rng) {
        return unique(c.names().placePrefixes(), c.names().placeSuffixes(), rng);
    }

    String clan(Culture c, SplittableRandom rng) {
        return unique(c.names().clanPrefixes(), c.names().clanSuffixes(), rng);
    }

    private String unique(List<String> prefixes, List<String> suffixes, SplittableRandom rng) {
        for (int i = 0; i < 400; i++) {
            String name = join(pick(prefixes, rng), pick(suffixes, rng));
            if (used.add(name)) {
                return name;
            }
        }
        for (String p : prefixes) {
            for (String s : suffixes) {
                if (used.add(join(p, s))) {
                    return join(p, s);
                }
            }
        }
        String base = join(pick(prefixes, rng), pick(suffixes, rng));
        for (int i = 2;; i++) {
            if (used.add(base + " " + i)) {
                return base + " " + i;
            }
        }
    }

    /** Joins two parts, dropping a doubled letter or clashing vowel at the seam. */
    static String join(String a, String b) {
        char x = a.charAt(a.length() - 1);
        char y = b.charAt(0);
        boolean vowels = "aeiou".indexOf(x) >= 0 && "aeiou".indexOf(y) >= 0;
        return x == y || vowels ? a + b.substring(1) : a + b;
    }

    static String realm(Culture c, String place, String clan, Collection<String> taken, SplittableRandom rng) {
        int start = rng.nextInt(c.kingdomPatterns().size());
        String name = "";
        for (int i = 0; i < c.kingdomPatterns().size(); i++) {
            name = c.kingdomPatterns().get((start + i) % c.kingdomPatterns().size()).replace("{place}", place)
                    .replace("{clan}", clan);
            if (!taken.contains(name)) {
                break;
            }
        }
        return name;
    }
}
