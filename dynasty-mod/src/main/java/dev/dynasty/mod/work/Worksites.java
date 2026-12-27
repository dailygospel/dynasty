package dev.dynasty.mod.work;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Keepsake;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.mixin.MobAccessor;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.RoutineGoal;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.saga.Talks;
import dev.dynasty.mod.stage.Cast;
import dev.dynasty.mod.stage.Grounds;
import dev.dynasty.mod.war.Encampment;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.rpg.work.Tale;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.people.Stop;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.phys.Vec3;

/**
 * Stages the work from notice boards: a wanted outlaw at a fire, wolves, something lost in the grass, a prisoner, robbers on
 * the road, raiders by night. A scene is there while the player who took the work is near, and leaves nothing behind.
 */
public final class Worksites {
    private static final int CHECK = 10;
    /** Blocks at which a scene comes to life, and at which it is taken away again. */
    private static final double WAKE = 84;
    private static final double SLEEP = 140;
    /** Blocks within which leftovers of finished work are not taken away under anybody's eyes. */
    private static final double SEEN = 48;
    /** Blocks around a fire in which its people stay. */
    private static final int HOME = 11;
    /** Blocks at which wolves have had enough of somebody. */
    private static final double SCENT = 17;
    private static final double FAR_SIGHT = 72;
    /** One more outlaw for so many who walk with the player, and never more than that many more. */
    private static final int MATES = 3;
    private static final int MOST_MORE = 3;
    /** Ticks on a lonely road until those who lie in wait show themselves. */
    private static final int LURK = 240;
    /** Blocks around a settlement in which nobody is waylaid. */
    private static final int PEACE = 30;
    /** Blocks before a traveller's destination at which those who have not come yet have no time left to lose. */
    private static final int LAST = 60;
    /** Ticks of night in a guarded settlement until the raiders come. */
    private static final int CALM = 260;
    /** Ticks after which raiders who have lost their way are helped along. */
    private static final int LOST = 300;
    private static final List<String> ROLES = List.of("cutthroat", "archer", "thief", "brute");
    private static final String BEAST = "dynasty_work";
    private static final double WOLF_HEALTH = 14;
    private static final double GREY_HEALTH = 34;

    /** Work as one player took it. */
    private record Job(UUID who, String id) {
    }

    /** What there is of a job just now. */
    private static final class Site {
        private final List<HumanoidNpc> band = new ArrayList<>();
        private final List<Wolf> pack = new ArrayList<>();
        private final List<Keepsake> things = new ArrayList<>();
        private HumanoidNpc person;
        private Encampment camp;
        private boolean awake;
        /** Outlaws of the band who have not fallen yet; below 0 until somebody has counted. */
        private int left = -1;
        /** Ticks in which something has been about to happen. */
        private int waited;

        /** Whether the land was put away under what matters here, although the player is not so far off yet. */
        private boolean isSwallowed() {
            return Stream.concat(Stream.concat(band.stream(), pack.stream()), Stream.concat(things.stream(), Stream.ofNullable(person))).anyMatch(Footing::isSwallowed);
        }

        /** Whoever has died is counted; whoever is merely gone is not. */
        private int bury() {
            int dead = (int) band.stream().filter(LivingEntity::isDeadOrDying).count();
            band.removeIf(n -> n.isRemoved() || n.isDeadOrDying());
            left = Math.max(0, left - dead);
            return dead;
        }

        private void clear() {
            band.forEach(Entity::discard);
            pack.forEach(Entity::discard);
            things.forEach(Entity::discard);
            band.clear();
            pack.clear();
            things.clear();
            if (person != null) {
                person.discard();
                person = null;
            }
            if (camp != null) {
                camp.strike();
                camp = null;
            }
            awake = false;
        }
    }

    private static final Map<Job, Site> SITES = new HashMap<>();
    /** What is left of work that is over, until nobody looks. */
    private static final List<Site> OVER = new ArrayList<>();

    private Worksites() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Worksites::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            SITES.values().forEach(Site::clear);
            OVER.forEach(Site::clear);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            SITES.clear();
            OVER.clear();
        });
        // Wolves are Minecraft's own and saved with the land; those of a job that nobody remembers must not pile up.
        ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof Wolf w && isBeast(w) && SITES.values().stream().noneMatch(s -> s.pack.contains(w))) {
                w.discard();
            }
        });
    }

    /**
     * @param e somebody or something
     * @return whether it is a wolf somebody is paid to kill
     */
    public static boolean isBeast(Entity e) {
        return e instanceof Wolf w && w.entityTags().contains(BEAST);
    }

    // ---- where

    /**
     * @param c campaign
     * @param w work around a settlement
     * @return where in the wilds it is; always the same place for the same work
     */
    public static BlockPos place(Campaign c, Contract w) {
        return Grounds.work(c, w.id(), new SettlementId(w.from()));
    }

    /**
     * Where the compass should lead somebody who has yet to do the work.
     *
     * @param h who took it
     * @param w work that is staged by this class
     * @return the place, or whoever is left to deal with once they are near
     */
    public static Vec3 mark(Hero h, Contract w) {
        Vec3 here = h.player().position();
        Site s = SITES.get(new Job(h.player().getUUID(), w.id()));
        if (w.kind() == Contract.Kind.WATCH) {
            var site = h.campaign().sim().map().site(new SettlementId(w.from()));
            return s == null ? new Vec3(site.x(), site.groundY(), site.z())
                    : nearest(s.band, here).orElse(new Vec3(site.x(), site.groundY(), site.z()));
        }
        BlockPos at = place(h.campaign(), w);
        if (s != null && w.kind() == Contract.Kind.HUNT) {
            return nearest(s.pack, here).orElse(Vec3.atBottomCenterOf(at));
        }
        if (w.kind() == Contract.Kind.SEARCH && w.band() == 0) {
            // Whoever lost it only knows roughly where; the eyes have to do the rest.
            double a = Math.floorMod(w.id().hashCode(), 360) * Math.PI / 180;
            return Vec3.atBottomCenterOf(at).add(Math.cos(a) * 9, 0, Math.sin(a) * 9);
        }
        if (s != null && w.kind() == Contract.Kind.BOUNTY && s.person != null && s.person.isAlive()) {
            return s.person.position();
        }
        return Vec3.atBottomCenterOf(at);
    }

    private static Optional<Vec3> nearest(List<? extends LivingEntity> of, Vec3 to) {
        return of.stream().filter(LivingEntity::isAlive).min(Comparator.comparingDouble(e -> e.distanceToSqr(to))).map(Entity::position);
    }

    /**
     * @param h who took it
     * @param w work
     * @return whether outlaws still stand around what it is about
     */
    public static boolean isGuarded(Hero h, Contract w) {
        Site s = SITES.get(new Job(h.player().getUUID(), w.id()));
        return s != null && s.band.stream().anyMatch(LivingEntity::isAlive);
    }

    /**
     * @param h who took it
     * @param w a night's watch
     * @return whether the raiders are here
     */
    public static boolean isRaided(Hero h, Contract w) {
        return w.kind() == Contract.Kind.WATCH && isGuarded(h, w);
    }

    /**
     * @param h who took it
     * @param w work
     * @return the prisoner or the outlaw it is about; null if they are not there
     */
    public static HumanoidNpc person(Hero h, Contract w) {
        Site s = SITES.get(new Job(h.player().getUUID(), w.id()));
        return s == null ? null : s.person;
    }

    // ---- as time goes by

    private static void tick(MinecraftServer server) {
        Campaign c = CampaignManager.campaign();
        if (c == null || server.getTickCount() % CHECK != 0 || !server.tickRateManager().runsNormally()) {
            return;
        }
        Set<Job> open = new HashSet<>();
        for (Hero h : Heroes.all()) {
            if (!h.isMade()) {
                continue;
            }
            for (Contract w : List.copyOf(h.saga().contracts())) {
                Job job = new Job(h.player().getUUID(), w.id());
                if (isStaged(w)) {
                    open.add(job);
                    Site s = SITES.computeIfAbsent(job, j -> new Site());
                    switch (w.kind()) {
                        case WATCH -> watch(c, h, w, s);
                        case ESCORT -> road(c, h, w, s);
                        default -> tend(c, h, w, s);
                    }
                }
            }
        }
        // The last blow may have finished the job just now.
        SITES.entrySet().removeIf(e -> {
            if (!open.contains(e.getKey())) {
                OVER.add(e.getValue());
                return true;
            }
            return false;
        });
        OVER.removeIf(s -> fade(c.level(), s));
    }

    private static boolean isStaged(Contract w) {
        if (w.isReady()) {
            return false;
        }
        return switch (w.kind()) {
            case CLEAR, DELIVER, LETTER -> false;
            case ESCORT -> w.band() > 0;
            case RESCUE -> !w.hasGuest();
            default -> true;
        };
    }

    /** Takes away what is left of finished work, piece by piece and behind everybody's back. */
    private static boolean fade(ServerLevel level, Site s) {
        s.things.forEach(Entity::discard);
        s.things.clear();
        // Whoever was sent on their way is no longer our business.
        s.band.removeIf(n -> n.isRemoved() || n.isDeadOrDying() || gone(level, n));
        s.pack.removeIf(n -> n.isRemoved() || n.isDeadOrDying() || gone(level, n));
        if (s.person != null && (s.person.isRemoved() || !(s.person.purpose() instanceof Hired) || gone(level, s.person))) {
            s.person = null;
        }
        if (s.camp != null && !Footing.near(level, s.camp.middle(), SEEN) && Footing.unseen(level, s.camp.middle())) {
            s.camp.strike();
            s.camp = null;
        }
        return s.band.isEmpty() && s.pack.isEmpty() && s.person == null && s.camp == null;
    }

    private static boolean gone(ServerLevel level, net.minecraft.world.entity.Mob n) {
        if (Footing.near(level, n.position(), SLEEP) && (n.getTarget() != null || Footing.near(level, n.position(), SEEN) || !Footing.unseen(level, n.position()))) {
            return false;
        }
        n.discard();
        return true;
    }

    // ---- in the wilds

    private static void tend(Campaign c, Hero h, Contract w, Site s) {
        ServerLevel level = c.level();
        BlockPos at = place(c, w);
        double far = h.player().level() == level ? Math.hypot(h.player().getX() - at.getX(), h.player().getZ() - at.getZ()) : Double.MAX_VALUE;
        if (s.awake && far > SLEEP) {
            s.bury();
            s.clear();
        } else if (!s.awake && far < WAKE && level.hasChunksAt(at.offset(-20, 0, -20), at.offset(20, 0, 20)) && level.isPositionEntityTicking(at)) {
            s.awake = true;
            wake(c, h, w, s, Footing.ground(level, at.getX(), at.getZ()));
        } else if (s.awake) {
            boolean swallowed = far > WAKE && s.isSwallowed() || s.person != null && Footing.isSwallowed(s.person);
            s.bury();
            if (w.kind() == Contract.Kind.BOUNTY && s.person != null && s.person.isDeadOrDying()) {
                // Outlaws give up to people, not to rivers.
                h.advance(w);
            }
            hunt(h, w, s, at);
            if (swallowed) {
                // The fallen are counted. The rest are there again when somebody comes back.
                s.clear();
            }
        }
    }

    private static void wake(Campaign c, Hero h, Contract w, Site s, BlockPos fire) {
        ServerLevel level = c.level();
        if (s.left < 0) {
            s.left = w.band() == 0 ? 0 : w.band() + more(h);
        }
        if (w.band() > 0) {
            s.camp = Encampment.bivouac(level, Vec3.atBottomCenterOf(fire), c.settlement(new SettlementId(w.from())).culture().path());
        }
        for (int i = 0; i < s.left; i++) {
            HumanoidNpc npc = enter(c, ROLES.get(i % ROLES.size()), fire, i * Math.PI * 2 / s.left, 3.2);
            if (npc != null) {
                npc.give(new Outlaw(w), null);
                npc.setHomeTo(fire, HOME);
                s.band.add(npc);
            }
        }
        Tale tale = Campaign.rules().tales().of(w).orElse(null);
        switch (w.kind()) {
            case BOUNTY -> {
                HumanoidNpc boss = enter(c, look(c, w) % 2 == 1 ? "archer" : w.id().hashCode() % 2 == 0 ? "cutthroat" : "brute", fire, 0.8, 2.4);
                if (boss != null) {
                    boss.setName(w.who());
                    boss.setLook(look(c, w));
                    boss.toughen(1.35 + 0.2 * w.band());
                    boss.give(new Rogue(w), null);
                    boss.setHomeTo(fire, HOME);
                    s.person = boss;
                } else {
                    s.clear();
                }
            }
            case RESCUE -> {
                HumanoidNpc held = enter(c, "commoner", fire, 2.4, 4);
                if (held != null) {
                    Spot spot = new Spot(held.getBlockX(), held.getBlockY(), held.getBlockZ(), (int) held.getYRot());
                    Stop stop = new Stop(spot, Optional.empty(), "hurt_sit", Rest.STAND);
                    held.setName(w.who());
                    held.setLook(look(c, w));
                    held.pose("hurt_sit", Rest.STAND);
                    held.setPermanentlyInvulnerable(true);
                    held.setOpen(true);
                    held.give(new Captive(w), new RoutineGoal(held, () -> stop));
                    s.person = held;
                } else {
                    s.clear();
                }
            }
            case HUNT -> {
                for (int i = 0; i < w.left(); i++) {
                    // The grey one is the last to fall, however many are left.
                    wolf(level, fire, i, i == 0 && tale != null && tale.id().equals("grey")).ifPresent(n -> {
                        s.pack.add(n);
                        level.addFreshEntity(n);
                    });
                }
            }
            case SEARCH, FORAGE -> {
                for (int i = 0; tale != null && i < w.left(); i++) {
                    lay(level, w, tale, fire, i).ifPresent(s.things::add);
                }
            }
            default -> {
            }
        }
    }

    /** Whoever comes with friends meets more enemies. */
    private static int more(Hero h) {
        return Math.min(MOST_MORE, h.saga().company().people().size() / MATES);
    }

    private static Optional<Keepsake> lay(ServerLevel level, Contract w, Tale tale, BlockPos middle, int number) {
        boolean one = w.kind() == Contract.Kind.SEARCH;
        for (int tries = 0; tries < 30; tries++) {
            // Seeds in a sunflower: spread out, and never in a row. A lost thing lies where the compass does not quite say.
            double a = (number + tries * 0.37) * Math.PI * (3 - Math.sqrt(5)) + Math.floorMod(w.id().hashCode(), 7);
            double d = one ? w.band() > 0 ? 3.4 + tries * 0.2 : tries * 0.5 : 4 + 2.6 * number + tries * 0.4;
            BlockPos p = Footing.ground(level, (int) Math.round(middle.getX() + Math.cos(a) * d), (int) Math.round(middle.getZ() + Math.sin(a) * d));
            if (Math.abs(p.getY() - middle.getY()) < 7 && level.getFluidState(p).isEmpty() && level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
                return Optional.of(Keepsake.lay(level, Vec3.atBottomCenterOf(p), null, Hero.stack(tale.thing()), one ? "found" : ""));
            }
        }
        // Nowhere is good ground, but it has to be somewhere: work that cannot be done is worse than a ring in a bush.
        BlockPos p = Footing.ground(level, middle.getX() + number % 3 - 1, middle.getZ() + number / 3 - 1);
        return Optional.of(Keepsake.lay(level, Vec3.atBottomCenterOf(p), null, Hero.stack(tale.thing()), one ? "found" : ""));
    }

    /**
     * A player reaches for something.
     *
     * @param p who
     * @param thing what
     * @return whether it belongs to work of theirs and has been dealt with
     */
    public static boolean touch(ServerPlayer p, Keepsake thing) {
        for (Map.Entry<Job, Site> e : SITES.entrySet()) {
            Hero h = Heroes.of(p);
            if (!e.getValue().things.contains(thing) || h == null) {
                continue;
            }
            Contract w = h.saga().contracts().stream().filter(o -> o.id().equals(e.getKey().id)).findFirst().orElse(null);
            if (w == null || !e.getKey().who.equals(p.getUUID())) {
                // Not theirs to take.
                return true;
            }
            if (w.kind() == Contract.Kind.SEARCH) {
                Talks.find(p, w, Line.of(thing.item().getItem().getDescriptionId()), thing.position(), thing::discard);
            } else {
                thing.discard();
                e.getValue().things.remove(thing);
                p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 0.8F + p.getRandom().nextFloat() * 0.3F);
                h.advance(w);
            }
            return true;
        }
        return false;
    }

    // ---- wolves

    private static Optional<Wolf> wolf(ServerLevel level, BlockPos middle, int number, boolean grey) {
        for (int tries = 0; tries < 16; tries++) {
            double a = number * 1.3 + tries * 0.7;
            double d = 2 + number * 0.8 + tries * 0.4;
            BlockPos p = Footing.ground(level, (int) Math.round(middle.getX() + Math.cos(a) * d), (int) Math.round(middle.getZ() + Math.sin(a) * d));
            Wolf w = EntityTypes.WOLF.create(level, EntitySpawnReason.EVENT);
            if (w == null) {
                return Optional.empty();
            }
            w.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
            if (grey) {
                set(w, Attributes.SCALE, 1.45);
            }
            if (Math.abs(p.getY() - middle.getY()) > 6 || !level.getFluidState(p).isEmpty() || !level.noCollision(w)) {
                w.discard();
                continue;
            }
            // The coat goes with the land they live in.
            w.finalizeSpawn(level, level.getCurrentDifficultyAt(p), EntitySpawnReason.EVENT, null);
            w.setAge(0);
            // Sheep and skeletons nearby would keep them from whoever hunts them.
            ((MobAccessor) w).dynasty$targets().removeAllGoals(NearestAttackableTargetGoal.class::isInstance);
            w.addTag(BEAST);
            w.setPersistenceRequired();
            w.setHomeTo(middle, HOME);
            set(w, Attributes.MAX_HEALTH, grey ? GREY_HEALTH : WOLF_HEALTH);
            set(w, Attributes.ATTACK_DAMAGE, grey ? 6 : 3);
            set(w, Attributes.FOLLOW_RANGE, 34);
            w.setHealth(w.getMaxHealth());
            return Optional.of(w);
        }
        return Optional.empty();
    }

    private static void set(LivingEntity e, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> what, double value) {
        var a = e.getAttribute(what);
        if (a != null) {
            a.setBaseValue(value);
        }
    }

    /** Counts the fallen, and sets the rest on whoever comes too near. One that falls calls them all, even to an archer far off. */
    private static void hunt(Hero h, Contract w, Site s, BlockPos at) {
        if (w.kind() != Contract.Kind.HUNT) {
            return;
        }
        int before = s.pack.size();
        s.pack.removeIf(LivingEntity::isDeadOrDying);
        for (int i = s.pack.size(); i < before; i++) {
            h.advance(w);
        }
        ServerPlayer p = h.player();
        boolean bereft = before > s.pack.size();
        s.pack.removeIf(Entity::isRemoved);
        if (p.isCreative() || p.isSpectator() || !p.isAlive()) {
            return;
        }
        boolean roused = bereft || s.pack.stream().anyMatch(n -> n.getTarget() != null || n.distanceTo(p) < SCENT);
        for (Wolf n : s.pack) {
            double far = n.distanceTo(p);
            if (n.getTarget() == p && far > FAR_SIGHT) {
                n.setTarget(null);
            } else if (roused && n.getTarget() == null && far < (bereft ? FAR_SIGHT : FAR_SIGHT / 2)) {
                n.startPersistentAngerTimer();
                n.setTarget(p);
            }
            // Wolves do not chase anybody beyond the bounds of their home.
            if (n.getTarget() == p) {
                n.clearHome();
            } else if (!n.hasHome()) {
                n.setHomeTo(Footing.ground(p.level(), at.getX(), at.getZ()), HOME);
            }
        }
        if (s.pack.isEmpty() && !w.isReady()) {
            // Somebody else has seen to them, or the land swallowed them.
            s.awake = false;
        }
    }

    // ---- on the road

    /**
     * Whoever is after the traveller waits until nobody can hear them shout. Where the villages lie so close together that it
     * never gets that quiet, they strike on the last stretch, for nobody they were paid to stop may arrive unchallenged.
     */
    private static void road(Campaign c, Hero h, Contract w, Site s) {
        s.bury();
        ServerPlayer p = h.player();
        BlockPos at = p.blockPosition();
        if (w.left() == 0 || p.level() != c.level() || !p.isAlive() || p.isSpectator() || c.planAt(at, 0) != null
                || c.land().vault().holds(p.getBlockX(), p.getBlockY(), p.getBlockZ()) || c.land().delveAt(p.getBlockX(), p.getBlockY(), p.getBlockZ()) != null) {
            return;
        }
        SitePlan to = c.plan(new SettlementId(w.to()));
        boolean last = Math.hypot(p.getX() - to.info().site().x(), p.getZ() - to.info().site().z()) < to.reach() + LAST;
        if (c.planAt(at, PEACE) == null) {
            s.waited += CHECK;
        }
        if (s.waited < LURK && !last) {
            return;
        }
        Vec3 ahead = p.getLookAngle().multiply(1, 0, 1).normalize();
        // In a wood or on a slope one takes whatever hiding place there is.
        BlockPos from = hideaway(c.level(), p, Math.atan2(ahead.z, ahead.x), 24, 34, q -> c.planAt(q, 0) == null);
        if (from == null) {
            from = hideaway(c.level(), p, p.getRandom().nextDouble() * Math.PI * 2, 14, 40, q -> true);
        }
        if (from == null) {
            return;
        }
        come(c, h, w, s, w.band() + more(h), from);
        if (s.band.isEmpty()) {
            // Not a foot of ground to stand on: a few steps further on they try again.
            return;
        }
        w.halfway();
        Magic.sound(c.level(), Vec3.atCenterOf(from), DynastySounds.HORN_SHORT, 2);
        h.notice("battle_foe", Line.of("dynasty.notice.waylaid"), Line.of("dynasty.notice.waylaid.text", w.who()));
    }

    // ---- by night

    private static void watch(Campaign c, Hero h, Contract w, Site s) {
        for (int dead = s.bury(); dead > 0; dead--) {
            h.advance(w);
        }
        ServerPlayer p = h.player();
        SitePlan plan = c.plan(new SettlementId(w.from()));
        boolean there = p.isAlive() && !p.isSpectator() && p.level() == c.level()
                && Math.hypot(p.getX() - plan.info().site().x(), p.getZ() - plan.info().site().z()) < plan.reach() + (s.band.isEmpty() ? 10 : 70);
        if (w.isReady()) {
            return;
        }
        if (!there || !c.isNight() && s.band.isEmpty()) {
            if (!s.band.isEmpty()) {
                // Nobody stands against them: they take what they came for.
                h.notice("lost", Line.of("dynasty.notice.watch.left"), Line.of("dynasty.notice.watch.left.text", plan.info().name()));
                s.band.forEach(Entity::discard);
                s.band.clear();
            }
            s.waited = 0;
            return;
        }
        s.waited += CHECK;
        if (s.band.isEmpty()) {
            if (s.waited < CALM) {
                return;
            }
            BlockPos from = hideaway(c.level(), p, p.getRandom().nextDouble() * Math.PI * 2, 30, 46);
            if (from == null) {
                return;
            }
            s.waited = 0;
            come(c, h, w, s, w.left(), from);
            if (!s.band.isEmpty()) {
                Magic.sound(c.level(), p.position().add(0, 4, 0), DynastySounds.HORN_SHORT, 3);
                h.notice("battle_foe", Line.of("dynasty.notice.watch"), Line.of("dynasty.notice.watch.text", w.left()));
            }
        } else if (s.waited >= LOST) {
            s.waited = 0;
            for (HumanoidNpc n : s.band) {
                if (n.distanceTo(p) > 20 && !n.hasLineOfSight(p)) {
                    BlockPos to = hideaway(c.level(), p, p.getRandom().nextDouble() * Math.PI * 2, 14, 24);
                    if (to != null) {
                        n.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
                        n.getNavigation().stop();
                    }
                }
            }
        }
        for (HumanoidNpc n : s.band) {
            if (n.getTarget() == null || !n.getTarget().isAlive()) {
                n.setTarget(p);
            }
        }
    }

    // ---- people

    /** Outlaws who know whom they have come for. */
    private static void come(Campaign c, Hero h, Contract w, Site s, int count, BlockPos from) {
        for (int i = 0; i < count; i++) {
            HumanoidNpc npc = enter(c, ROLES.get(i % ROLES.size()), from, i * Math.PI * 2 / count, 2);
            if (npc != null) {
                npc.give(new Outlaw(w), null);
                set(npc, Attributes.FOLLOW_RANGE, FAR_SIGHT);
                npc.setTarget(h.player());
                s.band.add(npc);
            }
        }
        s.left = s.band.size();
    }

    /** Open ground at some distance from a player, out of their sight if there is any. */
    private static BlockPos hideaway(ServerLevel level, ServerPlayer p, double towards, int from, int to) {
        return hideaway(level, p, towards, from, to, q -> true);
    }

    private static BlockPos hideaway(ServerLevel level, ServerPlayer p, double towards, int from, int to, Predicate<BlockPos> allowed) {
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < 32; i++) {
            double off = (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * Math.PI / 16;
            double d = from + (to - from) * ((i * 0.618) % 1);
            int x = (int) Math.floor(p.getX() + Math.cos(towards + off) * d);
            int z = (int) Math.floor(p.getZ() + Math.sin(towards + off) * d);
            if (!level.hasChunkAt(new BlockPos(x, p.getBlockY(), z))) {
                continue;
            }
            BlockPos g = Footing.ground(level, x, z);
            if (!allowed.test(g) || !level.getFluidState(g).isEmpty() || !level.getFluidState(g.below()).isEmpty() || Math.abs(g.getY() - p.getY()) > 10 || !Footing.outside(level, g.above())
                    || !level.getBlockState(g).getCollisionShape(level, g).isEmpty()) {
                continue;
            }
            double cost = Math.abs(off) * 3 + Math.abs(g.getY() - p.getY()) + (Footing.unseen(level, Vec3.atBottomCenterOf(g)) ? 0 : 7);
            if (cost < least) {
                least = cost;
                best = g;
            }
        }
        return best;
    }

    private static HumanoidNpc enter(Campaign c, String role, BlockPos around, double angle, double apart) {
        ServerLevel level = c.level();
        for (int tries = 0; tries < 24; tries++) {
            double a = angle + tries * 0.7;
            double d = apart + tries * 0.3;
            BlockPos p = Footing.ground(level, (int) Math.round(around.getX() + Math.cos(a) * d), (int) Math.round(around.getZ() + Math.sin(a) * d));
            HumanoidNpc npc = Cast.stand(c, role, "", Vec3.atBottomCenterOf(p), (float) Math.toDegrees(Math.atan2(p.getX() - around.getX(), around.getZ() - p.getZ())));
            if (Math.abs(p.getY() - around.getY()) < 6 && level.getFluidState(p).isEmpty() && level.noCollision(npc)) {
                npc.setLook(level.getRandom().nextInt(1 << 16));
                level.addFreshEntity(npc);
                return npc;
            }
            npc.discard();
        }
        return null;
    }

    private record Outlaw(Contract work) implements Hired {
    }

    /** Somebody with a price on their head, who would rather talk than die. */
    private record Rogue(Contract work) implements Hired {
        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return "wanted";
        }

        @Override
        public boolean spared(HumanoidNpc who, LivingEntity by) {
            who.setHealth(1);
            who.setPermanentlyInvulnerable(true);
            who.setTarget(null);
            who.extinguishFire();
            who.setOpen(true);
            who.pose("yield", Rest.STAND);
            Spot spot = new Spot(who.getBlockX(), who.getBlockY(), who.getBlockZ(), (int) who.getYRot());
            Stop stop = new Stop(spot, Optional.empty(), "yield", Rest.STAND);
            who.give(this, new RoutineGoal(who, () -> stop));
            Hero h = Heroes.victor(who, by);
            if (h != null) {
                h.notice("won", Line.of("dynasty.notice.yields", work.who()), Line.of("dynasty.notice.yields.text"));
            }
            return true;
        }
    }

    /** Somebody who waits to be cut loose. */
    private record Captive(Contract work) implements Hired {
        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return "captive";
        }
    }

    /**
     * @param c campaign
     * @param w work that is about somebody
     * @return what they look like, always the same; odd for somebody with a woman's name
     */
    public static int look(Campaign c, Contract w) {
        String given = w.who().split(" ")[0];
        boolean woman = c.sim().content().cultures().stream().anyMatch(x -> x.names().folkFemale().contains(given) || x.names().female().contains(given));
        return w.who().hashCode() >>> 3 << 1 | (woman ? 1 : 0);
    }
}
