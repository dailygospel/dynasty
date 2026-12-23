package dev.dynasty.rpg.company;

/** Somebody who walks with the player. Mutable, as saved. */
public final class Follower {
    private final int id;
    private final String name;
    private String kind;
    private final int look;
    private final boolean companion;
    private int experience;
    private double health;
    private int unpaid;

    /**
     * @param id number within the company
     * @param name display name
     * @param kind troop or companion id
     * @param look appearance number
     * @param companion whether this is a companion with a story rather than a hired soldier
     */
    public Follower(int id, String name, String kind, int look, boolean companion) {
        this.id = id;
        this.name = name;
        this.kind = kind;
        this.look = look;
        this.companion = companion;
        this.health = 1;
    }

    /** @return number within the company */
    public int id() {
        return id;
    }

    /** @return display name */
    public String name() {
        return name;
    }

    /** @return troop or companion id */
    public String kind() {
        return kind;
    }

    /** @return appearance number */
    public int look() {
        return look;
    }

    /** @return whether this is a companion with a story */
    public boolean isCompanion() {
        return companion;
    }

    /** @return points gathered towards the next rank */
    public int experience() {
        return experience;
    }

    /** @param points points gathered in a fight */
    public void learn(int points) {
        experience += points;
    }

    /** @return share of full health, 0 to 1; 0 means knocked out */
    public double health() {
        return health;
    }

    /** @param share share of full health */
    public void setHealth(double share) {
        health = Math.clamp(share, 0.0, 1.0);
    }

    /** @return days without pay */
    public int unpaid() {
        return unpaid;
    }

    void setUnpaid(int days) {
        unpaid = days;
    }

    void become(String next) {
        kind = next;
        experience = 0;
    }
}
