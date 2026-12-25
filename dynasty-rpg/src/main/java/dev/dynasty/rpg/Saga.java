package dev.dynasty.rpg;

import dev.dynasty.rpg.character.Meal;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.company.Company;
import dev.dynasty.rpg.company.Mount;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.rpg.crime.Rap;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.standing.Standing;
import dev.dynasty.rpg.story.QuestLog;
import dev.dynasty.rpg.work.Contract;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** One player's part in a campaign. Changed on the server only; saved with the rest of the world. */
public final class Saga {
    /** Pack weight everybody can carry. */
    public static final int CARRY = 30;
    /** Days until somebody who was not convinced will listen again. */
    public static final int PATIENCE = 5;
    /** Contracts one can have at a time. */
    public static final int CONTRACTS = 3;

    private Sheet sheet;
    private final QuestLog quests = new QuestLog();
    private final Company company = new Company();
    private final Set<String> flags = new TreeSet<>();
    private final Map<String, Integer> pack = new TreeMap<>();
    private final List<Contract> contracts = new ArrayList<>();
    private final Set<String> taken = new TreeSet<>();
    private final Standing standing = new Standing();
    private final Map<String, Integer> approval = new TreeMap<>();
    private final Map<String, Long> tried = new TreeMap<>();
    private final Chronicle chronicle = new Chronicle();
    private long paidDay = -1;
    private double mana = -1;
    private Mount horse;
    private final List<Mount> stabled = new ArrayList<>();
    private String meal;
    private long mealEnds;
    private final Rap rap = new Rap();
    /** Pieces of work done with one's own hands on {@link #toilDay}, by skill. */
    private final Map<String, Integer> toiled = new TreeMap<>();
    private long toilDay = -1;

    /** @return the wanderer; empty until the player has made one */
    public Optional<Sheet> sheet() {
        return Optional.ofNullable(sheet);
    }

    /**
     * @param made the wanderer
     * @throws IllegalStateException if there is one already
     */
    public void begin(Sheet made) {
        if (sheet != null) {
            throw new IllegalStateException("This saga has begun");
        }
        sheet = made;
        mana = made.maxMana();
    }

    /** @return stories */
    public QuestLog quests() {
        return quests;
    }

    /** @return people who walk with the player */
    public Company company() {
        return company;
    }

    /** @return what stories remember */
    public Set<String> flags() {
        return flags;
    }

    /** @return trade goods carried, by path */
    public Map<String, Integer> pack() {
        return java.util.Collections.unmodifiableMap(pack);
    }

    /**
     * @param good good
     * @param change units added, or taken if negative
     * @return whether that was possible; if not, nothing changed
     */
    public boolean load(String good, int change) {
        int now = pack.getOrDefault(good, 0) + change;
        if (now < 0) {
            return false;
        }
        if (now == 0) {
            pack.remove(good);
        } else {
            pack.put(good, now);
        }
        return true;
    }

    /**
     * @param rules content
     * @return weight of the pack
     */
    public int weight(RpgContent rules) {
        return pack.entrySet().stream().mapToInt(e -> e.getValue() * rules.goods().getOrDefault(e.getKey(), 1)).sum();
    }

    /** @return weight the player and company can carry */
    public int capacity() {
        int might = sheet == null ? 0 : 3 * (sheet.get(dev.dynasty.rpg.character.Attribute.MIGHT) - 3);
        return CARRY + might + 8 * company.people().size();
    }

    /** @return work taken on */
    public List<Contract> contracts() {
        return java.util.Collections.unmodifiableList(contracts);
    }

    /**
     * @param c contract
     * @return whether it can be taken: there is room, and it was not taken before
     */
    public boolean accept(Contract c) {
        return contracts.size() < CONTRACTS && taken.add(c.id()) && contracts.add(c);
    }

    /**
     * @param id contract id
     * @return whether it was ever taken
     */
    public boolean took(String id) {
        return taken.contains(id);
    }

    /**
     * What is still to be bought for a delivery. Goods promised to somebody count for nobody else.
     *
     * @param c delivery, taken on or not
     * @param here settlement the player is in, whose people are served first; -1 if in none
     * @return units missing from the pack; 0 for other work
     */
    public int lacking(Contract c, int here) {
        if (c.kind() != Contract.Kind.DELIVER) {
            return 0;
        }
        int left = pack.getOrDefault(plain(c.good()), 0);
        for (Contract o : contracts.stream().sorted(java.util.Comparator.comparing(o -> o.patron() >= 0 || o.payer() != here)).toList()) {
            if (o.id().equals(c.id())) {
                break;
            }
            if (o.kind() == Contract.Kind.DELIVER && o.good().equals(c.good())) {
                left = Math.max(0, left - o.units());
            }
        }
        return Math.max(0, c.units() - left);
    }

    /**
     * @param theirs work somebody pays for
     * @return what they can pay for now: work that is done, and goods as far as the pack holds them
     */
    public List<Contract> payable(List<Contract> theirs) {
        Map<String, Integer> left = new java.util.HashMap<>(pack);
        return theirs.stream().filter(c -> {
            if (c.kind() != Contract.Kind.DELIVER) {
                return c.isReady();
            }
            int have = left.getOrDefault(plain(c.good()), 0);
            if (have < c.units()) {
                return false;
            }
            left.put(plain(c.good()), have - c.units());
            return true;
        }).toList();
    }

    private static String plain(String good) {
        return good.substring(good.indexOf(':') + 1);
    }

    /** @param c contract that is paid, given up or overdue */
    public void close(Contract c) {
        contracts.remove(c);
    }

    /**
     * @param day today
     * @return whether wages are due, at most once a day
     */
    public boolean payday(long day) {
        if (paidDay < 0) {
            paidDay = day;
        }
        if (day <= paidDay) {
            return false;
        }
        paidDay = day;
        return true;
    }

    /** @return how crowns and lords see the player */
    public Standing standing() {
        return standing;
    }

    /** @return what the world takes the player for */
    public Rank rank() {
        return Rank.of(sheet == null ? 0 : sheet.renown(), standing.isSworn(), standing.isSeated(), standing.isCrowned());
    }

    /**
     * @param companion companion id
     * @return what they think of the player, -100 to 100; it lasts even if they part
     */
    public int approval(String companion) {
        return approval.getOrDefault(companion, CompanionProfile.STRANGER);
    }

    /**
     * @param companion companion id
     * @param change what is won or lost
     */
    public void approve(String companion, int change) {
        approval.put(companion, Math.clamp(approval(companion) + change, -Standing.MOST, Standing.MOST));
    }

    /**
     * @param attempt name of an attempt to convince somebody
     * @param today day
     * @return whether it failed so recently that it is no use trying again
     */
    public boolean isSpent(String attempt, long today) {
        Long day = tried.get(attempt);
        return day != null && today - day < PATIENCE;
    }

    /**
     * An attempt to convince somebody has failed.
     *
     * @param attempt its name
     * @param today day
     */
    public void spend(String attempt, long today) {
        tried.values().removeIf(d -> today - d >= PATIENCE);
        tried.put(attempt, today);
    }

    /**
     * @param skill smithing or enchanting
     * @param today day
     * @return pieces of work of that kind they have done today
     */
    public int toiled(Skill skill, long today) {
        return toilDay == today ? toiled.getOrDefault(skill.key(), 0) : 0;
    }

    /**
     * Notes a piece of work done.
     *
     * @param skill smithing or enchanting
     * @param today day
     */
    public void toil(Skill skill, long today) {
        if (toilDay != today) {
            toilDay = today;
            toiled.clear();
        }
        toiled.merge(skill.key(), 1, Integer::sum);
    }

    /** @return what the player has seen, done and put away */
    public Chronicle chronicle() {
        return chronicle;
    }

    /** @return the player's own horse; empty if they go on foot */
    public Optional<Mount> horse() {
        return Optional.ofNullable(horse);
    }

    /** @param now the player's own horse from now on; null for none */
    public void horse(Mount now) {
        horse = now;
    }

    /** @return the player's other horses, which wait in the stables of any town */
    public List<Mount> stabled() {
        return stabled;
    }

    /**
     * Changes horses. The one ridden until now goes to the stables, unless it is only the packhorse.
     *
     * @param now the player's own horse from now on
     */
    public void ride(Mount now) {
        if (horse != null && !horse.isHumble()) {
            stabled.add(horse);
        }
        horse = now;
    }

    /**
     * @param rules content
     * @param now game time in ticks
     * @return the meal that is still felt; empty if there is none
     */
    public Optional<Meal> meal(RpgContent rules, long now) {
        return now < mealEnds ? Optional.ofNullable(rules.meals().get(meal)) : Optional.empty();
    }

    /**
     * @param now game time in ticks
     * @return ticks for which the last meal will still be felt
     */
    public long fed(long now) {
        return meal == null ? 0 : Math.max(0, mealEnds - now);
    }

    /**
     * A better meal always goes down. The same again waits until half of the first is used up, so that nothing is wasted by
     * holding the button too long, and a lesser one until nothing is left of the better.
     *
     * @param rules content
     * @param next what is about to be eaten
     * @param now game time in ticks
     * @return whether there is room for it
     */
    public boolean hungry(RpgContent rules, Meal next, long now) {
        return meal(rules, now).map(m -> next.place() > m.place() || next.place() == m.place() && fed(now) * 2 < m.ticks()).orElse(true);
    }

    /**
     * @param eaten what was eaten; it takes the place of the meal before it
     * @param now game time in ticks
     */
    public void eat(Meal eaten, long now) {
        meal = eaten.id();
        mealEnds = now + eaten.ticks();
    }

    /**
     * Forgets the last meal.
     *
     * @return whether there was one
     */
    public boolean digest() {
        boolean was = meal != null;
        meal = null;
        mealEnds = 0;
        return was;
    }

    /** @return what the player is wanted for */
    public Rap rap() {
        return rap;
    }

    /** @return mana left */
    public double mana() {
        return mana;
    }

    /** @param left mana left from now on, up to what the character can hold */
    public void mana(double left) {
        mana = Math.clamp(left, 0.0, sheet == null ? 0 : sheet.maxMana());
    }
}
