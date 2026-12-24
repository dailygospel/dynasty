package dev.dynasty.rpg.work;

/** Paid work taken from a notice board. Mutable, as saved. */
public final class Contract {
    /** Kinds of work. */
    public enum Kind {
        /** Beat the outlaws in a hideout. */
        CLEAR,
        /** Bring goods to another settlement. */
        DELIVER,
        /** See somebody safely to another settlement. */
        ESCORT,
        /** Find an outlaw with a price on their head, and bring them in or not. */
        BOUNTY,
        /** Kill the wolves that trouble a settlement. */
        HUNT,
        /** Find something that was lost in the wilds. */
        SEARCH,
        /** Put a letter into somebody's hand, the sooner the better. */
        LETTER,
        /** Gather what grows in the wilds. */
        FORAGE,
        /** Free somebody from outlaws and bring them home. */
        RESCUE,
        /** Guard a settlement for a night. */
        WATCH;

        /** @return name in files */
        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Days that count as quick for a letter: the day it was taken and the next. */
    private static final int QUICK = 1;
    /** Days there are to deliver a letter at all. */
    static final int LETTER_DAYS = 4;

    private final String id;
    private final Kind kind;
    private final int from;
    private final int to;
    private final String good;
    private final int units;
    private final String who;
    private final long pay;
    private final int renown;
    private final long due;
    /** Missing in saves from before lords had errands. */
    private final Integer patron;
    /** Missing for lords' errands, and in saves from before notices told a story. */
    private String tale;
    /** Missing where nobody gets in the way. */
    private Integer band;
    private int left;
    private boolean ready;

    /**
     * @param id where, when and which, unique within a campaign
     * @param kind kind of work
     * @param from settlement that offers it
     * @param to settlement to reach, or for {@link Kind#CLEAR} the position of the hideout among the points of interest
     * @param good good to deliver; empty otherwise
     * @param units units to deliver, outlaws or wolves to beat, or things to find
     * @param who whom to escort, to free or to catch; empty otherwise
     * @param pay pence
     * @param renown renown
     * @param due last day
     */
    public Contract(String id, Kind kind, int from, int to, String good, int units, String who, long pay, int renown, long due) {
        this(id, kind, from, to, good, units, who, pay, renown, due, -1);
    }

    /**
     * @param id where, when and which, unique within a campaign
     * @param kind kind of work
     * @param from settlement it is about
     * @param to settlement to reach, or for {@link Kind#CLEAR} the position of the hideout among the points of interest
     * @param good good to deliver; empty otherwise
     * @param units units to deliver, outlaws or wolves to beat, or things to find
     * @param who whom to escort, to free or to catch; empty otherwise
     * @param pay pence
     * @param renown renown
     * @param due last day
     * @param patron house whose head asked for it and pays for it; -1 for work from a board
     */
    Contract(String id, Kind kind, int from, int to, String good, int units, String who, long pay, int renown, long due, int patron) {
        this.id = id;
        this.kind = kind;
        this.from = from;
        this.to = to;
        this.good = good;
        this.units = units;
        this.who = who;
        this.pay = pay;
        this.renown = renown;
        this.due = due;
        this.patron = patron;
        this.left = kind == Kind.DELIVER ? 0 : units;
    }

    /**
     * @param about name of the tale on the notice
     * @param outlaws how many outlaws get in the way
     * @return this contract
     */
    Contract about(String about, int outlaws) {
        tale = about;
        band = outlaws;
        return this;
    }

    /** @return name of the {@link Tale} on the notice; empty if there is none */
    public String tale() {
        return tale == null ? "" : tale;
    }

    /** @return outlaws who get in the way, besides those the work itself is about */
    public int band() {
        return band == null ? 0 : band;
    }

    /** @return unique name */
    public String id() {
        return id;
    }

    /** @return kind of work */
    public Kind kind() {
        return kind;
    }

    /** @return settlement that offers it */
    public int from() {
        return from;
    }

    /** @return settlement to reach, or the hideout; for work around home, home itself */
    public int to() {
        return to;
    }

    /** @return good to deliver; empty for other work */
    public String good() {
        return good;
    }

    /** @return units to deliver, outlaws or wolves to beat, or things to find */
    public int units() {
        return units;
    }

    /** @return whom to escort, to free or to catch; empty for other work */
    public String who() {
        return who;
    }

    /** @return pence */
    public long pay() {
        return pay;
    }

    /** @return renown */
    public int renown() {
        return renown;
    }

    /** @return last day */
    public long due() {
        return due;
    }

    /**
     * @param day today
     * @return whether a letter that arrives today was quick
     */
    public boolean isQuick(long day) {
        return kind == Kind.LETTER && day <= due - LETTER_DAYS + QUICK;
    }

    /**
     * @param day today
     * @return pence for somebody who is done today: half as much again for a quick letter
     */
    public long pay(long day) {
        return isQuick(day) ? pay * 3 / 2 : pay;
    }

    /**
     * @return outlaws or wolves still to beat, or things still to find; 0 for {@link Kind#RESCUE} once they are free, and for
     * {@link Kind#ESCORT} once those who were lying in wait have come
     */
    public int left() {
        return left;
    }

    /** @return whether the work is done and the pay waits */
    public boolean isReady() {
        return ready;
    }

    /**
     * An outlaw of the band fell, or a wolf of the pack, or one of the things was found.
     *
     * @return whether that finished the job
     */
    public boolean fallen() {
        if (ready || kind == Kind.DELIVER || kind == Kind.ESCORT || kind == Kind.LETTER || kind == Kind.RESCUE) {
            return false;
        }
        left = Math.max(0, left - 1);
        ready = left == 0;
        return ready;
    }

    /** The first half is over and the rest of the way remains: a prisoner is free, or an ambush has been sprung. */
    public void halfway() {
        if (kind == Kind.RESCUE || kind == Kind.ESCORT) {
            left = 0;
        }
    }

    /** @return whether somebody walks with the player because of it just now */
    public boolean hasGuest() {
        return !ready && (kind == Kind.ESCORT || kind == Kind.RESCUE && left == 0);
    }

    /** The camp turned out to be empty, or somebody else did the work: the job is done all the same. */
    public void done() {
        left = 0;
        ready = true;
    }

    /** @return house whose head asked for it and pays for it, wherever they are; -1 for work from a board */
    public int patron() {
        return patron == null ? -1 : patron;
    }

    /** @return settlement where the work is paid, if it came from a board */
    public int payer() {
        return kind == Kind.DELIVER || kind == Kind.ESCORT || kind == Kind.LETTER ? to : from;
    }
}
