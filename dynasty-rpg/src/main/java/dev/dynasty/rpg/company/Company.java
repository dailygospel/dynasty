package dev.dynasty.rpg.company;

import dev.dynasty.rpg.character.Sheet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The people who walk with the player. Changed on the server only. */
public final class Company {
    /** Hired soldiers a wanderer can lead. */
    public static final int MOST = 4;
    /** Days soldiers wait for their pay before they walk away. */
    public static final int PATIENCE = 3;

    /** What the company was told to do. */
    public enum Order {
        /** Stay close and fight whoever fights the player. */
        FOLLOW,
        /** Hold this ground. */
        HOLD,
        /** Seek out every enemy in sight. */
        CHARGE
    }

    private final List<Follower> people = new ArrayList<>();
    private Order order = Order.FOLLOW;
    private int next;

    /** @return everyone, in the order they joined */
    public List<Follower> people() {
        return java.util.Collections.unmodifiableList(people);
    }

    /** @return the standing order */
    public Order order() {
        return order == null ? Order.FOLLOW : order;
    }

    /** @param next new order */
    public void order(Order next) {
        order = next;
    }

    /** @return hired soldiers */
    public long soldiers() {
        return people.stream().filter(f -> !f.isCompanion()).count();
    }

    /**
     * @param id number
     * @return that follower
     */
    public Optional<Follower> find(int id) {
        return people.stream().filter(f -> f.id() == id).findFirst();
    }

    /**
     * Hires a soldier, if there is room and coin.
     *
     * @param troop kind
     * @param name display name
     * @param look appearance number
     * @param price pence asked
     * @param sheet who pays
     * @return the recruit
     */
    public Optional<Follower> hire(Troop troop, String name, int look, long price, Sheet sheet) {
        if (soldiers() >= MOST || !sheet.pay(-price)) {
            return Optional.empty();
        }
        Follower f = new Follower(next++, name, troop.id(), look, false);
        people.add(f);
        return Optional.of(f);
    }

    /**
     * @param kind companion id
     * @param name display name
     * @param look appearance number
     * @return the companion
     */
    public Follower join(String kind, String name, int look) {
        Follower f = new Follower(next++, name, kind, look, true);
        people.add(f);
        return f;
    }

    /** @param id number of whoever leaves or falls */
    public void leave(int id) {
        people.removeIf(f -> f.id() == id);
    }

    /**
     * @param f follower
     * @param troops every kind there is
     * @return the rank they are ready for, if any
     */
    public static Optional<Troop> ready(Follower f, Map<String, Troop> troops) {
        Troop t = troops.get(f.kind());
        return f.isCompanion() || t == null || t.next().isEmpty() || f.experience() < t.experience() ? Optional.empty()
                : Optional.of(troops.get(t.next()));
    }

    /**
     * Promotes a soldier.
     *
     * @param f soldier
     * @param troops every kind there is
     * @param sheet who pays
     * @return whether it happened
     */
    public boolean promote(Follower f, Map<String, Troop> troops, Sheet sheet) {
        Optional<Troop> to = ready(f, troops);
        if (to.isEmpty() || !sheet.pay(-troops.get(f.kind()).promotion())) {
            return false;
        }
        f.become(to.get().id());
        return true;
    }

    /**
     * @param troops every kind there is
     * @return pence the company costs per day
     */
    public long wages(Map<String, Troop> troops) {
        return people.stream().filter(f -> !f.isCompanion()).mapToLong(f -> troops.get(f.kind()).wage()).sum();
    }

    /**
     * Pay day. Whoever goes without for too long leaves.
     *
     * @param troops every kind there is
     * @param sheet who pays
     * @return those who left
     */
    public List<Follower> payday(Map<String, Troop> troops, Sheet sheet) {
        List<Follower> gone = new ArrayList<>();
        for (Follower f : List.copyOf(people)) {
            if (f.isCompanion()) {
                continue;
            }
            if (sheet.pay(-troops.get(f.kind()).wage())) {
                f.setUnpaid(0);
            } else {
                f.setUnpaid(f.unpaid() + 1);
                if (f.unpaid() >= PATIENCE) {
                    people.remove(f);
                    gone.add(f);
                }
            }
        }
        return gone;
    }
}
