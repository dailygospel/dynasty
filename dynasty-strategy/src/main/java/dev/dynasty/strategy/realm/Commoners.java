package dev.dynasty.strategy.realm;

import dev.dynasty.content.Culture;
import dev.dynasty.core.random.RandomStreams;
import dev.dynasty.strategy.id.SettlementId;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Names for everybody who is not of a noble house. They are dealt like cards rather than drawn, so that no two people of
 * a culture share a full name, and a given name only comes round again once all the others have been dealt.
 */
public final class Commoners {
    /** Names set aside per settlement and sex. It is prime, so that every settlement starts at another given name. */
    public static final int EACH = 31;

    private final List<String> men;
    private final List<String> women;
    private final List<String> bynames;

    /**
     * @param culture whose names
     * @param streams the campaign's randomness; the same campaign always deals the same names
     */
    public Commoners(Culture culture, RandomStreams streams) {
        SplittableRandom rng = streams.stream("people/names/" + culture.id().path());
        men = shuffled(culture.names().folkMale(), rng);
        women = shuffled(culture.names().folkFemale(), rng);
        bynames = shuffled(culture.names().bynames(), rng);
    }

    private static List<String> shuffled(List<String> list, SplittableRandom rng) {
        List<String> out = new ArrayList<>(list);
        for (int i = out.size() - 1; i > 0; i--) {
            out.set(i, out.set(rng.nextInt(i + 1), out.get(i)));
        }
        return out;
    }

    /**
     * @param home where they live
     * @param woman whether it is a woman
     * @param number which of the men or women there, from 0 to {@link #EACH} - 1
     * @return given name and last name
     */
    public String of(SettlementId home, boolean woman, int number) {
        List<String> given = woman ? women : men;
        int card = home.value() * EACH + number;
        int g = card % given.size();
        // Each round through the given names moves every one of them on to its next last name.
        return given.get(g) + " " + bynames.get((g + card / given.size()) % bynames.size());
    }

    /**
     * @param culture whose names
     * @param woman whether it is a woman
     * @param rng randomness
     * @return the name of somebody passing through
     */
    public static String stranger(Culture culture, boolean woman, SplittableRandom rng) {
        return Names.pick(woman ? culture.names().folkFemale() : culture.names().folkMale(), rng) + " " + Names.pick(culture.names().bynames(), rng);
    }
}
