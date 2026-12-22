package dev.dynasty.strategy.realm;

import dev.dynasty.content.Trait;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.LordId;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;

/**
 * A noble, living or dead. The dead are kept: they are the family tree.
 *
 * <p>Days count from campaign start, so anyone born before it has a negative birth day.
 *
 * @param id id
 * @param name given name
 * @param regnal number among same-named rulers of the realm, 0 if never a ruler
 * @param female sex
 * @param culture culture
 * @param clan current clan; marriage can change it
 * @param father father, if known
 * @param mother mother, if known
 * @param spouse living spouse, or the last one
 * @param birthDay day of birth
 * @param deathDay day of death, empty while alive
 * @param traits personality
 * @param skills abilities
 */
public record Lord(LordId id, String name, int regnal, boolean female, DynastyId culture, ClanId clan,
                   Optional<LordId> father, Optional<LordId> mother, Optional<LordId> spouse, long birthDay,
                   OptionalLong deathDay, Set<Trait> traits, Skills skills) {
    /** Age at which a noble may rule, marry and lead. */
    public static final int ADULT = 18;

    /** Defensive copy with stable order. */
    public Lord {
        traits = java.util.Collections.unmodifiableSet(new TreeSet<>(traits));
    }

    /** @return whether alive */
    public boolean alive() {
        return deathDay.isEmpty();
    }

    /**
     * @param day a day
     * @return age in whole years on that day, or at death if earlier
     */
    public int ageOn(long day) {
        return (int) Math.floorDiv(Math.min(day, deathDay.orElse(day)) - birthDay, (long) CampaignDate.DAYS_PER_YEAR);
    }

    /** @return name with regnal number, e.g. {@code Aldric II} */
    public String styledName() {
        return regnal > 1 ? name + " " + roman(regnal) : name;
    }

    Lord withSpouse(LordId s) {
        return new Lord(id, name, regnal, female, culture, clan, father, mother, Optional.of(s), birthDay, deathDay, traits, skills);
    }

    Lord withClan(ClanId c) {
        return new Lord(id, name, regnal, female, culture, c, father, mother, spouse, birthDay, deathDay, traits, skills);
    }

    Lord withRegnal(int n) {
        return new Lord(id, name, n, female, culture, clan, father, mother, spouse, birthDay, deathDay, traits, skills);
    }

    Lord died(long day) {
        return new Lord(id, name, regnal, female, culture, clan, father, mother, spouse, birthDay, OptionalLong.of(day), traits, skills);
    }

    private static String roman(int n) {
        String[] tens = {"", "X", "XX", "XXX", "XL", "L"};
        String[] ones = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};
        return n < 60 ? tens[n / 10] + ones[n % 10] : Integer.toString(n);
    }
}
