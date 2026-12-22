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
        ESCORT
    }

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
    private int left;
    private boolean ready;

    /**
     * @param id where, when and which, unique within a campaign
     * @param kind kind of work
     * @param from settlement that offers it
     * @param to settlement to reach, or for {@link Kind#CLEAR} the position of the hideout among the points of interest
     * @param good good to deliver; empty otherwise
     * @param units units to deliver, or outlaws to beat
     * @param who whom to escort; empty otherwise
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
     * @param units units to deliver, or outlaws to beat
     * @param who whom to escort; empty otherwise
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

    /** @return settlement to reach, or the hideout */
    public int to() {
        return to;
    }

    /** @return good to deliver; empty for other work */
    public String good() {
        return good;
    }

    /** @return units to deliver, or outlaws to beat */
    public int units() {
        return units;
    }

    /** @return whom to escort; empty for other work */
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

    /** @return outlaws still to beat */
    public int left() {
        return left;
    }

    /** @return whether the work is done and the pay waits */
    public boolean isReady() {
        return ready;
    }

    /**
     * An outlaw of the band fell.
     *
     * @return whether that finished the job
     */
    public boolean fallen() {
        if (kind != Kind.CLEAR || ready) {
            return false;
        }
        left = Math.max(0, left - 1);
        ready = left == 0;
        return ready;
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
        return kind == Kind.CLEAR ? from : to;
    }
}
