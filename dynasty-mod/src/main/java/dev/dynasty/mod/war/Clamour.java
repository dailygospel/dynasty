package dev.dynasty.mod.war;

import dev.dynasty.combat.battle.Force;
import dev.dynasty.combat.battle.Group;
import dev.dynasty.combat.battle.Order;
import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * What a battle sounds like as a whole. Every blade and every throat is heard for itself nearby; this is what none of them could do alone:
 * a line that roars as it runs, twenty bows that are loosed at once, and a noise beyond the hill.
 */
final class Clamour {
    /** Soldiers it takes to make a roar. */
    private static final int CHORUS = 5;
    /** Ticks between two roars of the same soldiers. */
    private static final int BREATH = 260;
    /** Ticks in which arrows count as one volley, and how many it takes. */
    private static final int TOGETHER = 14;
    private static final int VOLLEY = 5;
    /** Ticks from one stretch of far noise to the next; each lasts a little longer. */
    private static final int DIN = 118;
    /** Blocks from which single blows are no longer heard, and from which nothing is. */
    private static final double FAR = 38;
    private static final double SILENT = 210;

    /** What one group did last. */
    private static final class Voices {
        Order order;
        int roared = -BREATH;
        int first;
        int arrows;
    }

    private final ServerLevel level;
    private final Terrain ground;
    private final Map<Group, Voices> voices = new HashMap<>();
    private int next;

    Clamour(ServerLevel level, Terrain ground) {
        this.level = level;
        this.ground = ground;
    }

    /** A whole host shouts, for once because it wants to. */
    void cheer(Force f) {
        for (Group g : f.groups()) {
            if (g.steady() >= CHORUS) {
                roar(g);
            }
        }
    }

    /** Whoever has just been told to charge says what they think of it. */
    void charge(Group g, int time) {
        Voices v = voices.computeIfAbsent(g, k -> new Voices());
        boolean goes = g.order() == Order.CHARGE && v.order != Order.CHARGE;
        v.order = g.order();
        int n = g.steady();
        if (!goes || n < CHORUS || time < v.roared + BREATH) {
            return;
        }
        v.roared = time;
        roar(g);
    }

    private void roar(Group g) {
        Vec3 at = middle(g);
        level.playSound(null, at.x, at.y + 1.6, at.z, DynastySounds.ROAR, SoundSource.NEUTRAL, (float) Math.min(5, 1.5 + g.steady() * 0.12), 0.94F + level.getRandom().nextFloat() * 0.1F);
    }

    /**
     * An arrow was loosed.
     *
     * @return whether it is one of many, and need not be heard for itself
     */
    boolean loosed(HumanoidNpc archer, Group g, int time) {
        Voices v = voices.computeIfAbsent(g, k -> new Voices());
        if (time > v.first + TOGETHER) {
            v.first = time;
            v.arrows = 0;
        }
        if (++v.arrows == VOLLEY) {
            Vec3 at = middle(g);
            level.playSound(null, at.x, at.y + 1.6, at.z, DynastySounds.VOLLEY, archer.getSoundSource(), 2.6F, 0.94F + level.getRandom().nextFloat() * 0.12F);
        }
        return v.arrows >= VOLLEY;
    }

    /** Lets those who are too far away to hear a blade hear that there are many. */
    void din(Vec3 at, int time) {
        if (time < next) {
            return;
        }
        next = time + DIN;
        for (ServerPlayer p : level.players()) {
            double d = p.position().distanceTo(at);
            if (d > FAR && d < SILENT) {
                p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(DynastySounds.DIN), SoundSource.NEUTRAL, at.x, at.y + 3, at.z,
                        (float) (SILENT / 16), 0.95F + level.getRandom().nextFloat() * 0.1F, level.getRandom().nextLong()));
            }
        }
    }

    private Vec3 middle(Group g) {
        double x = 0;
        double z = 0;
        int n = 0;
        for (Soldier s : g.members()) {
            if (s.steady()) {
                x += s.x();
                z += s.z();
                n++;
            }
        }
        x /= Math.max(1, n);
        z /= Math.max(1, n);
        return new Vec3(x, ground.height((int) Math.floor(x), (int) Math.floor(z)), z);
    }
}
