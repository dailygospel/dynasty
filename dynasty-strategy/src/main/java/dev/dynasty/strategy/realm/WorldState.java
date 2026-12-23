package dev.dynasty.strategy.realm;

import dev.dynasty.strategy.economy.MoneySupply;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Party;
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
    private long day;
    private final TreeMap<KingdomId, Kingdom> kingdoms = new TreeMap<>();
    private final TreeMap<ClanId, Clan> clans = new TreeMap<>();
    private final TreeMap<LordId, Lord> lords = new TreeMap<>();
    private final TreeSet<LordId> living = new TreeSet<>();
    private final TreeMap<SettlementId, Settlement> settlements = new TreeMap<>();
    private final TreeMap<KingdomPair, Double> relations = new TreeMap<>();
    private final TreeMap<LordId, Party> parties = new TreeMap<>();
    private final TreeMap<Integer, OutlawBand> outlaws = new TreeMap<>();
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
