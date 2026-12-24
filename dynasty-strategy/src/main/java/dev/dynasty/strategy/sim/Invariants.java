package dev.dynasty.strategy.sim;

import dev.dynasty.strategy.diplomacy.Treaty;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Contingent;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.war.Siege;
import java.util.ArrayList;
import java.util.List;

/** Rules that must hold at every tick boundary. Used by tests, the harness and debug builds. */
public final class Invariants {
    private Invariants() {
    }

    /**
     * @param s state
     * @return one line per broken rule; empty if the world is sound
     */
    public static List<String> violations(StateView s) {
        List<String> out = new ArrayList<>();
        long coin = 0;
        for (Settlement t : s.settlements().values()) {
            coin += t.purse();
            check(out, t.purse() >= 0, t.name() + " purse " + t.purse());
            check(out, t.population() >= 0 && t.garrison() >= 0, t.name() + " negative people");
            for (long v : t.market().stock().toArray()) {
                check(out, v >= 0, t.name() + " negative stock " + v);
            }
            for (long v : t.market().demand().toArray()) {
                check(out, v >= 0, t.name() + " negative demand " + v);
            }
            for (double v : new double[] {t.prosperity(), t.loyalty(), t.security(), t.hunger() * 100}) {
                check(out, v >= 0 && v <= 100, t.name() + " attribute out of range " + v);
            }
            Clan owner = s.clans().get(t.owner());
            if (!t.ruined()) {
                check(out, owner != null && !owner.extinct(), t.name() + " has no living owner");
                for (long p : t.market().price().toArray()) {
                    check(out, p > 0, t.name() + " price " + p);
                }
            }
        }
        for (Clan c : s.clans().values()) {
            coin += c.treasury();
            check(out, c.treasury() >= 0, c.name() + " treasury " + c.treasury());
            if (c.extinct()) {
                check(out, c.treasury() == 0, c.name() + " is extinct but holds coin");
                continue;
            }
            Lord head = s.lords().get(c.head());
            check(out, head.alive() && head.clan().equals(c.id()), c.name() + " is led by " + head);
            check(out, !s.kingdoms().get(c.kingdom()).fallen(), c.name() + " serves a fallen realm");
        }
        for (Kingdom k : s.kingdoms().values()) {
            coin += k.treasury();
            check(out, k.treasury() >= 0, k.name() + " treasury " + k.treasury());
            if (k.fallen()) {
                check(out, s.holdings(k.id()).isEmpty(), k.name() + " has fallen but holds land");
                continue;
            }
            Clan royal = s.clans().get(k.rulingClan());
            check(out, !royal.extinct() && royal.kingdom().equals(k.id()), k.name() + " royal house invalid");
            check(out, royal.head().equals(k.ruler()), k.name() + " ruler does not lead the royal house");
            Settlement capital = s.settlements().get(k.capital());
            check(out, !capital.ruined() && s.kingdomOf(capital).equals(k.id()), k.name() + " does not hold its capital");
        }
        for (var id : s.living()) {
            check(out, s.lords().get(id).alive(), id + " listed as living but dead");
            check(out, !s.clans().get(s.lords().get(id).clan()).extinct(), id + " belongs to an extinct clan");
        }
        for (Party p : s.parties().values()) {
            check(out, s.lords().get(p.leader()).alive(), p.leader() + " leads a party but is dead");
            check(out, p.soldiers() >= 0 && p.along() >= 0, p.leader() + " leads an impossible party");
            check(out, p.marching() || p.along() == 0, p.leader() + " is on the road without a goal");
        }
        for (OutlawBand b : s.outlaws().values()) {
            check(out, b.strength() >= 0 && b.strength() <= OutlawBand.MOST, "hideout " + b.hideout() + " strength " + b.strength());
        }
        for (Host h : s.hosts().values()) {
            check(out, h.has(h.marshal()), "host " + h.id() + " has lost its marshal");
            check(out, h.along() >= 0 && !h.contingents().isEmpty(), "host " + h.id() + " is impossible");
            boolean faces = s.battles().values().stream().anyMatch(b -> b.attacker() == h.id() || b.defender() == h.id());
            check(out, faces == (h.stage() == Host.Stage.FACING), "host " + h.id() + " is " + h.stage() + (faces ? " before" : " without") + " a battle");
            boolean camps = s.sieges().values().stream().anyMatch(g -> g.host() == h.id());
            check(out, h.stage() != Host.Stage.BESIEGING || camps, "host " + h.id() + " besieges nothing");
            if (h.garrison()) {
                check(out, faces, "garrison " + h.id() + " stands on the walls for nothing");
                continue;
            }
            for (Contingent c : h.contingents()) {
                check(out, s.lords().get(c.lord()).alive(), c.lord() + " marches with a host but is dead");
                check(out, c.arrived() != s.parties().containsKey(c.lord()), c.lord() + " is in two places or in none");
            }
        }
        for (Battle b : s.battles().values()) {
            check(out, s.hosts().containsKey(b.attacker()) && s.hosts().containsKey(b.defender()), "battle " + b.id() + " lacks a side");
        }
        for (Siege g : s.sieges().values()) {
            Host h = s.hosts().get(g.host());
            check(out, h != null && (h.stage() == Host.Stage.BESIEGING || h.stage() == Host.Stage.FACING), "nobody besieges " + g.at());
            check(out, h == null || s.kingdomOf(s.settlements().get(g.at())).equals(h.against()), g.at() + " is besieged by its own");
            check(out, g.works() >= 0 && g.works() <= 1 && g.wall() >= 0 && g.wall() <= 1, "impossible siege of " + g.at());
        }
        for (Treaty t : s.treaties()) {
            check(out, t.binds(t.payer()) && t.pence() >= 0, "impossible treaty " + t);
        }
        for (double tired : s.weariness().values()) {
            check(out, tired >= 0 && tired <= 2, "weariness " + tired);
        }
        check(out, coin == s.money().circulating(), "coin " + coin + " != ledger " + s.money().circulating());
        return out;
    }

    private static void check(List<String> out, boolean ok, String message) {
        if (!ok) {
            out.add(message);
        }
    }
}
