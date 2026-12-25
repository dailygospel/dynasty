package dev.dynasty.strategy.realm;

import dev.dynasty.strategy.economy.MoneySupply;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.war.Aftermath;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.war.War;
import dev.dynasty.strategy.war.Scars;
import dev.dynasty.strategy.war.Siege;
import dev.dynasty.strategy.diplomacy.Envoy;
import dev.dynasty.strategy.magic.Ritual;
import dev.dynasty.strategy.diplomacy.Treaty;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The mutable container behind {@link StateView}. Values are immutable records and maps are sorted, so iteration order
 * never depends on hashing and a snapshot is a cheap shallow copy. Only simulation systems may hold one.
 */
public final class WorldState implements StateView {
    private static final int REMEMBERED = 12;

    private long day;
    private final TreeMap<KingdomId, Kingdom> kingdoms = new TreeMap<>();
    private final TreeMap<ClanId, Clan> clans = new TreeMap<>();
    private final TreeMap<LordId, Lord> lords = new TreeMap<>();
    private final TreeSet<LordId> living = new TreeSet<>();
    private final TreeMap<SettlementId, Settlement> settlements = new TreeMap<>();
    private final TreeMap<KingdomPair, Double> relations = new TreeMap<>();
    private final TreeMap<LordId, Party> parties = new TreeMap<>();
    private final TreeMap<Integer, OutlawBand> outlaws = new TreeMap<>();
    private final TreeMap<KingdomPair, War> wars = new TreeMap<>();
    private final TreeMap<Integer, Host> hosts = new TreeMap<>();
    private final TreeMap<Integer, Battle> battles = new TreeMap<>();
    private final TreeMap<SettlementId, Estate> estates = new TreeMap<>();
    private final TreeMap<SettlementId, Siege> sieges = new TreeMap<>();
    private final TreeMap<SettlementId, Scars> scars = new TreeMap<>();
    private final TreeMap<KingdomId, Double> weariness = new TreeMap<>();
    private final List<Treaty> treaties = new ArrayList<>();
    private final TreeMap<KingdomId, SortedMap<String, String>> laws = new TreeMap<>();
    private final List<Envoy> envoys = new ArrayList<>();
    private final TreeMap<ClanId, Double> aether = new TreeMap<>();
    private final List<Ritual> rituals = new ArrayList<>();
    private final List<Aftermath> aftermaths = new ArrayList<>();
    private int raised;
    private final List<ChronicleEntry> chronicle = new ArrayList<>();
    private MoneySupply money = new MoneySupply(0, 0);

    /**
     * @param day current day
     */
    public WorldState(long day) {
        this.day = day;
    }

    /** @return an independent copy */
    public WorldState copy() {
        WorldState c = new WorldState(day);
        c.kingdoms.putAll(kingdoms);
        c.clans.putAll(clans);
        c.lords.putAll(lords);
        c.living.addAll(living);
        c.settlements.putAll(settlements);
        c.relations.putAll(relations);
        c.parties.putAll(parties);
        c.outlaws.putAll(outlaws);
        c.wars.putAll(wars);
        c.hosts.putAll(hosts);
        c.battles.putAll(battles);
        c.estates.putAll(estates);
        c.sieges.putAll(sieges);
        c.scars.putAll(scars);
        c.weariness.putAll(weariness);
        c.treaties.addAll(treaties);
        c.laws.putAll(laws);
        c.envoys.addAll(envoys);
        c.aether.putAll(aether);
        c.rituals.addAll(rituals);
        c.aftermaths.addAll(aftermaths);
        c.raised = raised;
        c.chronicle.addAll(chronicle);
        c.money = money;
        return c;
    }

    @Override
    public long day() {
        return day;
    }

    /** @param newDay current day */
    public void setDay(long newDay) {
        day = newDay;
    }

    @Override
    public SortedMap<KingdomId, Kingdom> kingdoms() {
        return Collections.unmodifiableSortedMap(kingdoms);
    }

    @Override
    public SortedMap<ClanId, Clan> clans() {
        return Collections.unmodifiableSortedMap(clans);
    }

    @Override
    public SortedMap<LordId, Lord> lords() {
        return Collections.unmodifiableSortedMap(lords);
    }

    @Override
    public SortedSet<LordId> living() {
        return Collections.unmodifiableSortedSet(living);
    }

    @Override
    public SortedMap<SettlementId, Settlement> settlements() {
        return Collections.unmodifiableSortedMap(settlements);
    }

    @Override
    public SortedMap<KingdomPair, Double> relations() {
        return Collections.unmodifiableSortedMap(relations);
    }

    @Override
    public SortedMap<LordId, Party> parties() {
        return Collections.unmodifiableSortedMap(parties);
    }

    @Override
    public SortedMap<Integer, OutlawBand> outlaws() {
        return Collections.unmodifiableSortedMap(outlaws);
    }

    @Override
    public SortedMap<KingdomPair, War> wars() {
        return Collections.unmodifiableSortedMap(wars);
    }

    @Override
    public SortedMap<Integer, Host> hosts() {
        return Collections.unmodifiableSortedMap(hosts);
    }

    @Override
    public SortedMap<Integer, Battle> battles() {
        return Collections.unmodifiableSortedMap(battles);
    }

    @Override
    public SortedMap<SettlementId, Estate> estates() {
        return Collections.unmodifiableSortedMap(estates);
    }

    @Override
    public SortedMap<SettlementId, Siege> sieges() {
        return Collections.unmodifiableSortedMap(sieges);
    }

    @Override
    public SortedMap<SettlementId, Scars> scars() {
        return Collections.unmodifiableSortedMap(scars);
    }

    @Override
    public SortedMap<KingdomId, Double> weariness() {
        return Collections.unmodifiableSortedMap(weariness);
    }

    @Override
    public List<Treaty> treaties() {
        return Collections.unmodifiableList(treaties);
    }

    @Override
    public List<Aftermath> aftermaths() {
        return Collections.unmodifiableList(aftermaths);
    }

    @Override
    public MoneySupply money() {
        return money;
    }

    @Override
    public List<ChronicleEntry> chronicle() {
        return Collections.unmodifiableList(chronicle);
    }

    /** @param k kingdom to add or replace */
    public void put(Kingdom k) {
        kingdoms.put(k.id(), k);
    }

    /** @param c clan to add or replace */
    public void put(Clan c) {
        clans.put(c.id(), c);
    }

    /** @param l lord to add or replace */
    public void put(Lord l) {
        lords.put(l.id(), l);
        if (l.alive()) {
            living.add(l.id());
        } else {
            living.remove(l.id());
        }
    }

    /** @param s settlement to add or replace */
    public void put(Settlement s) {
        settlements.put(s.id(), s);
    }

    /** @param p party to add or replace */
    public void put(Party p) {
        parties.put(p.leader(), p);
    }

    /** @param leader whose party goes home for good */
    public void disband(LordId leader) {
        parties.remove(leader);
    }

    /** @param b band to add or replace */
    public void put(OutlawBand b) {
        outlaws.put(b.hideout(), b);
    }

    /** @param w war to add or replace */
    public void put(War w) {
        wars.put(w.pair(), w);
    }

    /** @param pair two crowns that have nothing against each other any more */
    public void end(KingdomPair pair) {
        wars.remove(pair);
    }

    /** @param h host to add or replace */
    public void put(Host h) {
        hosts.put(h.id(), h);
        raised = Math.max(raised, h.id() + 1);
    }

    /** @param id host that goes home for good */
    public void disbandHost(int id) {
        hosts.remove(id);
    }

    /** @param b battle to add or replace */
    public void put(Battle b) {
        battles.put(b.id(), b);
        raised = Math.max(raised, b.id() + 1);
    }

    /** @param id battle that is over, or will not be fought */
    public void endBattle(int id) {
        battles.remove(id);
    }

    /** @param e estate to add or replace */
    public void put(Estate e) {
        estates.put(e.settlement(), e);
    }

    /** @param id settlement where nothing is left */
    public void abandon(SettlementId id) {
        estates.remove(id);
    }

    /** @param s siege to add or replace */
    public void put(Siege s) {
        sieges.put(s.at(), s);
    }

    /** @param at place whose siege is over */
    public void lift(SettlementId at) {
        sieges.remove(at);
    }

    /** @param s damage to add or replace; forgotten once nothing is left to be done */
    public void put(Scars s) {
        if (s.left() > 0) {
            scars.put(s.at(), s);
        } else {
            scars.remove(s.at());
        }
    }

    /**
     * @param k a kingdom
     * @param tired how tired of war it is, 0 for not at all
     */
    public void tire(KingdomId k, double tired) {
        if (tired > 0.005) {
            weariness.put(k, Math.min(2, tired));
        } else {
            weariness.remove(k);
        }
    }

    @Override
    public SortedMap<KingdomId, SortedMap<String, String>> laws() {
        return Collections.unmodifiableSortedMap(laws);
    }

    @Override
    public SortedMap<ClanId, Double> aether() {
        return Collections.unmodifiableSortedMap(aether);
    }

    @Override
    public List<Ritual> rituals() {
        return Collections.unmodifiableList(rituals);
    }

    /**
     * @param c a house
     * @param amount aether it has from now on
     */
    public void keepAether(ClanId c, double amount) {
        if (amount > 0) {
            aether.put(c, amount);
        } else {
            aether.remove(c);
        }
    }

    /** @param r ritual somebody has begun */
    public void hold(Ritual r) {
        rituals.add(r);
    }

    /** @param r ritual that is over */
    public void release(Ritual r) {
        rituals.remove(r);
    }

    @Override
    public List<Envoy> envoys() {
        return Collections.unmodifiableList(envoys);
    }

    /**
     * @param k a kingdom
     * @param subject what a law is about
     * @param law which; empty for old custom
     */
    public void enact(KingdomId k, String subject, String law) {
        TreeMap<String, String> now = new TreeMap<>(laws.getOrDefault(k, Collections.emptySortedMap()));
        if (law.isEmpty()) {
            now.remove(subject);
        } else {
            now.put(subject, law);
        }
        if (now.isEmpty()) {
            laws.remove(k);
        } else {
            laws.put(k, Collections.unmodifiableSortedMap(now));
        }
    }

    /** @param e somebody who waits for an answer; an earlier envoy with the same offer goes home */
    public void send(Envoy e) {
        dismiss(e);
        envoys.add(e);
    }

    /** @param e an envoy who has their answer, or waits no longer */
    public void dismiss(Envoy e) {
        envoys.removeIf(o -> o.from().equals(e.from()) && o.to().equals(e.to()) && o.what() == e.what());
    }

    /** @param t treaty; it takes the place of an earlier one of its kind between the same two */
    public void seal(Treaty t) {
        treaties.removeIf(o -> o.pair().equals(t.pair()) && o.kind() == t.kind());
        treaties.add(t);
    }

    /** @param t treaty that no longer holds */
    public void tear(Treaty t) {
        treaties.remove(t);
    }

    /** @param a battle to be talked about for a while */
    public void remember(Aftermath a) {
        aftermaths.add(a);
        if (aftermaths.size() > REMEMBERED) {
            aftermaths.removeFirst();
        }
    }

    /** @return a number no host has had */
    public int nextHost() {
        return raised++;
    }

    /** @return a number no battle has had */
    public int nextBattle() {
        return raised++;
    }

    /** @return the number the next host or battle gets */
    public int raised() {
        return raised;
    }

    /** @param next the number the next host or battle gets */
    public void setRaised(int next) {
        raised = next;
    }

    /** @param m new ledger */
    public void setMoney(MoneySupply m) {
        money = m;
    }

    /** @param e event to record */
    public void record(ChronicleEntry e) {
        chronicle.add(e);
    }

    /** @param entries events to record */
    public void recordAll(Collection<ChronicleEntry> entries) {
        chronicle.addAll(entries);
    }

    /** @param size number of oldest entries to keep; later ones are dropped */
    public void forgetAfter(int size) {
        chronicle.subList(size, chronicle.size()).clear();
    }

    /**
     * Moves a relation, clamped to -100..100.
     *
     * @param pair kingdoms
     * @param delta change
     */
    public void changeRelation(KingdomPair pair, double delta) {
        relations.merge(pair, Math.clamp(delta, -100, 100), (a, b) -> Math.clamp(a + b, -100, 100));
    }

    /** @param factor multiplies every relation, easing old grudges and friendships */
    public void easeRelations(double factor) {
        relations.replaceAll((k, v) -> v * factor);
    }

    KingdomId nextKingdom() {
        return new KingdomId(kingdoms.isEmpty() ? 0 : kingdoms.lastKey().value() + 1);
    }

    ClanId nextClan() {
        return new ClanId(clans.isEmpty() ? 0 : clans.lastKey().value() + 1);
    }

    LordId nextLord() {
        return new LordId(lords.isEmpty() ? 0 : lords.lastKey().value() + 1);
    }
}
