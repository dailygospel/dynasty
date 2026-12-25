package dev.dynasty.mod.war;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.net.SiegeFx;
import dev.dynasty.mod.entity.SiegeEngine;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Warpath;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.war.Scars;
import dev.dynasty.strategy.war.Siege;
import dev.dynasty.strategy.war.Sieges;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Curtain;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.people.Resident;
import dev.dynasty.terrain.people.Stop;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a siege looks like from day to day: a gate that stays shut, trebuchets that take turns, and a wall that grows lower
 * under them; and afterwards masons who put back what is missing.
 */
public final class Leaguer {
    private static final int CHECK = 20;
    private static final double COME = 190;
    private static final double GO = 260;
    /** Blocks between a trebuchet and the wall it throws at, and between the two of them. */
    private static final int RANGE = 52;
    private static final int APART = 9;
    /** Ticks from one stone to the next; both engines take turns. */
    private static final int LOADING = 170;
    /** Ticks from letting go to when the stone leaves the sling, and how long it flies. */
    private static final int SWING = 11;
    private static final int FLIGHT = 46;
    private static final double AXLE = 5.5;
    /** Minute of the day at which everybody is at home. */
    private static final int DEAD_OF_NIGHT = 120;

    /** A stone in the air. */
    private static final class Shot {
        final SiegeEngine stone;
        final Vec3 from;
        final Vec3 to;
        int flies;

        Shot(SiegeEngine stone, Vec3 from, Vec3 to) {
            this.stone = stone;
            this.from = from;
            this.to = to;
        }
    }

    /** One walled place that somebody is near to. */
    private static final class Place {
        final SettlementId id;
        final Masonry masonry;
        final List<SiegeEngine> engines = new ArrayList<>();
        final List<Shot> shots = new ArrayList<>();
        /** How damaged the wall looks, and whether the gate is shut; unknown at first. */
        double damage = Double.NaN;
        Boolean shut;
        int loads;
        int turn;
        int swings;

        Place(SettlementId id, Masonry masonry) {
            this.id = id;
            this.masonry = masonry;
        }

        void clear() {
            engines.forEach(SiegeEngine::discard);
            engines.clear();
            shots.forEach(s -> s.stone.discard());
            shots.clear();
        }
    }

    private static final Map<SettlementId, Place> HERE = new HashMap<>();
    private static final Map<SettlementId, Curtain> CURTAINS = new HashMap<>();
    /** Sieges that somebody staged, and that the campaign knows nothing of. */
    private static final Map<SettlementId, Siege> STAGED = new HashMap<>();

    private Leaguer() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Leaguer::tick);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            SettlementId at = hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer && !HERE.isEmpty() ? gate(hit.getBlockPos()) : null;
            return at != null && knock((ServerPlayer) player, at) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            HERE.clear();
            CURTAINS.clear();
            STAGED.clear();
        });
    }

    /**
     * @param c campaign
     * @param at a place
     * @return the side of it from which it is besieged; null if it has no walls
     */
    public static Curtain curtain(Campaign c, SettlementId at) {
        if (!CURTAINS.containsKey(at)) {
            double[] f = Sieges.front(c.sim().map(), at);
            SitePlan plan = c.plan(at);
            CURTAINS.put(at, plan.info().ruined() ? null : Curtain.facing(plan, f[0], f[1]));
        }
        return CURTAINS.get(at);
    }

    /** The walls of a place, for whoever storms them. */
    static Masonry masonry(Campaign c, SettlementId at) {
        Place p = place(c, at);
        return p == null ? null : p.masonry;
    }

    private static Siege siege(Campaign c, SettlementId at) {
        return STAGED.getOrDefault(at, c.sim().state().sieges().get(at));
    }

    /**
     * Shows a siege that is none.
     *
     * @param at a walled place
     * @param siege what it is to look like; null to end it
     */
    static void stage(SettlementId at, Siege siege) {
        if (siege == null) {
            STAGED.remove(at);
        } else {
            STAGED.put(at, siege);
        }
    }

    /**
     * @param c campaign
     * @param at a point
     * @param within how far to look
     * @return the walled place whose gate is nearest; null if there is none
     */
    static SettlementId nearest(Campaign c, Vec3 at, double within) {
        SettlementId best = null;
        double least = within;
        for (var s : c.sim().map().sites()) {
            // Whatever is farther than this from its middle is far from its gate too.
            Curtain k = s.type() == SettlementType.VILLAGE || Math.hypot(s.x() - at.x, s.z() - at.z) > within + 150 ? null : curtain(c, s.id());
            double far = k == null ? within : Math.hypot(k.x() - at.x, k.z() - at.z);
            if (far < least) {
                least = far;
                best = s.id();
            }
        }
        return best;
    }

    private static Place place(Campaign c, SettlementId at) {
        Curtain k = curtain(c, at);
        return k == null ? null : HERE.computeIfAbsent(at, id -> new Place(id, new Masonry(c.level(), k)));
    }

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || !server.tickRateManager().runsNormally()) {
            return;
        }
        if (server.getTickCount() % CHECK == 7) {
            HERE.values().removeIf(p -> {
                Curtain k = p.masonry.curtain();
                boolean gone = !Footing.near(c.level(), new Vec3(k.x(), 0, k.z()), GO) && !storms(c, p.id);
                if (gone) {
                    p.clear();
                }
                return gone;
            });
            for (var s : c.sim().map().sites()) {
                if (s.type() == SettlementType.VILLAGE) {
                    continue;
                }
                Curtain k = curtain(c, s.id());
                if (k != null && (HERE.containsKey(s.id()) || Footing.near(c.level(), new Vec3(k.x(), 0, k.z()), COME)) && awake(c.level(), k)) {
                    keep(c, place(c, s.id()));
                }
            }
        }
        HERE.values().forEach(p -> bombard(c.level(), p));
    }

    /** Whether everything about the gate is loaded. */
    private static boolean awake(ServerLevel level, Curtain k) {
        BlockPos a = BlockPos.containing(k.x(-40, -20), 0, k.z(-40, -20));
        BlockPos b = BlockPos.containing(k.x(40, 20), 0, k.z(40, 20));
        return level.hasChunksAt(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()));
    }

    /** Whether walls are being stormed in the world, by whatever is left of the hosts. */
    private static boolean storms(Campaign c, SettlementId at) {
        for (Battle b : c.sim().state().battles().values()) {
            if (b.assault() && b.near().equals(at) && Theatre.at(b.id()) != null) {
                return true;
            }
        }
        return Battles.all().stream().anyMatch(b -> b.walls() != null && HERE.get(at) != null && b.walls() == HERE.get(at).masonry);
    }

    /**
     * @param siege a siege; null if there is none
     * @param scars what an earlier one left; null if nothing
     * @return how much of the weak stretch of wall is gone, 0 to 1
     */
    static double damage(Siege siege, Scars scars) {
        double old = scars != null && scars.breach() ? Math.clamp(scars.left(), 0, 1) : 0;
        return Math.max(old, siege == null ? 0 : 1 - siege.wall());
    }

    /** Brings one place into the state the campaign knows it in. */
    private static void keep(Campaign c, Place p) {
        if (storms(c, p.id)) {
            // The assault sees to its own walls. Afterwards one has to look again.
            p.shut = null;
            p.damage = Double.NaN;
            return;
        }
        Siege siege = siege(c, p.id);
        Scars scars = c.sim().state().scars().get(p.id);
        boolean shut = siege != null && (scars == null || !scars.gate());
        if (p.shut == null || p.shut != shut) {
            if (shut) {
                p.masonry.shut();
            } else {
                p.masonry.hew(0);
            }
            p.shut = shut;
        }
        double damage = damage(siege, scars);
        boolean throwing = siege != null && siege.bombards();
        // While stones fly, the wall waits for the next of them to fall.
        if (Double.isNaN(p.damage) || damage < p.damage || damage > p.damage && !throwing && p.shots.isEmpty()) {
            boolean fresh = !Double.isNaN(p.damage);
            List<BlockPos> down = p.masonry.batter(damage);
            if (fresh && !down.isEmpty()) {
                collapse(c.level(), p, down);
            }
            if (siege == null && scars == null && Double.isNaN(p.damage)) {
                p.masonry.dredge(40);
            }
            p.damage = damage;
        }
        boolean engines = siege != null && siege.works() >= Siege.ENGINES;
        if (engines && p.engines.isEmpty()) {
            raise(c.level(), p);
        } else if (!engines && !p.engines.isEmpty()) {
            p.clear();
        }
        p.loads = throwing ? Math.max(p.loads, 1) : 0;
    }

    private static void raise(ServerLevel level, Place p) {
        Curtain k = p.masonry.curtain();
        float yaw = (float) Math.toDegrees(Math.atan2(-k.inX(), k.inZ()));
        for (int side = -1; side <= 1; side += 2) {
            double u = k.weak() + side * APART / 2.0;
            // Wherever the ground is most even, a little nearer or farther.
            Vec3 best = null;
            int least = Integer.MAX_VALUE;
            for (int far = RANGE; far <= RANGE + 14; far += 2) {
                int lo = Integer.MAX_VALUE;
                int hi = Integer.MIN_VALUE;
                boolean wet = false;
                for (int i = -2; i <= 2; i += 2) {
                    for (int j = -3; j <= 3; j += 3) {
                        BlockPos g = Footing.ground(level, Mth.floor(k.x(u + i, -far + j)), Mth.floor(k.z(u + i, -far + j)));
                        lo = Math.min(lo, g.getY());
                        hi = Math.max(hi, g.getY());
                        wet |= !level.getFluidState(g.below()).isEmpty();
                    }
                }
                if ((wet ? 20 : hi - lo) < least) {
                    least = wet ? 20 : hi - lo;
                    best = new Vec3(k.x(u, -far), lo, k.z(u, -far));
                }
            }
            p.engines.add(SiegeEngine.put(level, SiegeEngine.Kind.TREBUCHET, best, yaw, 0));
        }
        DynastyMod.LOG.info("Trebuchets stand before settlement {}", p.id);
    }

    // ---- stones

    private static void bombard(ServerLevel level, Place p) {
        if (p.loads > 0 && !p.engines.isEmpty() && ++p.loads >= LOADING) {
            p.loads = 1;
            p.turn++;
            p.swings = SWING;
            SiegeEngine e = p.engines.get(p.turn % p.engines.size());
            e.stroke();
            level.playSound(null, e.getX(), e.getY() + 3, e.getZ(), DynastySounds.TREBUCHET, SoundSource.NEUTRAL, 4.5F, 0.95F + level.getRandom().nextFloat() * 0.1F);
        }
        if (p.swings > 0 && --p.swings == 0 && !p.engines.isEmpty()) {
            SiegeEngine e = p.engines.get(p.turn % p.engines.size());
            Curtain k = p.masonry.curtain();
            double high = Math.max(2, (k.high() > 0 ? k.high() : 5) * (1 - 0.75 * Math.max(0, p.damage)));
            double u = k.weak() + (level.getRandom().nextDouble() - 0.5) * 4;
            Vec3 to = new Vec3(k.x(u, 0), k.base() + high - level.getRandom().nextDouble() * 1.5, k.z(u, 0));
            Vec3 from = e.position().add(0, AXLE + 7, 0);
            p.shots.add(new Shot(SiegeEngine.put(level, SiegeEngine.Kind.BOULDER, from, 0, 0), from, to));
        }
        p.shots.removeIf(s -> flies(level, p, s));
    }

    private static boolean flies(ServerLevel level, Place p, Shot s) {
        double t = ++s.flies / (double) FLIGHT;
        Vec3 at = s.from.lerp(s.to, t).add(0, 4 * 15 * t * (1 - t), 0);
        s.stone.setPos(at);
        if (t < 1) {
            return false;
        }
        s.stone.discard();
        Curtain k = p.masonry.curtain();
        Assault.show(level, SiegeFx.Kind.IMPACT, s.to, new Vec3(-k.inX(), 0, -k.inZ()));
        level.playSound(null, s.to.x, s.to.y, s.to.z, DynastySounds.IMPACT, SoundSource.NEUTRAL, 5, 0.92F + level.getRandom().nextFloat() * 0.16F);
        Campaign c = CampaignManager.campaign();
        if (c != null) {
            double damage = damage(siege(c, p.id), c.sim().state().scars().get(p.id));
            if (!Double.isNaN(p.damage) && damage > p.damage) {
                List<BlockPos> down = p.masonry.batter(damage);
                p.damage = damage;
                if (down.size() > 12) {
                    collapse(level, p, down);
                }
            }
        }
        return true;
    }

    private static void collapse(ServerLevel level, Place p, List<BlockPos> down) {
        double x = 0;
        double y = 0;
        double z = 0;
        for (BlockPos b : down) {
            x += b.getX() + 0.5;
            y += b.getY() + 0.5;
            z += b.getZ() + 0.5;
        }
        Vec3 at = new Vec3(x / down.size(), y / down.size(), z / down.size());
        Curtain k = p.masonry.curtain();
        Assault.show(level, SiegeFx.Kind.COLLAPSE, at, new Vec3(-k.inX(), 0, -k.inZ()).scale(Math.clamp(down.size() / 60.0, 0.4, 3)));
        level.playSound(null, at.x, at.y, at.z, DynastySounds.COLLAPSE, SoundSource.NEUTRAL, (float) Math.clamp(down.size() / 25.0, 1.5, 7), 1);
    }

    /**
     * @param at a block
     * @return the place whose shut gate it belongs to; null if it is no such thing
     */
    public static SettlementId gate(BlockPos at) {
        for (Place p : HERE.values()) {
            if (p.masonry.isGate(at) && p.masonry.isShut()) {
                return p.id;
            }
        }
        return null;
    }

    /** Somebody knocks at a shut gate, from either side. @return whether anybody answers */
    private static boolean knock(ServerPlayer who, SettlementId id) {
        Campaign c = CampaignManager.campaign();
        if (c == null || storms(c, id)) {
            return false;
        }
        Siege siege = siege(c, id);
        Host host = siege == null ? null : c.sim().state().hosts().get(siege.host());
        Curtain k = HERE.get(id).masonry.curtain();
        boolean outside = k.v(who.getX(), who.getZ()) <= 2 - k.out();
        if (outside && host != null && Warpath.serves(who, host.crown())) {
            who.sendOverlayMessage(Component.translatable("dynasty.siege.wicket.enemy"));
            return true;
        }
        double v = outside ? 4 - k.out() : -k.out() - 0.8;
        Vec3 to = new Vec3(k.x(0, v), k.base(), k.z(0, v));
        who.teleportTo(to.x, to.y, to.z);
        who.sendOverlayMessage(Component.translatable("dynasty.siege.wicket"));
        who.level().playSound(null, to.x, to.y, to.z, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 1, 0.7F);
        return true;
    }

    /**
     * Where somebody who lives in a walled place spends a siege. Nobody goes out, and while the walls are stormed only those who
     * defend them are in the streets.
     *
     * @param c campaign
     * @param plan where they live
     * @param who somebody
     * @return where they are to be now
     */
    public static Stop refuge(Campaign c, SitePlan plan, Resident who) {
        Stop now = who.at(c.day(), c.minute());
        SettlementId id = plan.info().site().id();
        if (siege(c, id) == null && !storms(c, id)) {
            return now;
        }
        Curtain k = curtain(c, id);
        Stop home = who.at(c.day(), DEAD_OF_NIGHT);
        if (k == null || storms(c, id)) {
            return home;
        }
        // Everything beyond the wall on this side; the other sides have moats and no gates open.
        return k.v(now.spot().x() + 0.5, now.spot().z() + 0.5) < k.deep() ? home : now;
    }

    /**
     * @param c campaign
     * @param at where somebody lives
     * @param x where they are
     * @param z where they are
     * @return whether a siege has shut them out of their own gate
     */
    public static boolean isShutOut(Campaign c, SettlementId at, double x, double z) {
        Curtain k = siege(c, at) == null ? null : curtain(c, at);
        return k != null && k.v(x, z) < 0;
    }

    /**
     * @param c campaign
     * @param at a settlement
     * @return whether its walls are being stormed in the world just now, so that its guards are among those who hold them
     */
    public static boolean isStormed(Campaign c, SettlementId at) {
        return storms(c, at);
    }
}
