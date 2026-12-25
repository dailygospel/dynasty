package dev.dynasty.strategy.realm;

import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.Trait;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * The life of noble houses: births, marriages, deaths, succession, and houses rising and dying out. History generation
 * and the live campaign share these rules, so a family tree never changes character at year one.
 */
public final class Houses {
    private static final int YEAR = CampaignDate.DAYS_PER_YEAR;

    private final GameContent content;
    private final WorldState state;
    private final Names names;

    /**
     * @param content content
     * @param state state to change
     */
    public Houses(GameContent content, WorldState state) {
        this.content = content;
        this.state = state;
        List<String> taken = new ArrayList<>();
        state.clans().values().forEach(c -> taken.add(c.name()));
        state.settlements().values().forEach(s -> taken.add(s.name()));
        this.names = new Names(taken);
    }

    /** @return name source shared with the rest of world generation */
    public Names names() {
        return names;
    }

    /**
     * Lives through the birthdays that fall on the state's current day.
     *
     * @param rng randomness for this day
     */
    public void birthdays(SplittableRandom rng) {
        for (LordId id : List.copyOf(state.living())) {
            if (Math.floorMod(state.lords().get(id).birthDay() - state.day(), YEAR) == 0 && !played(id)) {
                liveYear(id, rng);
            }
        }
    }

    /** Whoever is played lives by what the player does, not by the dice. */
    private boolean played(LordId id) {
        return state.clans().get(state.lords().get(id).clan()).player();
    }

    /** One year of one noble's life: they may die, wed or bear a child. */
    void liveYear(LordId id, SplittableRandom rng) {
        Lord l = state.lords().get(id);
        if (!l.alive()) {
            return;
        }
        int age = l.ageOn(state.day());
        double risk = age < 4 ? 0.02 : 0.004 + 0.00011 * StrictMath.exp(0.092 * age);
        if (rng.nextDouble() < risk) {
            die(id, rng);
            return;
        }
        if (age >= Lord.ADULT && age <= 45 && !married(l) && rng.nextDouble() < 0.4) {
            wed(l, rng);
        }
        l = state.lords().get(id);
        if (l.female() && age >= Lord.ADULT && age <= 42 && married(l)) {
            int size = state.members(l.clan()).size();
            double room = Math.clamp(1.5 - size / 9.0, 0.08, 1.25);
            if (rng.nextDouble() < 0.30 * room) {
                Lord father = state.lords().get(l.spouse().orElseThrow());
                Lord child = child(father, l, state.day(), rng);
                state.put(child);
                Kingdom k = state.kingdoms().get(state.clans().get(l.clan()).kingdom());
                if (k.ruler().equals(l.id()) || k.ruler().equals(father.id())) {
                    record(ChronicleKind.HEIR_BORN, child.name(), k.name());
                }
            }
        }
    }

    private boolean married(Lord l) {
        return l.spouse().isPresent() && state.lords().get(l.spouse().get()).alive();
    }

    private void wed(Lord l, SplittableRandom rng) {
        Clan clan = state.clans().get(l.clan());
        Lord best = null;
        double bestScore = 0;
        for (LordId oid : state.living()) {
            Lord o = state.lords().get(oid);
            int age = o.ageOn(state.day());
            if (o.female() == l.female() || o.clan().equals(l.clan()) || age < Lord.ADULT || age > 45
                    || Math.abs(age - l.ageOn(state.day())) > 12 || married(o) || related(l, o)
                    || leads(l) && leads(o) || played(oid)) {
                continue;
            }
            Clan other = state.clans().get(o.clan());
            double score = 1 + rng.nextDouble() - Math.abs(clan.renown() - other.renown()) / 700.0;
            if (other.kingdom().equals(clan.kingdom())) {
                score += 0.35;
            } else {
                score += state.relations().getOrDefault(KingdomPair.of(clan.kingdom(), other.kingdom()), 0.0) / 120;
            }
            if (score > bestScore) {
                bestScore = score;
                best = o;
            }
        }
        if (best == null) {
            return;
        }
        Clan other = state.clans().get(best.clan());
        // The spouse from the lesser house joins the greater one, but whoever leads a house stays with it.
        boolean bestJoins = leads(l) || !leads(best) && clan.renown() >= other.renown();
        ClanId home = bestJoins ? l.clan() : best.clan();
        state.put(l.withSpouse(best.id()).withClan(home));
        state.put(best.withSpouse(l.id()).withClan(home));
        if (!clan.kingdom().equals(other.kingdom())) {
            boolean royal = royal(clan) && royal(other);
            state.changeRelation(KingdomPair.of(clan.kingdom(), other.kingdom()), royal ? 25 : 5);
            if (royal) {
                record(ChronicleKind.ROYAL_MARRIAGE, l.name(), realm(clan), best.name(), realm(other));
            }
        }
    }

    private boolean leads(Lord l) {
        return state.clans().get(l.clan()).head().equals(l.id());
    }

    private boolean royal(Clan c) {
        return state.kingdoms().get(c.kingdom()).rulingClan().equals(c.id());
    }

    private String realm(Clan c) {
        return state.kingdoms().get(c.kingdom()).name();
    }

    private static boolean related(Lord a, Lord b) {
        return a.father().isPresent() && a.father().equals(b.father())
                || a.mother().isPresent() && a.mother().equals(b.mother())
                || a.father().equals(Optional.of(b.id())) || a.mother().equals(Optional.of(b.id()))
                || b.father().equals(Optional.of(a.id())) || b.mother().equals(Optional.of(a.id()));
    }

    /** Ends a life and settles everything that depended on it. */
    void die(LordId id, SplittableRandom rng) {
        Lord l = state.lords().get(id).died(state.day());
        state.put(l);
        Clan clan = state.clans().get(l.clan());
        Kingdom k = state.kingdoms().get(clan.kingdom());
        boolean ruled = k.ruler().equals(id) && !k.fallen();
        if (ruled) {
            record(ChronicleKind.RULER_DIED, l.styledName(), k.name(), Integer.toString(l.ageOn(state.day())));
        }
        if (!clan.head().equals(id)) {
            return;
        }
        Optional<Lord> heir = heir(l);
        if (heir.isPresent()) {
            state.put(clan.withHead(heir.get().id()));
            if (ruled) {
                crown(k.id(), clan.id());
            }
        } else {
            endHouse(clan, ruled, rng);
        }
    }

    /** Eldest line first: children, then their children, then siblings, then the youngest adult of the house. */
    Optional<Lord> heir(Lord dead) {
        Lord line = descend(dead, dead.clan(), 0);
        if (line == null && (dead.father().isPresent() || dead.mother().isPresent())) {
            line = state.living().stream().map(state.lords()::get)
                    .filter(o -> o.clan().equals(dead.clan()) && sibling(o, dead))
                    .min(Comparator.comparingLong(Lord::birthDay).thenComparing(Lord::id)).orElse(null);
        }
        if (line == null) {
            line = state.members(dead.clan()).stream()
                    .min(Comparator.comparing((Lord o) -> o.ageOn(state.day()) < Lord.ADULT)
                            .thenComparing(Comparator.comparingLong(Lord::birthDay).reversed()).thenComparing(Lord::id))
                    .orElse(null);
        }
        return Optional.ofNullable(line);
    }

    private static boolean sibling(Lord a, Lord b) {
        return a.father().isPresent() && a.father().equals(b.father())
                || a.mother().isPresent() && a.mother().equals(b.mother());
    }

    private Lord descend(Lord parent, ClanId clan, int depth) {
        if (depth > 3) {
            return null;
        }
        List<Lord> children = new ArrayList<>();
        Optional<LordId> pid = Optional.of(parent.id());
        for (Lord o : state.lords().tailMap(parent.id()).values()) {
            if (o.father().equals(pid) || o.mother().equals(pid)) {
                children.add(o);
            }
        }
        children.sort(Comparator.comparingLong(Lord::birthDay).thenComparing(Lord::id));
        for (Lord c : children) {
            if (c.alive() && c.clan().equals(clan)) {
                return c;
            }
            Lord line = c.alive() ? null : descend(c, clan, depth + 1);
            if (line != null) {
                return line;
            }
        }
        return null;
    }

    /** Seats the head of a clan on a throne. */
    void crown(KingdomId kid, ClanId cid) {
        Kingdom k = state.kingdoms().get(kid);
        Lord l = state.lords().get(state.clans().get(cid).head());
        if (l.regnal() == 0) {
            int before = (int) state.lords().values().stream().filter(o -> o.regnal() > 0 && o.name().equals(l.name())
                    && state.clans().get(o.clan()).kingdom().equals(kid)).count();
            state.put(l.withRegnal(before + 1));
        }
        state.put(k.withRuler(cid, l.id()));
        record(ChronicleKind.RULER_SUCCEEDED, state.lords().get(l.id()).styledName(), k.name());
    }

    private void endHouse(Clan clan, boolean ruled, SplittableRandom rng) {
        Kingdom k = state.kingdoms().get(clan.kingdom());
        long coin = clan.treasury();
        state.put(clan.ended());
        record(ChronicleKind.CLAN_EXTINCT, clan.name(), k.name());
        if (ruled) {
            Clan next = state.clansOf(k.id()).stream().filter(c -> !c.player())
                    .max(Comparator.comparingInt(Clan::renown).thenComparing(Clan::id, Comparator.reverseOrder()))
                    .orElseGet(() -> raise(k.id(), rng));
            record(ChronicleKind.THRONE_PASSED, next.name(), k.name());
            crown(k.id(), next.id());
        }
        ClanId royal = state.kingdoms().get(k.id()).rulingClan();
        state.holdings(clan.id()).forEach(s -> state.put(s.withOwner(royal)));
        Clan heirs = state.clans().get(royal);
        state.put(heirs.withTreasury(heirs.treasury() + coin));
        grantToNewHouse(k.id(), rng);
    }

    /** A crown that holds too much land raises a new house and enfeoffs it. */
    void grantToNewHouse(KingdomId kid, SplittableRandom rng) {
        Kingdom k = state.kingdoms().get(kid);
        List<Settlement> land = new ArrayList<>(state.holdings(k.rulingClan()));
        // Whoever plays gives their land away themselves.
        if (land.size() < 4 || state.isPlayed(kid)) {
            return;
        }
        land.removeIf(s -> s.id().equals(k.capital()));
        land.sort(Comparator.comparingInt((Settlement s) -> s.type().weight()).reversed().thenComparing(Settlement::id));
        Clan c = raise(kid, rng);
        for (int i = 0; i < land.size() / 2; i++) {
            state.put(land.get(i * 2).withOwner(c.id()));
        }
    }

    Clan raise(KingdomId kid, SplittableRandom rng) {
        Kingdom k = state.kingdoms().get(kid);
        Clan c = found(content.culture(k.culture()), kid, 40 + rng.nextInt(80), rng);
        record(ChronicleKind.CLAN_RAISED, c.name(), k.name());
        return c;
    }

    /** Creates a house with a founding couple and their children. */
    Clan found(Culture culture, KingdomId kingdom, int renown, SplittableRandom rng) {
        ClanId cid = state.nextClan();
        long now = state.day();
        LordId headId = state.nextLord();
        boolean female = rng.nextInt(3) == 0;
        Lord head = founder(headId, culture, cid, female, now - (30 + rng.nextInt(20)) * (long) YEAR - rng.nextInt(YEAR), rng);
        LordId spouseId = new LordId(headId.value() + 1);
        long bride = Math.max(head.birthDay() - 4L * YEAR, Math.min(head.birthDay() + rng.nextInt(8 * YEAR), now - 22L * YEAR));
        Lord spouse = founder(spouseId, culture, cid, !female, bride, rng);
        state.put(head.withSpouse(spouseId));
        state.put(spouse.withSpouse(headId));
        Clan c = new Clan(cid, names.clan(culture, rng), culture.id(), kingdom, headId, 0, renown, false, false);
        state.put(c);
        long birth = Math.max(head.birthDay(), spouse.birthDay()) + 20L * YEAR;
        for (int i = rng.nextInt(2, 5); i > 0; i--) {
            birth += rng.nextInt(YEAR, 4 * YEAR);
            if (birth < now) {
                Lord father = state.lords().get(female ? spouseId : headId);
                Lord mother = state.lords().get(female ? headId : spouseId);
                state.put(child(father, mother, birth, rng));
            }
        }
        return c;
    }

    private Lord founder(LordId id, Culture c, ClanId clan, boolean female, long birth, SplittableRandom rng) {
        Skills s = new Skills(skill(9, rng), skill(9, rng), skill(9, rng), skill(9, rng));
        return new Lord(id, given(c, female, clan, rng), 0, female, c.id(), clan, Optional.empty(), Optional.empty(),
                Optional.empty(), birth, OptionalLong.empty(), traits(c, List.of(), rng), s);
    }

    private Lord child(Lord father, Lord mother, long birth, SplittableRandom rng) {
        Clan clan = state.clans().get(mother.clan());
        Culture c = content.culture(clan.culture());
        boolean female = rng.nextBoolean();
        Skills f = father.skills();
        Skills m = mother.skills();
        Skills s = new Skills(skill((f.martial() + m.martial()) / 2, rng), skill((f.stewardship() + m.stewardship()) / 2, rng),
                skill((f.diplomacy() + m.diplomacy()) / 2, rng), skill((f.learning() + m.learning()) / 2, rng));
        List<Trait> inherited = new ArrayList<>(father.traits());
        inherited.addAll(mother.traits());
        return new Lord(state.nextLord(), given(c, female, clan.id(), rng), 0, female, c.id(), clan.id(),
                Optional.of(father.id()), Optional.of(mother.id()), Optional.empty(), birth, OptionalLong.empty(),
                traits(c, inherited, rng), s);
    }

    /** Pulls towards the average, so gifted lines do not climb to the cap over centuries. */
    private static int skill(int parents, SplittableRandom rng) {
        double mean = 9 + (parents - 9) * 0.6;
        return (int) Math.clamp(Math.round(mean + (rng.nextDouble() + rng.nextDouble() - 1) * 8), 0L, 20L);
    }

    private String given(Culture c, boolean female, ClanId clan, SplittableRandom rng) {
        List<String> list = female ? c.names().female() : c.names().male();
        String name = Names.pick(list, rng);
        for (int i = 0; i < 4; i++) {
            String tryName = name;
            if (state.members(clan).stream().noneMatch(l -> l.name().equals(tryName))) {
                break;
            }
            name = Names.pick(list, rng);
        }
        return name;
    }

    private static Set<Trait> traits(Culture c, List<Trait> inherited, SplittableRandom rng) {
        Set<Trait> out = EnumSet.noneOf(Trait.class);
        for (int n = 0; n < 2; n++) {
            double[] w = new double[Trait.values().length];
            double sum = 0;
            for (Trait t : Trait.values()) {
                if (out.stream().noneMatch(t::conflictsWith)) {
                    w[t.ordinal()] = 1 + c.traitWeights().getOrDefault(t, 0.0) + (inherited.contains(t) ? 2.5 : 0);
                    sum += w[t.ordinal()];
                }
            }
            double r = rng.nextDouble() * sum;
            for (Trait t : Trait.values()) {
                r -= w[t.ordinal()];
                if (r < 0 && w[t.ordinal()] > 0) {
                    out.add(t);
                    break;
                }
            }
        }
        return out;
    }

    /**
     * Somebody without a name founds a house and swears it to a crown.
     *
     * @param given their name
     * @param female sex
     * @param house name of the house
     * @param culture where they come from
     * @param kingdom crown they swear to
     * @return the new house
     */
    public Clan swear(String given, boolean female, String house, Culture culture, KingdomId kingdom) {
        ClanId cid = state.nextClan();
        LordId id = state.nextLord();
        state.put(new Lord(id, given, 0, female, culture.id(), cid, Optional.empty(), Optional.empty(), Optional.empty(), state.day() - 24L * YEAR,
                OptionalLong.empty(), Set.of(), new Skills(9, 9, 9, 9)));
        Clan c = new Clan(cid, house, culture.id(), kingdom, id, 0, 10, false, true);
        state.put(c);
        record(ChronicleKind.FEALTY_SWORN, given, house, state.kingdoms().get(kingdom).name());
        return c;
    }

    /**
     * A house breaks its oath and swears another. What it held of its old crown goes back to that crown.
     *
     * @param id house
     * @param kingdom new crown
     */
    public void defect(ClanId id, KingdomId kingdom) {
        Clan c = state.clans().get(id);
        Kingdom old = state.kingdoms().get(c.kingdom());
        state.holdings(id).forEach(s -> state.put(s.withOwner(old.rulingClan())));
        record(ChronicleKind.FEALTY_BROKEN, c.name(), old.name());
        state.put(c.withKingdom(kingdom));
        record(ChronicleKind.FEALTY_SWORN, state.lords().get(c.head()).name(), c.name(), state.kingdoms().get(kingdom).name());
    }

    /**
     * Enfeoffs a house of the same realm.
     *
     * @param id settlement
     * @param to new holder
     */
    public void enfeoff(SettlementId id, ClanId to) {
        transfer(id, to);
        record(ChronicleKind.FIEF_GRANTED, state.settlements().get(id).name(), state.clans().get(to).name());
    }

    /**
     * @param k a kingdom
     * @return the house of it that a new fief does most for; never one that is played, which has to ask, unless it wears the crown and gives the land out itself
     */
    public ClanId leastLanded(KingdomId k) {
        if (state.isPlayed(k)) {
            return state.kingdoms().get(k).rulingClan();
        }
        return state.clansOf(k).stream().filter(c -> !c.player()).min(Comparator.comparingInt((Clan c) -> weight(state.holdings(c.id())))
                .thenComparing(Clan::renown, Comparator.reverseOrder()).thenComparing(Clan::id)).orElseThrow().id();
    }

    /**
     * The conqueror takes the last lands and the treasury, and the surviving houses bend the knee.
     *
     * @param loser realm that ends
     * @param winner realm that is left
     */
    public void annex(KingdomId loser, KingdomId winner) {
        state.clansOf(loser).forEach(c -> state.put(c.withKingdom(winner).withRenown(c.renown() - 60)));
        Kingdom old = state.kingdoms().get(loser);
        Kingdom to = state.kingdoms().get(winner);
        state.put(to.withTreasury(to.treasury() + old.treasury()));
        state.put(old.ended());
        record(ChronicleKind.KINGDOM_DESTROYED, old.name(), to.name());
    }

    /**
     * @param land holdings
     * @return their total political weight
     */
    public static int weight(List<Settlement> land) {
        return land.stream().map(Settlement::type).mapToInt(SettlementType::weight).sum();
    }

    /**
     * Moves a settlement to another clan, and the capital with it if the old realm lost its seat.
     *
     * @param id settlement
     * @param to new owner
     */
    public void transfer(SettlementId id, ClanId to) {
        Settlement s = state.settlements().get(id);
        KingdomId from = state.kingdomOf(s);
        state.put(s.withOwner(to));
        reseat(from);
    }

    /** Moves the capital to the greatest remaining holding if the realm no longer holds it. */
    void reseat(KingdomId kid) {
        Kingdom k = state.kingdoms().get(kid);
        List<Settlement> land = state.holdings(kid);
        if (!land.isEmpty() && land.stream().noneMatch(s -> s.id().equals(k.capital()))) {
            Settlement seat = land.stream()
                    .min(Comparator.comparingInt((Settlement s) -> -s.type().weight())
                            .thenComparing(s -> !s.owner().equals(k.rulingClan())).thenComparing(Settlement::id))
                    .orElseThrow();
            state.put(k.withCapital(seat.id()));
        }
    }

    void record(ChronicleKind kind, String... args) {
        state.record(new ChronicleEntry(state.day(), kind, List.of(args)));
    }
}
