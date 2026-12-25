package dev.dynasty.mod.war;

import dev.dynasty.content.TroopKind;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.war.Resolver;
import dev.dynasty.strategy.war.Roster;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * One side of a battle before anybody has a body.
 *
 * @param title what it is called, such as the name of its crown
 * @param culture whose people they are, without namespace
 * @param arms whose colours they wear, see {@link Heraldry}
 * @param skill how well it is led, 0 to 20
 * @param boldness how soon it attacks, 0 to 1
 * @param people how many of each kind
 * @param captains those who lead it, the marshal first
 */
public record Muster(String title, String culture, String arms, int skill, double boldness, Roster people, List<Leader> captains) {
    /**
     * Somebody who leads.
     *
     * @param name what they are called
     * @param lord which lord of the realm it is; null if it is nobody the campaign knows
     */
    public record Leader(String name, LordId lord) {
    }

    /** Defensive copy. */
    public Muster {
        captains = List.copyOf(captains);
    }

    /**
     * @param o the other side
     * @return the same side, but if both bear the same arms, in other colours
     */
    Muster facing(Muster o) {
        return arms.equals(o.arms) ? new Muster(title, culture, Heraldry.other(arms), skill, boldness, people, captains) : this;
    }

    /** @return the same side as the resolver sees it */
    public Resolver.Side side() {
        return new Resolver.Side(people, DynastyId.of(culture), skill);
    }

    /**
     * @param kind a kind of soldier
     * @return what this side has for it
     */
    public Troop troop(TroopKind kind) {
        return Campaign.rules().troops().values().stream().filter(t -> t.kind() == kind && t.order().isEmpty() && t.culture().equals("dynasty:" + culture)).findFirst()
                .orElseThrow(() -> new IllegalStateException("The " + culture + " have no " + kind));
    }

    /** @return whether the college lends its mages to whoever pays, because a player has told it to */
    static boolean hiresMages() {
        for (Hero h : Heroes.all()) {
            if (h.isMade() && h.saga().flags().contains("college_open")) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param kind a kind of soldier
     * @param mages whether there are mages to be had
     * @param random dice
     * @return who stands there for it: somebody of the people whose host it is, or now and then a mage among the archers
     */
    String role(TroopKind kind, boolean mages, RandomGenerator random) {
        if (mages && !kind.rides() && kind.shoots() && random.nextInt(kind.tier() > 2 ? 4 : 9) == 0) {
            return Campaign.rules().order("lantern").stream().filter(t -> t.kind() == kind).findFirst().orElseGet(() -> troop(kind)).role();
        }
        return troop(kind).role();
    }

    /**
     * Calls people up, a fair share of every kind, so that each wave is a small army.
     *
     * @param waiting who has not come yet; loses those who are called
     * @param count how many are wanted
     * @return who comes
     */
    static List<TroopKind> call(List<TroopKind> waiting, int count) {
        List<TroopKind> out = new ArrayList<>();
        int n = Math.min(count, waiting.size());
        double step = waiting.size() / (double) Math.max(1, n);
        for (int i = n - 1; i >= 0; i--) {
            out.add(waiting.remove((int) (i * step)));
        }
        return out;
    }

    /** @return everybody, sorted by kind */
    List<TroopKind> line() {
        List<TroopKind> out = new ArrayList<>();
        people.men().forEach((k, n) -> {
            for (int i = 0; i < n; i++) {
                out.add(k);
            }
        });
        return out;
    }
}
