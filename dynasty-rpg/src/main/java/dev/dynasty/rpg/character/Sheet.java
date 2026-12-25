package dev.dynasty.rpg.character;

import dev.dynasty.combat.Prowess;
import dev.dynasty.rpg.RpgContent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The wanderer: everything about them that lasts. Changed on the server only. */
public final class Sheet {
    /** Value of a skill nobody ever taught them. */
    public static final int UNTRAINED = 8;
    /** Spells on the wheel. */
    public static final int WHEEL = 8;
    /** Levels between two attribute points. */
    public static final int POINT_EVERY = 2;
    /** Beyond this level finished work counts no more than it did there, so that errands alone do not make a giant. */
    private static final int SEASONED = 20;

    private final String name;
    private final String culture;
    private final String background;
    private final int look;
    private final EnumMap<Attribute, Integer> attributes = new EnumMap<>(Attribute.class);
    private final EnumMap<Skill, Double> skills = new EnumMap<>(Skill.class);
    private final Set<String> perks = new TreeSet<>();
    private final Set<String> spells = new LinkedHashSet<>();
    private final List<String> wheel = new ArrayList<>();
    /** The spell picked from the wheel; null until one is, and in saves from before there was a choice. */
    private String ready;
    private double experience;
    private int points;
    private long purse;
    private int renown;

    /**
     * @param choice what the player chose; must be sound
     * @param rules content
     */
    public Sheet(Creation choice, RpgContent rules) {
        choice.problem(rules).ifPresent(p -> {
            throw new IllegalArgumentException("Bad " + p + " in " + choice);
        });
        Background b = rules.backgrounds().get(choice.background());
        name = choice.name();
        culture = choice.culture();
        background = b.id();
        look = choice.look();
        for (Attribute a : Attribute.values()) {
            attributes.put(a, Attribute.ORDINARY + b.attributes().getOrDefault(a, 0) + choice.spent().getOrDefault(a, 0));
        }
        for (Skill s : Skill.values()) {
            skills.put(s, (double) b.skills().getOrDefault(s, UNTRAINED));
        }
        b.spells().forEach(this::learn);
        purse = b.purse();
    }

    /** What a moment of practice led to. */
    public record Growth(Skill skill, int value, boolean node, int level) {
        /**
         * @param skill skill that rose
         * @param value its new value
         * @param node whether a perk can now be chosen
         * @param level new character level, or 0 if it did not change
         */
        public Growth {
        }
    }

    /**
     * Uses a skill.
     *
     * @param skill skill
     * @param uses how much; a clean light hit is 1
     * @return each point gained, oldest first
     */
    public List<Growth> practise(Skill skill, double uses) {
        List<Growth> out = new ArrayList<>();
        double left = uses * (0.8 + 0.07 * get(skill.governor()));
        double value = get(skill);
        while (left > 0 && value < Skill.MOST) {
            double next = Math.floor(value) + 1;
            // The whole point costs what it cost at its start, so many small steps come to the same as one great leap.
            double each = Skill.cost(Math.floor(value));
            double cost = (next - value) * each;
            if (left < cost) {
                value += left / each;
                break;
            }
            left -= cost;
            value = next;
            out.add(new Growth(skill, (int) next, next % Skill.NODE == 0, gain(next)));
        }
        skills.put(skill, Math.min(value, Skill.MOST));
        return out;
    }

    /**
     * Lives through something that teaches more than one skill.
     *
     * @param worth how much; a point in a skill is worth its new value
     * @return the new level; 0 if it did not change
     */
    public int gain(double worth) {
        int before = level();
        experience += Math.max(0, worth);
        int after = level();
        points += after / POINT_EVERY - before / POINT_EVERY;
        return after > before ? after : 0;
    }

    /**
     * Finishes something, which brings somebody new on much further than somebody who has seen it all.
     *
     * @param share part of the way from one level to the next
     * @return the new level; 0 if it did not change
     */
    public int accomplish(double share) {
        int l = Math.min(level(), SEASONED);
        return gain(share * (needed(l + 1) - needed(l)));
    }

    /**
     * Makes good for attribute points that levels did not bring when they were reached, because there used to be fewer.
     *
     * @param rules content
     */
    public void settle(RpgContent rules) {
        Background b = rules.backgrounds().get(background);
        if (b != null) {
            int spent = attributes.values().stream().mapToInt(a -> a - Attribute.ORDINARY).sum() - b.attributes().values().stream().mapToInt(a -> a).sum() - Creation.POINTS;
            points = Math.max(points, level() / POINT_EVERY - spent);
        }
    }

    /** @return character level, from 1 */
    public int level() {
        return levelAt(experience);
    }

    /**
     * @param experience sum of the values of all skill points gained, and of what else was lived through
     * @return the level that makes
     */
    public static int levelAt(double experience) {
        int level = 1;
        while (experience >= needed(level + 1)) {
            level++;
        }
        return level;
    }

    /**
     * @param level level
     * @return experience at which it is reached
     */
    public static double needed(int level) {
        int n = level - 1;
        return 50.0 * n + 12.5 * n * (n - 1);
    }

    /** @return way to the next level, 0 to 1 */
    public double progress() {
        int l = level();
        return (experience - needed(l)) / (needed(l + 1) - needed(l));
    }

    /**
     * Spends an attribute point.
     *
     * @param a attribute
     * @return whether that was possible
     */
    public boolean raise(Attribute a) {
        if (points <= 0 || get(a) >= Attribute.MOST) {
            return false;
        }
        points--;
        attributes.merge(a, 1, Integer::sum);
        return true;
    }

    /**
     * @param perk perk
     * @return whether it can be taken now
     */
    public boolean canTake(Perk perk) {
        if (perks.contains(perk.id())) {
            return false;
        }
        int have = taken(perk.skill());
        return perk.pair() == have / 2 && get(perk.skill()) >= Skill.NODE * (have + 1);
    }

    /**
     * @param perk a perk that was not taken yet
     * @return value of its skill at which it can be taken, if the other of its pair is not taken first
     */
    public int opens(Perk perk) {
        return Skill.NODE * (Math.max(taken(perk.skill()), 2 * perk.pair()) + 1);
    }

    /**
     * @param skill skill
     * @return perks taken from it
     */
    public int taken(Skill skill) {
        return (int) perks.stream().filter(p -> p.startsWith(skill.key() + "/")).count();
    }

    /**
     * @param skill skill
     * @return perks it has earned that nobody has chosen yet
     */
    public int open(Skill skill) {
        return Math.min(Skill.PERKS, (int) get(skill) / Skill.NODE) - taken(skill);
    }

    /**
     * @param perk perk
     * @return whether it was taken
     */
    public boolean take(Perk perk) {
        return canTake(perk) && perks.add(perk.id());
    }

    /**
     * Learns a spell and puts it on the wheel if there is room.
     *
     * @param spell spell id
     * @return whether it is new
     */
    public boolean learn(String spell) {
        if (!spells.add(spell)) {
            return false;
        }
        if (wheel.size() < WHEEL) {
            wheel.add(spell);
        }
        return true;
    }

    /**
     * @param slot place on the wheel
     * @param spell spell to put there; swaps places if it is there already
     */
    public void arrange(int slot, String spell) {
        if (slot < 0 || slot >= wheel.size() || !spells.contains(spell)) {
            return;
        }
        int old = wheel.indexOf(spell);
        if (old >= 0) {
            wheel.set(old, wheel.get(slot));
        } else if (wheel.get(slot).equals(ready)) {
            // What takes the place of the picked spell is picked in its stead.
            ready = spell;
        }
        wheel.set(slot, spell);
    }

    /**
     * Picks the spell that a press of the key casts from now on.
     *
     * @param spell a spell on the wheel; anything else is ignored
     */
    public void pick(String spell) {
        if (wheel.contains(spell)) {
            ready = spell;
        }
    }

    /** @return the spell that a press of the key casts: the one picked last, or else the first on the wheel; empty if there is none */
    public String ready() {
        return ready != null && wheel.contains(ready) ? ready : wheel.isEmpty() ? "" : wheel.getFirst();
    }

    /**
     * @param pence coin received, or spent if negative
     * @return whether the purse allowed it; if not, nothing changed
     */
    public boolean pay(long pence) {
        if (purse + pence < 0) {
            return false;
        }
        purse += pence;
        return true;
    }

    /** @param more renown gained, or lost if negative */
    public void renown(int more) {
        renown = Math.max(0, renown + more);
    }

    /**
     * @param rules content
     * @param boon kind of gift
     * @return sum over all perks taken
     */
    public double boon(RpgContent rules, Boon boon) {
        double sum = 0;
        for (String p : perks) {
            Perk perk = rules.perks().get(p);
            sum += perk == null ? 0 : perk.boons().getOrDefault(boon, 0.0);
        }
        return sum;
    }

    /**
     * @param rules content
     * @param boon kind of gift
     * @param skill skill
     * @return sum over the perks taken from that skill alone
     */
    public double boon(RpgContent rules, Boon boon, Skill skill) {
        double sum = 0;
        for (String p : perks) {
            Perk perk = rules.perks().get(p);
            sum += perk == null || perk.skill() != skill ? 0 : perk.boons().getOrDefault(boon, 0.0);
        }
        return sum;
    }

    /**
     * How much harder a blow lands because of when and whom it strikes.
     *
     * @param rules content
     * @param skill skill the weapon calls for
     * @param m the moment
     * @return multiplier for the harm it does
     */
    public double edge(RpgContent rules, Skill skill, Moment m) {
        double more = boon(rules, Boon.CROWD, skill) * Math.min(Moment.CROWD, Math.max(0, m.foes() - 1));
        more += m.foes() == 1 ? boon(rules, Boon.DUEL, skill) : 0;
        more += m.left() >= 1 ? boon(rules, Boon.OPENER, skill) : m.left() <= Moment.FAILING ? boon(rules, Boon.EXECUTE, skill) : 0;
        more += m.dashed() ? boon(rules, Boon.ONSLAUGHT, skill) : 0;
        more += m.distance() >= Moment.FAR ? boon(rules, Boon.LONGSHOT, skill) : m.distance() <= Moment.NEAR ? boon(rules, Boon.POINT_BLANK, skill) : 0;
        return 1 + more;
    }

    /**
     * How this person fights.
     *
     * @param rules content
     * @param weapon skill the weapon in hand calls for
     * @return changes to the ordinary rules
     */
    public Prowess prowess(RpgContent rules, Skill weapon) {
        double finesse = get(Attribute.FINESSE) - Attribute.ORDINARY;
        double trained = get(weapon) - UNTRAINED;
        double strength = weapon == Skill.ARCHERY ? finesse : get(Attribute.MIGHT) - Attribute.ORDINARY;
        return new Prowess((1 + 0.04 * strength + 0.005 * trained) * (1 + boon(rules, Boon.MASTERY, weapon)), 1 + boon(rules, Boon.HEADLONG), (1 - 0.025 * finesse) * (1 - boon(rules, Boon.THRIFT, weapon)),
                1 - boon(rules, Boon.FLOW), (1 - Math.min(0.3, 0.004 * (get(Skill.SHIELD) - UNTRAINED))) * (1 - boon(rules, Boon.BULWARK)),
                1 + boon(rules, Boon.SUNDER), boon(rules, Boon.RIPOSTE), boon(rules, Boon.REBOUND),
                1 + boon(rules, Boon.SWIFT_DRAW), (1 - Math.min(0.5, 0.006 * trained)) * (1 - boon(rules, Boon.STEADY)), 0);
    }

    /** @return health at its fullest; 100 is ordinary */
    public double maxHealth() {
        return 100 + 8 * (get(Attribute.ENDURANCE) - Attribute.ORDINARY) + 4 * (level() - 1);
    }

    /** @return mana at its fullest */
    public double maxMana() {
        return 30 + 8 * get(Attribute.INTELLECT) + 5 * get(Attribute.WILL) + 3 * (level() - 1);
    }

    /** @return mana regained per tick */
    public double manaPerTick() {
        return 0.09 + 0.018 * get(Attribute.WILL);
    }

    /** @return share by which merchants and recruiters come down */
    public double charm() {
        return 0.012 * (get(Attribute.PRESENCE) - Attribute.ORDINARY);
    }

    /**
     * @param a attribute
     * @return its value
     */
    public int get(Attribute a) {
        return attributes.get(a);
    }

    /**
     * @param s skill
     * @return its value; the fraction is the way to the next point
     */
    public double get(Skill s) {
        // Saves from before there was such a skill do not know it.
        return skills.getOrDefault(s, (double) UNTRAINED);
    }

    /** @return given name */
    public String name() {
        return name;
    }

    /** @return culture id */
    public String culture() {
        return culture;
    }

    /** @return background id */
    public String background() {
        return background;
    }

    /** @return appearance */
    public int look() {
        return look;
    }

    /** @return perks taken */
    public Set<String> perks() {
        return java.util.Collections.unmodifiableSet(perks);
    }

    /** @return spells known, in the order they were learnt */
    public Set<String> spells() {
        return java.util.Collections.unmodifiableSet(spells);
    }

    /** @return spells on the wheel */
    public List<String> wheel() {
        return java.util.Collections.unmodifiableList(wheel);
    }

    /** @return attribute points to spend */
    public int points() {
        return points;
    }

    /** @return pence carried */
    public long purse() {
        return purse;
    }

    /** @return fame */
    public int renown() {
        return renown;
    }
}
