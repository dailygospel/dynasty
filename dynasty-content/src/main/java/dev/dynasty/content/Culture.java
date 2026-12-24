package dev.dynasty.content;

import dev.dynasty.core.id.DynastyId;
import java.util.List;
import java.util.Map;

/**
 * A culture: identity, homeland preference, temperament and naming language.
 *
 * @param id stable id
 * @param name display name
 * @param colour map colour, 0xRRGGBB
 * @param preferredTerrain homeland weight per terrain; missing means 0
 * @param traitWeights extra weight per trait when rolling lords; missing means 0
 * @param muster of every so many soldiers, how many are of each kind when a lord calls everybody up; missing means none
 * @param kingdomPatterns realm name patterns using {@code {place}} and {@code {clan}}
 * @param names name lists
 */
public record Culture(DynastyId id, String name, int colour, Map<Terrain, Double> preferredTerrain,
                      Map<Trait, Double> traitWeights, Map<TroopKind, Double> muster, List<String> kingdomPatterns, Names names) {
    /** Defensive copies. Look maps up by key only: {@code Map.copyOf} has no stable iteration order. */
    public Culture {
        preferredTerrain = Map.copyOf(preferredTerrain);
        traitWeights = Map.copyOf(traitWeights);
        muster = Map.copyOf(muster);
        kingdomPatterns = List.copyOf(kingdomPatterns);
    }

    /**
     * Name lists. Clan and place names are a prefix joined to a suffix.
     *
     * @param male given names of the noble houses
     * @param female given names of the noble houses
     * @param folkMale given names of everybody else
     * @param folkFemale given names of everybody else
     * @param bynames last names of everybody else
     * @param clanPrefixes clan name starts
     * @param clanSuffixes clan name ends
     * @param placePrefixes place name starts
     * @param placeSuffixes place name ends
     * @param regionPatterns region name patterns using {@code {place}}
     */
    public record Names(List<String> male, List<String> female, List<String> folkMale, List<String> folkFemale, List<String> bynames,
                        List<String> clanPrefixes, List<String> clanSuffixes, List<String> placePrefixes, List<String> placeSuffixes, List<String> regionPatterns) {
        /** Defensive copies. */
        public Names {
            male = List.copyOf(male);
            female = List.copyOf(female);
            folkMale = List.copyOf(folkMale);
            folkFemale = List.copyOf(folkFemale);
            bynames = List.copyOf(bynames);
            clanPrefixes = List.copyOf(clanPrefixes);
            clanSuffixes = List.copyOf(clanSuffixes);
            placePrefixes = List.copyOf(placePrefixes);
            placeSuffixes = List.copyOf(placeSuffixes);
            regionPatterns = List.copyOf(regionPatterns);
        }
    }
}
