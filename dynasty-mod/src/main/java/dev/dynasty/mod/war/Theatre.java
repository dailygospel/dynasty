package dev.dynasty.mod.war;

import dev.dynasty.content.Trait;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Warpath;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.StateView;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Contingent;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.war.Resolver;
import dev.dynasty.strategy.war.Scars;
import dev.dynasty.strategy.war.Siege;
import dev.dynasty.strategy.war.Sieges;
import dev.dynasty.strategy.war.Strengths;
import dev.dynasty.strategy.war.Toll;
import dev.dynasty.strategy.war.Warfare;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;

/** Brings the battles of the campaign into the world while somebody is there to see them, and tells the campaign how they ended. */
public final class Theatre {
    private static final int CHECK = 20;
    private static final double COME = 175;
    private static final double GO = 235;
    /** Checks for which nobody has to be near before a battle goes on without them. */
    private static final int PATIENCE = 6;
    /** Strategic hours for which the campaign leaves a battle alone that is being fought. */
    private static final int HOLD = 2;
    /** Lords besides the marshal who fight in person. */
    private static final int CAPTAINS = 2;

    /** A battle of the campaign that is in the world. */
    private static final class Stage {
        final FieldBattle battle;
        final long begins;
        final List<Integer> hosts;
        int alone;

        Stage(FieldBattle battle, long begins, Battle on) {
            this.battle = battle;
            this.hosts = List.of(on.attacker(), on.defender());
            this.begins = begins;
        }
    }

    private static final Map<Integer, Stage> STAGES = new HashMap<>();
    /** When battles were to begin before anybody asked for them to wait. */
    private static final Map<Integer, Long> MEANT = new HashMap<>();
    private static final Resolver RESOLVER = new Resolver(Strengths.loadBundled());

    private Theatre() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Theatre::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            STAGES.clear();
            MEANT.clear();
        });
        Battles.listen(Theatre::ended);
    }

    /**
     * @param c campaign
     * @param h a host
     * @return the same host, as it takes the field
     */
    static Muster muster(Campaign c, Host h) {
        StateView s = c.sim().state();
        Lord marshal = s.lords().get(h.marshal());
        List<Muster.Leader> leaders = new ArrayList<>();
        leaders.add(new Muster.Leader(marshal.name(), marshal.id()));
        for (Contingent k : h.contingents()) {
            if (k.arrived() && !k.lord().equals(h.marshal()) && leaders.size() <= CAPTAINS) {
                leaders.add(new Muster.Leader(s.lords().get(k.lord()).name(), k.lord()));
            }
        }
        double bold = 0.5 + (marshal.traits().contains(Trait.WRATHFUL) ? 0.25 : 0) + (marshal.traits().contains(Trait.AMBITIOUS) ? 0.12 : 0)
                - (marshal.traits().contains(Trait.CAUTIOUS) ? 0.25 : 0) - (marshal.traits().contains(Trait.PATIENT) ? 0.12 : 0);
        Resolver.Side side = Warfare.side(s, h);
        return new Muster(s.kingdoms().get(h.crown()).name(), side.culture().path(), Heraldry.arms(s, h.crown(), side.culture()), side.skill(), Math.clamp(bold, 0.1, 0.95), side.troops(), leaders);
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 3) {
            return;
        }
        Map<Integer, Battle> battles = c.sim().state().battles();
        long now = c.sim().clock().tick();
        for (Battle b : List.copyOf(battles.values())) {
            MEANT.putIfAbsent(b.id(), b.at());
            if (!STAGES.containsKey(b.id()) && Footing.near(c.level(), new Vec3(b.x(), 0, b.z()), COME)) {
                open(c, b);
            }
        }
        for (Map.Entry<Integer, Stage> e : List.copyOf(STAGES.entrySet())) {
            Stage s = e.getValue();
            if (!Battles.all().contains(s.battle)) {
                STAGES.remove(e.getKey());
                continue;
            }
            if (s.battle.stage() == FieldBattle.Stage.OVER) {
                continue;
            }
            if (!battles.containsKey(e.getKey())) {
                // One of the crowns is no more: everybody goes home.
                Battles.drop(s.battle);
                continue;
            }
            c.sim().apply(new StrategicCommand.HoldBattle(e.getKey(), now + HOLD));
            if (now >= s.begins) {
                s.battle.sound();
            }
            s.alone = s.battle.near(GO) ? 0 : s.alone + 1;
            if (s.alone > PATIENCE) {
                STAGES.remove(e.getKey());
                if (s.battle.stage() == FieldBattle.Stage.FIGHTING) {
                    settle(c, s.battle);
                }
                Battles.drop(s.battle);
            }
        }
        MEANT.keySet().retainAll(battles.keySet());
    }

    private static void open(Campaign c, Battle b) {
        Host one = c.sim().state().hosts().get(b.attacker());
        Host two = c.sim().state().hosts().get(b.defender());
        FieldBattle f = b.assault() ? storm(c, b, muster(c, one), muster(c, two))
                : Battles.begin(c.level(), b.id(), new BlockPos(b.x(), 0, b.z()), b.faceX(), b.faceZ(), muster(c, one), muster(c, two));
        STAGES.put(b.id(), new Stage(f, MEANT.getOrDefault(b.id(), b.at()), b));
        DynastyMod.LOG.info("The {} and the {} draw up at {} {}: {} against {}", f.muster(0).title(), f.muster(1).title(), b.x(), b.z(), one.troops().size(), two.troops().size());
    }

    private static FieldBattle storm(Campaign c, Battle b, Muster one, Muster two) {
        Masonry walls = Leaguer.masonry(c, b.near());
        if (walls == null) {
            // No walls: the garrison comes out and stands before the first houses.
            double far = c.plan(b.near()).reach();
            return Battles.begin(c.level(), b.id(), BlockPos.containing(b.x() - b.faceX() * far, 0, b.z() - b.faceZ() * far), b.faceX(), b.faceZ(), one, two);
        }
        Siege g = c.sim().state().sieges().get(b.near());
        Scars s = c.sim().state().scars().get(b.near());
        return Battles.storm(c.level(), b.id(), walls, g != null && g.breached() || s != null && s.breach() && s.left() > 0.5, s == null || !s.gate(), one, two);
    }

    /** What the walls are still worth to whoever holds them. */
    private static double walls(Campaign c, FieldBattle f) {
        Battle b = c.sim().state().battles().get(f.id());
        if (b == null || !b.assault()) {
            return 1;
        }
        Siege g = c.sim().state().sieges().get(b.near());
        return Sieges.walls(c.settlement(b.near()).type(), g != null && g.breached() || f.field().works() != null && f.field().works().opened());
    }

    /** Whoever was there has gone: the rest of the battle is reckoned from where it stands. */
    private static void settle(Campaign c, FieldBattle f) {
        Resolver.Result r = RESOLVER.fight(f.left(0), f.left(1), walls(c, f), new SplittableRandom(c.sim().clock().tick() * 31 + f.id()));
        ended(f, f.toll(r));
    }

    private static void ended(FieldBattle f, Toll toll) {
        Campaign c = CampaignManager.campaign();
        if (c != null && f.id() >= 0) {
            c.sim().apply(new StrategicCommand.ConcludeBattle(f.id(), toll));
            Warpath.spread(c);
        }
    }

    /**
     * @param c campaign
     * @param b a battle
     * @return strategic hours until it begins
     */
    public static long hours(Campaign c, Battle b) {
        return Math.max(0, MEANT.getOrDefault(b.id(), b.at()) - c.sim().clock().tick());
    }

    /** @return strategic hours until a battle begins; -1 if it is on no map and waits for whoever staged it */
    static int hours(int battle) {
        Campaign c = CampaignManager.campaign();
        Battle b = c == null ? null : c.sim().state().battles().get(battle);
        return b == null ? -1 : (int) hours(c, b);
    }

    /**
     * @param host number of a host
     * @return whether its people still stand on a field of battle, be it that the battle is over
     */
    static boolean holds(int host) {
        return STAGES.values().stream().anyMatch(s -> s.hosts.contains(host));
    }

    /**
     * @param battle number of a battle on the campaign map
     * @return the same battle in the world; null if nobody is there
     */
    public static FieldBattle at(int battle) {
        Stage s = STAGES.get(battle);
        return s == null ? null : s.battle;
    }
}
