package dev.dynasty.combat;

import dev.dynasty.combat.anim.Clip;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * One fighter's side of a fight: takes wishes (press, release, guard, dodge), decides tick by tick what comes of them, and
 * answers strikes. It knows nothing of positions, health or Minecraft.
 *
 * <p>Wishes that come a little early are remembered for {@link #BUFFER} ticks, so that a player who presses just before the
 * end of a swing is not ignored.
 */
public final class Fighter {
    /** Full stamina of an ordinary fighter. */
    public static final double STAMINA = 100;
    /** Ticks an early wish is remembered. */
    public static final int BUFFER = 6;
    /** Ticks the attack must be held to become a heavy one. */
    public static final int HOLD = 4;
    /** Longest a heavy attack can be held back. */
    public static final int MAX_CHARGE = 24;
    /** Ticks after raising the guard in which a strike is turned perfectly. */
    public static final int PERFECT = 5;
    /** Ticks a dash takes. */
    public static final int DODGE = 9;
    /** Blocks a dash covers. */
    public static final double DODGE_DISTANCE = 3.2;
    /** Ticks to a full draw. */
    public static final int FULL_DRAW = 22;

    static final double DODGE_COST = 28;
    /** Ticks a dash keeps the breath away on top of any other effort: a leap in armour is felt. */
    private static final int WINDED = 10;
    /** Stamina a tick of running costs: a rested fighter in plain clothes runs for a good quarter of a minute. */
    static final double RUN_COST = 0.3;
    private static final int DODGE_SAFE_FROM = 1;
    private static final int DODGE_SAFE_TO = 6;
    /** A guard must have been down this long to be able to turn a strike: no fluttering. */
    private static final int GUARD_REST = 8;
    private static final int STAGGER = 15;
    private static final int HEAVY_STAGGER = 22;
    private static final int REEL = 36;
    private static final int LOOSE = 9;
    private static final int MIN_DRAW = 6;
    /** Breath an arrow costs: eight in a row and one has to rest. */
    private static final double LOOSED = 13;
    private static final int STEADY = 50;
    private static final double REGEN = 1.35;
    private static final int REGEN_DELAY = 14;
    private static final double RECOVERED = 50;
    /** Ticks after a perfect block in which the answer counts as one. */
    private static final int RIPOSTE = 50;
    private static final int POISE_DELAY = 60;

    private final FightRules rules;
    private Loadout loadout;
    private Prowess prowess = Prowess.ORDINARY;
    private int turned = 1000;
    private boolean chained;
    private double drawing;
    private final List<FightEvent> events = new ArrayList<>();
    private final Set<Object> struck = new HashSet<>();

    private double stamina = STAMINA;
    private boolean exhausted;
    private boolean running;
    private int sinceEffort = 1000;
    private double poise;
    private int sinceBattered = 1000;
    private int steadfast;

    private Act act = Act.READY;
    private int tick;
    private int length;
    private Move move;
    private int step;
    private int held;
    private boolean rebuffed;
    private Direction direction = Direction.NONE;
    private Direction dodging = Direction.NONE;

    private boolean pressing;
    private boolean guardWanted;
    private boolean guardSharp;
    private int guardDown = 1000;
    private boolean guardFresh;
    private int buffered = -1;
    private int bufferedDodge = -1;
    private Direction bufferedDirection = Direction.NONE;
    private int bufferedCast = -1;
    private Casting nextCast;
    private Casting casting;
    private int idle;
    private int serial;

    /**
     * @param rules clips every fighter shares
     * @param loadout what the fighter holds and wears
     */
    public Fighter(FightRules rules, Loadout loadout) {
        this.rules = rules;
        this.loadout = loadout;
        this.poise = loadout.armour().poise();
    }

    // ---- wishes

    /**
     * The attack button goes down.
     *
     * @param towards where the fighter is moving
     */
    public void press(Direction towards) {
        pressing = true;
        buffered = BUFFER;
        bufferedDodge = -1;
        bufferedDirection = towards;
    }

    /** The attack button comes up. */
    public void release() {
        pressing = false;
    }

    /** @param wanted whether the guard should be up whenever possible */
    public void guard(boolean wanted) {
        guard(wanted, true);
    }

    /**
     * @param wanted whether the guard should be up whenever possible
     * @param sharp whether it may turn a strike perfectly if it comes up at the last moment; players always hope so
     */
    public void guard(boolean wanted, boolean sharp) {
        guardWanted = wanted;
        guardSharp = sharp;
    }

    /** @param towards where to dash; none means back */
    public void dodge(Direction towards) {
        bufferedDodge = BUFFER;
        buffered = -1;
        dodging = towards == Direction.NONE ? Direction.BACK : towards;
    }

    /** @param now whether the fighter runs as fast as their legs carry them; whoever is out of breath cannot */
    public void run(boolean now) {
        running = now;
    }

    /**
     * Gives back some breath.
     *
     * @param amount points of stamina
     */
    public void refresh(double amount) {
        stamina = Math.min(most(), stamina + amount);
    }

    /**
     * Wishes to cast a spell. Whether there is mana for it is the caller's concern.
     *
     * @param spell which
     */
    public void cast(Casting spell) {
        nextCast = spell;
        bufferedCast = BUFFER;
        buffered = -1;
    }

    /**
     * Changes equipment. Whatever was going on is dropped.
     *
     * @param next new loadout
     */
    public void equip(Loadout next) {
        if (next.equals(loadout)) {
            return;
        }
        boolean sameWeapon = next.weapon().equals(loadout.weapon());
        poise = Math.min(poise, next.armour().poise());
        loadout = next;
        if (!sameWeapon && act != Act.STAGGER && act != Act.REEL) {
            pressing = false;
            buffered = -1;
            bufferedCast = -1;
            begin(Act.READY, 0);
        }
    }

    /** @param next how skill and gifts bend the rules for this fighter */
    public void prowess(Prowess next) {
        prowess = next;
        stamina = Math.min(stamina, most());
    }

    /** @return how skill and gifts bend the rules for this fighter */
    public Prowess prowess() {
        return prowess;
    }

    // ---- time

    /** Lets a tick pass. */
    public void tick() {
        tick++;
        idle++;
        buffered--;
        bufferedDodge--;
        bufferedCast--;
        steadfast--;
        turned++;
        recover();
        switch (act) {
            case READY, GUARD -> free();
            case STRIKE -> strike();
            case DRAW -> draw();
            case CAST -> shape();
            case DODGE, LOOSE, STAGGER, REEL -> {
                if (tick >= length) {
                    begin(Act.READY, 0);
                    free();
                }
            }
        }
    }

    private void recover() {
        sinceEffort++;
        sinceBattered++;
        if (running && !exhausted && act != Act.DODGE) {
            // Never cuts short the rest that something harder calls for.
            int rest = Math.min(sinceEffort, 0);
            spend(RUN_COST * prowess.effort());
            sinceEffort = rest;
        }
        if (sinceEffort > REGEN_DELAY && act != Act.STRIKE && act != Act.DRAW) {
            stamina = Math.min(most(), stamina + REGEN * (act == Act.GUARD ? 0.35 : 1) * (exhausted ? 0.8 : 1));
        }
        if (exhausted && stamina >= RECOVERED) {
            exhausted = false;
        }
        if (sinceBattered > POISE_DELAY) {
            poise = loadout.armour().poise();
        }
    }

    /** Decides what to do next when nothing else is going on. */
    private void free() {
        if (tryDodge() || tryCast() || tryAttack()) {
            return;
        }
        boolean up = guardWanted && loadout.guard().isPresent();
        if (up && act != Act.GUARD) {
            guardFresh = guardSharp && guardDown >= GUARD_REST;
            begin(Act.GUARD, 0);
        } else if (!up && act == Act.GUARD) {
            begin(Act.READY, 0);
        }
        guardDown = act == Act.GUARD ? 0 : guardDown + 1;
        if (idle > 30) {
            step = 0;
        }
    }

    private boolean tryDodge() {
        if (bufferedDodge < 0 || exhausted) {
            return false;
        }
        bufferedDodge = -1;
        spend(DODGE_COST * prowess.effort());
        sinceEffort = -WINDED;
        begin(Act.DODGE, DODGE);
        return true;
    }

    private boolean tryCast() {
        if (bufferedCast < 0) {
            return false;
        }
        bufferedCast = -1;
        idle = 0;
        guardDown++;
        step = 0;
        casting = nextCast;
        begin(Act.CAST, casting.length());
        return true;
    }

    private void shape() {
        // Until the spell has left the hand one can still dash away and lose it.
        if (tick < casting.release() && tryDodge()) {
            return;
        }
        if (tick == casting.release()) {
            events.add(new FightEvent.Cast(casting));
        }
        if (tick >= length || tick > casting.release() + 3 && (guardWanted || buffered >= 0 || bufferedDodge >= 0 || bufferedCast >= 0)) {
            begin(Act.READY, 0);
            free();
        }
    }

    private boolean tryAttack() {
        if (buffered < 0 || exhausted) {
            return false;
        }
        buffered = -1;
        idle = 0;
        guardDown++;
        direction = bufferedDirection;
        held = 0;
        if (loadout.weapon().type() == WeaponClass.BOW) {
            begin(Act.DRAW, 0);
        } else {
            chained = step > 0;
            start(loadout.weapon().moves().light(direction, step));
            step++;
        }
        return true;
    }

    private void start(Move next) {
        move = next;
        struck.clear();
        rebuffed = false;
        begin(Act.STRIKE, next.length());
    }

    private void strike() {
        idle = 0;
        guardDown++;
        if (!move.heavy() && pressing && tick == HOLD) {
            step = 0;
            start(loadout.weapon().moves().heavy());
            return;
        }
        if (move.heavy() && tick == move.chargeTick() + 1 && held == 0) {
            events.add(new FightEvent.WoundUp(move));
        }
        // The clip waits at its charge marker for as long as the button stays down.
        if (move.heavy() && pressing && tick == move.chargeTick() + 1 && held < MAX_CHARGE) {
            held++;
            tick--;
            return;
        }
        if (tick == move.activeStart()) {
            spend(move.stamina() * prowess.effort() * (chained && !move.heavy() ? prowess.flow() : 1));
            events.add(new FightEvent.Swung(move));
        }
        int free = rebuffed ? length : move.comboTick();
        if (tick >= free && (tryDodge() || tryCast() || tryAttack())) {
            return;
        }
        if (tick >= length || tick >= free && guardWanted) {
            begin(Act.READY, 0);
            free();
        }
    }

    private void draw() {
        drawing += prowess.draw();
        if (guardWanted || exhausted) {
            pressing = false;
            begin(Act.READY, 0);
            return;
        }
        if (tick > FULL_DRAW + 10) {
            spend(0.45);
        }
        if (!pressing && drawing >= MIN_DRAW) {
            double power = drawn();
            events.add(new FightEvent.Loosed(power, spread()));
            spend(LOOSED * prowess.effort());
            begin(Act.LOOSE, LOOSE);
        }
    }

    /** @return how far the bow is drawn, 0 to 1 */
    public double drawn() {
        return act == Act.DRAW ? Math.min(1, drawing / FULL_DRAW) : 0;
    }

    /** @return degrees an arrow loosed now may stray: best for a moment after the full draw, worse once the arm tires */
    public double spread() {
        double draw = drawn();
        double tired = Math.clamp((tick - STEADY) / 40.0, 0, 1);
        return 0.35 + (7 * (1 - draw) * (1 - draw) + 3 * tired) * prowess.stray();
    }

    private void begin(Act next, int ticks) {
        act = next;
        serial++;
        tick = 0;
        drawing = 0;
        length = ticks;
        if (next != Act.STRIKE) {
            move = null;
        }
        events.add(new FightEvent.Began(next));
    }

    private void spend(double amount) {
        sinceEffort = 0;
        stamina = Math.max(0, stamina - amount);
        if (stamina <= 0 && !exhausted) {
            exhausted = true;
            events.add(new FightEvent.Exhausted());
        }
    }

    // ---- strikes

    /**
     * Claims a victim for the current swing.
     *
     * @param victim anything with an identity
     * @return whether this swing has not struck it before
     */
    public boolean claim(Object victim) {
        return act == Act.STRIKE && struck.add(victim);
    }

    /**
     * What the current swing does to whoever it meets.
     *
     * @param angle degrees between where the victim faces and where the attacker stands
     * @return the blow
     * @throws IllegalStateException outside a swing
     */
    public Blow blow(double angle) {
        if (!isCutting()) {
            throw new IllegalStateException("The blade is not swinging");
        }
        double charge = 1 + 0.35 * charge();
        double harm = charge * prowess.harm() * (move.heavy() ? prowess.heavy() : 1) * (isRiposte() ? 1 + prowess.riposte() : 1);
        return new Blow(move.damage(loadout.weapon()).scaled(harm), move.poiseDamage() * charge, move.guardDamage() * charge * prowess.sunder(),
                move.heavy(), false, angle);
    }

    /**
     * Meets a strike.
     *
     * @param blow the strike
     * @return what it did; the caller takes the health and tells the attacker with {@link #deflected} or
     *     {@link #rebuffed} if need be
     */
    public Outcome receive(Blow blow) {
        if (act == Act.DODGE && tick >= DODGE_SAFE_FROM && tick <= DODGE_SAFE_TO) {
            return new Outcome(Outcome.Result.EVADED, 0, false);
        }
        Optional<Guard> guard = act == Act.GUARD ? loadout.guard() : Optional.empty();
        if (guard.isPresent() && blow.angle() <= guard.get().arc() / 2 && (!blow.missile() || guard.get().stopsArrows())) {
            return block(blow, guard.get());
        }
        // Wide open is a reward worth blocking for.
        double open = act == Act.REEL ? 1.6 : act == Act.STAGGER ? 1.1 : 1;
        double lost = blow.damage().against(loadout.armour()) * open * (blow.angle() > 120 ? 1.25 : 1);
        return new Outcome(Outcome.Result.HIT, lost, batter(blow));
    }

    private Outcome block(Blow blow, Guard guard) {
        if (guardFresh && tick < PERFECT) {
            stamina = Math.min(most(), stamina + 15 + prowess.rebound());
            turned = 0;
            return new Outcome(Outcome.Result.PERFECT_BLOCK, 0, false);
        }
        double cost = blow.guardDamage() * (1 - guard.stability()) * prowess.guarding();
        boolean broken = cost >= stamina;
        spend(cost);
        double through = blow.damage().against(loadout.armour());
        if (broken) {
            begin(Act.REEL, REEL);
            return new Outcome(Outcome.Result.GUARD_BROKEN, through * Math.max(0.5, guard.leak()), true);
        }
        return new Outcome(Outcome.Result.BLOCKED, through * guard.leak(), false);
    }

    /** @return whether the blow threw the fighter off balance */
    private boolean batter(Blow blow) {
        sinceBattered = 0;
        if (steadfast > 0 || act == Act.REEL) {
            return false;
        }
        // Committed to a heavy attack, one shrugs off more.
        boolean committed = act == Act.STRIKE && move.heavy() && tick >= move.chargeTick();
        poise -= blow.poiseDamage() * (committed ? 0.5 : 1);
        if (poise > 0) {
            return false;
        }
        poise = loadout.armour().poise();
        int ticks = blow.heavy() ? HEAVY_STAGGER : STAGGER;
        steadfast = ticks + 12;
        begin(Act.STAGGER, ticks);
        return true;
    }

    /** The fighter's own strike was caught by a guard: the blade bounces, so nothing can follow until it is back in hand. */
    public void rebuffed() {
        if (act == Act.STRIKE) {
            rebuffed = true;
            step = 0;
        }
    }

    /** The fighter's own strike was turned by a perfect block. */
    public void deflected() {
        poise = loadout.armour().poise();
        steadfast = 0;
        spend(12);
        begin(Act.REEL, REEL);
    }

    /** Thrown to the ground by something stronger than any blow: a horse, or the fall from one. */
    public void fall() {
        poise = loadout.armour().poise();
        steadfast = REEL + 12;
        begin(Act.REEL, REEL);
    }

    // ---- following somebody else's word

    /**
     * Corrects a prediction. A client runs its own player's fighter ahead of the server; this brings in what only the
     * server can know: what others did to the player, and the exact state of the lungs.
     *
     * @param imposed what the server says the fighter is doing; only being thrown off balance is taken over
     * @param serverStamina stamina there
     * @param outOfBreath whether it is out of breath there
     * @param poiseShare balance there, 0 to 1
     */
    public void correct(Act imposed, double serverStamina, boolean outOfBreath, double poiseShare) {
        // The server is a moment behind: small differences are only that, and closing them at once would make the bar jitter.
        double off = serverStamina - stamina;
        stamina = Math.abs(off) > 15 ? serverStamina : stamina + off * 0.2;
        exhausted = outOfBreath;
        poise = poiseShare * loadout.armour().poise();
        if ((imposed == Act.STAGGER || imposed == Act.REEL) && act != imposed) {
            pressing = false;
            buffered = -1;
            begin(imposed, imposed == Act.REEL ? REEL : STAGGER);
        }
    }

    // ---- what others see

    /** @return grows with every new action, even one of the same kind */
    public int serial() {
        return serial;
    }

    /** @return share of the longest possible hold that went into the current heavy attack, 0 to 1 */
    public double charge() {
        return act == Act.STRIKE ? Math.min(held, MAX_CHARGE) / (double) MAX_CHARGE : 0;
    }

    /** @return what the fighter is doing */
    public Act act() {
        return act;
    }

    /** @return ticks since that began; a held heavy attack stands still */
    public int actTick() {
        return tick;
    }

    /** @return the current attack; null outside {@link Act#STRIKE} */
    public Move move() {
        return move;
    }

    /** @return the spell being cast; null outside {@link Act#CAST} */
    public Casting casting() {
        return act == Act.CAST ? casting : null;
    }

    /** @return whether the blade is dangerous during this tick */
    public boolean isCutting() {
        return act == Act.STRIKE && tick >= move.activeStart() && tick < move.activeEnd();
    }

    /** @return whether an attack is on its way but has not reached its dangerous part */
    public boolean isWindingUp() {
        return act == Act.STRIKE && tick < move.activeStart();
    }

    /** @return whether a heavy attack is being held back right now */
    public boolean isHolding() {
        return act == Act.STRIKE && move.heavy() && held > 0 && tick == move.chargeTick();
    }

    /** @return whether the guard can turn a strike perfectly at this moment */
    public boolean isPerfectNow() {
        return act == Act.GUARD && guardFresh && tick < PERFECT;
    }

    /** @return whether a strike now would answer a blow that was just turned */
    public boolean isRiposte() {
        return turned < RIPOSTE;
    }

    /** @return where the current or last dash goes */
    public Direction dodging() {
        return dodging;
    }

    /** @return stamina when fully rested */
    public double most() {
        return STAMINA + prowess.breath();
    }

    /** @return stamina, 0 to {@link #most} */
    public double stamina() {
        return stamina;
    }

    /** @return whether the fighter is out of breath and can neither attack nor dash nor run */
    public boolean isExhausted() {
        return exhausted;
    }

    /** @return what is left of the balance, 0 to 1 */
    public double poiseShare() {
        return poise / loadout.armour().poise();
    }

    /** @return equipment */
    public Loadout loadout() {
        return loadout;
    }

    /** @return share of the usual walking speed that the current action allows */
    public double pace() {
        return switch (act) {
            case READY -> exhausted ? 0.8 : 1;
            case GUARD -> 0.5;
            case STRIKE -> tick < move.comboTick() ? 0.4 : 0.8;
            case DRAW, LOOSE -> 0.45;
            case DODGE -> 1;
            case CAST -> casting.pace();
            case STAGGER, REEL -> 0.12;
        };
    }

    /** @return the animation that shows what the fighter is doing */
    public Clip clip() {
        Moveset moves = loadout.weapon().moves();
        return switch (act) {
            case READY -> moves.stance();
            case GUARD -> loadout.shield().isPresent() ? rules.shieldBlock() : moves.block();
            case STRIKE -> move.clip();
            case DODGE -> rules.dodge(dodging);
            case DRAW -> rules.draw();
            case LOOSE -> rules.loose();
            case CAST -> casting.clip();
            case STAGGER -> rules.stagger();
            case REEL -> rules.reel();
        };
    }

    /** @return seconds into {@link #clip()} */
    public double clipTime() {
        return (act == Act.DRAW ? drawing : tick) / Move.TICKS;
    }

    /** @return everything that happened since the last call */
    public List<FightEvent> drainEvents() {
        if (events.isEmpty()) {
            return List.of();
        }
        List<FightEvent> out = List.copyOf(events);
        events.clear();
        return out;
    }
}
