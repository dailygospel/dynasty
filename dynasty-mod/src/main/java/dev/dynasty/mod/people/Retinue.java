package dev.dynasty.mod.people;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.combat.Role;
import dev.dynasty.mod.magic.Auras;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.Sorcery;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.mod.work.Worksites;
import dev.dynasty.rpg.company.Company;
import dev.dynasty.rpg.company.Follower;
import dev.dynasty.rpg.company.Mount;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

/** The bodies of a player's company, and of whoever travels under their protection. */
public final class Retinue {
    private static final int CHECK = 10;
    /** Ticks somebody who was knocked down needs to get up again. */
    private static final int DAZED = 360;
    /** Checks for which their leader has to sit in the saddle before the others climb into theirs, and what they ride if they have nothing better. */
    private static final int MOUNTING = 2;
    private static final String NAG = "rouncey";
    /** Checks without a fight before it counts as won. */
    private static final int BREATH = 3;
    private static final String CHEER = "cheer";
    /** Whoever mends the others, and ticks they need between two spells. */
    private static final String HEALER = "evander";
    private static final int PAUSE = 170;
    /** Share of health below which somebody needs mending. */
    private static final double HURT = 0.7;
    /** What a friend's trust adds to a companion's health. */
    private static final double BOND = 1.15;

    /** Blocks from the leader at which somebody starts a fight, at which they give one up, and how many more it may be when told to charge. */
    private static final double TAKE_UP = 18;
    private static final double BREAK_OFF = 28;
    private static final double CHARGING = 8;
    /** Blocks somebody who travels takes in their stride. */
    private static final double STEP = 1.05;

    private final Hero hero;
    private final Trail trail = new Trail();
    private final Map<Integer, HumanoidNpc> here = new HashMap<>();
    private final Map<String, HumanoidNpc> guests = new HashMap<>();
    private final Map<Integer, Integer> down = new HashMap<>();
    /** Whoever was called back from the dead, the latest last. */
    private final List<HumanoidNpc> thralls = new ArrayList<>();
    /** Whether an enemy fell since the last cheer. */
    private boolean won;
    /** Checks since anybody last fought, and checks the cheer still lasts. */
    private int calm;
    private int ridden;
    private int cheering;

    /** @param hero whose company */
    public Retinue(Hero hero) {
        this.hero = hero;
    }

    /** Somebody who walks with a player. */
    public static class Comrade implements Purpose {
        private final Hero hero;

        Comrade(Hero hero) {
            this.hero = hero;
        }

        /** @return the player they walk with */
        public ServerPlayer leader() {
            return hero.player();
        }

        /** @return the hero they walk with */
        public Hero hero() {
            return hero;
        }

        @Override
        public boolean truce(HumanoidNpc who, LivingEntity other) {
            // They keep whatever truce their leader keeps.
            return other instanceof HumanoidNpc npc && npc.purpose().truce(npc, hero.player());
        }

        /** A quarrel that their leader has left behind is over: nobody gets off their horse for it, or stays to finish it. */
        @Override
        public boolean pursues(HumanoidNpc who, LivingEntity enemy) {
            Company.Order order = hero.saga().company().order();
            double more = order == Company.Order.CHARGE ? CHARGING : 0;
            return order == Company.Order.HOLD || (who.quarry() == enemy ? who.distanceTo(hero.player()) < BREAK_OFF + more : enemy.distanceTo(hero.player()) < TAKE_UP + more);
        }
    }

    private final class Soldier extends Comrade {
        private final Follower f;
        private int healed;

        Soldier(Follower f) {
            super(hero);
            this.f = f;
        }

        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return player != hero.player() ? "" : f.isCompanion() ? f.kind() : "soldier";
        }

        @Override
        public boolean spared(HumanoidNpc who, LivingEntity by) {
            if (!f.isCompanion()) {
                return false;
            }
            who.setHealth(1);
            who.setPermanentlyInvulnerable(true);
            who.setTarget(null);
            who.pose("hurt_sit", Rest.STAND);
            down.put(f.id(), DAZED);
            hero.notice("lost", Line.of("dynasty.notice.down", f.name()), Line.of("dynasty.notice.down.text"));
            return true;
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            hero.saga().company().leave(f.id());
            hero.notice("lost", Line.of("dynasty.notice.fallen", f.name()), Line.of("dynasty.notice.fallen.text"));
        }

        @Override
        public void tick(HumanoidNpc who) {
            f.setHealth(who.getHealth() / who.getMaxHealth());
            Integer left = down.get(f.id());
            if (left != null) {
                if (left > 0) {
                    down.put(f.id(), left - 1);
                } else {
                    down.remove(f.id());
                    who.setPermanentlyInvulnerable(false);
                    who.pose("", Rest.STAND);
                    who.setHealth(who.getMaxHealth() * 0.4F);
                }
            } else if (who.role().id().equals(HEALER) && who.tickCount % 20 == 0 && who.tickCount - healed > PAUSE && worst(12).isPresent()) {
                healed = who.tickCount;
                Combat.of(who).fighter().cast(Magic.casting("mend"));
            } else if (who.getTarget() == null && who.tickCount % 20 == 0 && who.getHealth() < who.getMaxHealth()) {
                who.heal(0.4F);
            }
        }
    }

    /** Somebody who had fallen. They remember nothing, and fall for good when their time is over. */
    private final class Thrall extends Comrade {
        private int left;

        Thrall(int ticks) {
            super(hero);
            this.left = ticks;
        }

        @Override
        public Role.Side side(HumanoidNpc who) {
            return Role.Side.CROWN;
        }

        @Override
        public void tick(HumanoidNpc who) {
            if (--left <= 0 || !hero.player().isAlive()) {
                part(who);
            }
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            part(who);
        }
    }

    private void part(HumanoidNpc thrall) {
        thralls.remove(thrall);
        if (!thrall.isRemoved()) {
            Sorcery.parted((ServerLevel) thrall.level(), thrall, hero.player());
            thrall.discard();
        }
    }

    /** @param most how many of those who were called back may stay; the first to come are the first to go */
    public void release(int most) {
        thralls.removeIf(HumanoidNpc::isRemoved);
        while (thralls.size() > Math.max(0, most)) {
            part(thralls.getFirst());
        }
    }

    /**
     * Calls somebody back who has fallen.
     *
     * @param level level
     * @param role what they were
     * @param look what they looked like
     * @param at where they lie
     * @param yaw where they looked
     * @param share share of their health they have again
     * @param ticks how long they stay
     * @return the one who stands up
     */
    public HumanoidNpc raise(ServerLevel level, String role, int look, Vec3 at, float yaw, double share, int ticks) {
        HumanoidNpc npc = DynastyEntities.person(role).create(level, EntitySpawnReason.EVENT);
        npc.setLook(look);
        npc.snapTo(at.x, at.y, at.z, yaw, 0);
        npc.give(new Thrall(ticks), new FollowGoal(npc, hero.player(), trail, 6 + thralls.size(), () -> false));
        npc.targets(2, new NearestAttackableTargetGoal<>(npc, LivingEntity.class, 8, true, false, (t, l) -> t.distanceTo(hero.player()) < TAKE_UP && Sorcery.isFoe(hero.player(), t)));
        npc.toughen(share);
        level.addFreshEntity(npc);
        Auras.on(npc).called(ticks);
        thralls.add(npc);
        return npc;
    }

    private final class Guest extends Comrade {
        private final Contract work;

        Guest(Contract work) {
            super(hero);
            this.work = work;
        }

        @Override
        public void fallen(HumanoidNpc who, LivingEntity by) {
            hero.saga().close(work);
            hero.notice("lost", Line.of("dynasty.notice.work_lost"), Line.of(work.kind() == Contract.Kind.RESCUE ? "dynasty.notice.rescue_died" : "dynasty.notice.escort_died", work.who()));
        }
    }

    /** Brings back whoever is missing, sends home whoever left. */
    public void tick() {
        ServerPlayer p = hero.player();
        trail.tick(p);
        if (p.tickCount % CHECK == 0 && p.isAlive() && !p.isSpectator() && p.level() == hero.campaign().level()) {
            gather();
            saddle();
            cheer();
        }
    }

    /** Whoever follows a rider rides, and gets off when there is something to do on foot. */
    private void saddle() {
        ServerPlayer p = hero.player();
        boolean rides = p.getVehicle() instanceof Warhorse && hero.saga().company().order() != Company.Order.HOLD;
        ridden = rides ? ridden + 1 : 0;
        // Nobody rides past their leader on a better horse.
        String kind = hero.saga().horse().filter(Mount::isHumble).map(Mount::kind).orElse(NAG);
        for (HumanoidNpc n : everybody()) {
            if (n.service() != null) {
                continue;
            }
            boolean up = n.getVehicle() instanceof Warhorse;
            if (up && (!rides || n.isAggressive() || n.isPermanentlyInvulnerable())) {
                Warhorse h = (Warhorse) n.getVehicle();
                n.stopRiding();
                h.discard();
            } else if (!up && ridden > MOUNTING && !n.isAggressive() && !n.isPermanentlyInvulnerable() && n.partner() == null) {
                Warhorse.under(hero.campaign().level(), n, n.role().steed().isPresent() ? null : kind, "");
            }
        }
    }

    private List<HumanoidNpc> everybody() {
        return Stream.concat(here.values().stream(), guests.values().stream()).filter(HumanoidNpc::isAlive).toList();
    }

    /** Whoever is still standing when a fight is won lets the hills know. */
    private void cheer() {
        boolean fighting = here.values().stream().anyMatch(HumanoidNpc::isAggressive);
        calm = fighting ? 0 : calm + 1;
        if (cheering > 0 && (--cheering == 0 || fighting)) {
            cheering = 0;
            here.values().stream().filter(n -> n.pastime().equals(CHEER)).forEach(n -> n.pose("", Rest.STAND));
        } else if (won && calm == BREATH) {
            won = false;
            cheering = 6;
            List<HumanoidNpc> up = near(32).stream().filter(n -> !n.isPermanentlyInvulnerable() && n.partner() == null && n.pastime().isEmpty()).toList();
            up.forEach(n -> n.pose(CHEER, Rest.STAND));
            up.stream().limit(2).forEach(n -> n.playSound(DynastySounds.Voice.CRY.of(n), 0.8F, n.getVoicePitch()));
        }
    }

    private void gather() {
        ServerPlayer p = hero.player();
        ServerLevel level = hero.campaign().level();
        Company company = hero.saga().company();
        here.entrySet().removeIf(e -> {
            if (company.find(e.getKey()).isEmpty() && e.getValue().isAlive()) {
                Warhorse.dismiss(e.getValue());
            }
            return e.getValue().isRemoved() || company.find(e.getKey()).isEmpty();
        });
        int place = 0;
        for (Follower f : List.copyOf(company.people())) {
            HumanoidNpc npc = here.get(f.id());
            String role = role(f);
            if (npc != null && !npc.role().id().equals(role)) {
                Warhorse.dismiss(npc);
                here.remove(f.id());
                npc = null;
            }
            if (npc == null) {
                npc = join(level, role, f.look(), f.name(), new Soldier(f), place, () -> company.order() == Company.Order.HOLD || down.containsKey(f.id()));
                if (npc != null) {
                    bond(npc, f);
                    npc.setHealth((float) Math.max(1, npc.getMaxHealth() * f.health()));
                    npc.setOpen(true);
                    here.put(f.id(), npc);
                }
            } else if (npc.level() != level) {
                Warhorse.dismiss(npc);
            } else if (npc.position().distanceTo(p.position()) > 60 && !down.containsKey(f.id()) && company.order() != Company.Order.HOLD) {
                FollowGoal.appear(level, npc, p, trail, true);
            }
            place++;
        }
        guests.values().removeIf(HumanoidNpc::isRemoved);
        List<String> wanted = new ArrayList<>();
        for (Contract c : hero.saga().contracts()) {
            if (c.hasGuest()) {
                wanted.add(c.id());
                if (!guests.containsKey(c.id())) {
                    HumanoidNpc npc = join(level, "commoner", Worksites.look(hero.campaign(), c), c.who(), new Guest(c), 4, () -> false);
                    if (npc != null) {
                        guests.put(c.id(), npc);
                    }
                }
            }
        }
        guests.entrySet().removeIf(e -> {
            if (!wanted.contains(e.getKey()) && e.getValue().isAlive()) {
                // Safe at last: they go their own way.
                e.getValue().give(Purpose.NONE, new LeaveGoal(e.getValue(), p));
                return true;
            }
            return false;
        });
    }

    /** Somebody who trusts the player fights on for longer. */
    private void bond(HumanoidNpc npc, Follower f) {
        var health = npc.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(npc.role().health() / Combat.POINTS * (f.isCompanion() && hero.saga().approval(f.kind()) >= CompanionProfile.DEVOTION ? BOND : 1));
        }
    }

    /**
     * @param distance blocks
     * @return whoever is hurt the worst near the player, themselves included; empty if all are well enough
     */
    public Optional<LivingEntity> worst(double distance) {
        return Stream.<LivingEntity>concat(Stream.of(hero.player()), near(distance).stream().filter(n -> !n.isPermanentlyInvulnerable()))
                .filter(e -> e.isAlive() && e.getHealth() < e.getMaxHealth() * HURT).min(Comparator.comparingDouble(e -> e.getHealth() / e.getMaxHealth()));
    }

    /** Everybody who can stand cheers. */
    public void hail() {
        won = true;
        calm = BREATH - 1;
    }

    /** @param companion who trusts the player more than before, and stands up straighter at once */
    public void renew(String companion) {
        hero.saga().company().people().stream().filter(f -> f.kind().equals(companion) && here.containsKey(f.id())).forEach(f -> bond(here.get(f.id()), f));
    }

    private static String role(Follower f) {
        return f.isCompanion() ? Campaign.rules().companions().get(f.kind()).role() : Campaign.rules().troops().get(f.kind()).role();
    }

    private HumanoidNpc join(ServerLevel level, String role, int look, String name, Comrade purpose, int place, BooleanSupplier holds) {
        ServerPlayer p = hero.player();
        HumanoidNpc npc = DynastyEntities.person(role).create(level, EntitySpawnReason.EVENT);
        npc.setLook(look);
        npc.setName(name);
        if (!FollowGoal.appear(level, npc, p, trail, true)) {
            npc.discard();
            return null;
        }
        var step = npc.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) {
            // Whoever keeps up with somebody does not hop over every bump in the road.
            step.setBaseValue(STEP);
        }
        npc.give(purpose, new FollowGoal(npc, p, trail, place, holds));
        if (!role.equals("commoner")) {
            npc.targets(2, new NearestAttackableTargetGoal<>(npc, net.minecraft.world.entity.Mob.class, 8, true, false,
                    (t, l) -> menaces(npc, t)));
        }
        level.addFreshEntity(npc);
        return npc;
    }

    /** Whom the company goes for: whoever threatens one of them, or anybody hostile in sight if they were told to charge. */
    private boolean menaces(HumanoidNpc npc, LivingEntity t) {
        boolean foe = t instanceof HumanoidNpc other ? npc.isEnemy(other) : t instanceof Enemy || Worksites.isBeast(t);
        if (!foe) {
            return false;
        }
        double reach = hero.saga().company().order() == Company.Order.CHARGE ? 24 : hero.saga().company().order() == Company.Order.HOLD ? 7 : 14;
        LivingEntity aim = t instanceof net.minecraft.world.entity.Mob m ? m.getTarget() : null;
        boolean threat = aim == hero.player() || aim instanceof HumanoidNpc friend && friend.purpose() instanceof Comrade || hero.player().getLastHurtMob() == t;
        return t.distanceTo(hero.player()) < reach && (threat || hero.saga().company().order() == Company.Order.CHARGE);
    }

    /**
     * @param distance blocks
     * @return comrades that near to the player and on their feet
     */
    public List<HumanoidNpc> near(double distance) {
        return here.values().stream().filter(n -> n.isAlive() && n.distanceTo(hero.player()) < distance).toList();
    }

    /** An enemy fell: everybody who was there has learnt something. */
    public void learn() {
        won = true;
        for (Follower f : hero.saga().company().people()) {
            HumanoidNpc npc = here.get(f.id());
            if (npc != null && npc.distanceTo(hero.player()) < 32) {
                boolean before = !Company.ready(f, Campaign.rules().troops()).isEmpty();
                f.learn(12);
                if (!before && !Company.ready(f, Campaign.rules().troops()).isEmpty()) {
                    hero.notice("company", Line.of("dynasty.notice.promotable", f.name()), Line.of("dynasty.notice.promotable.text"));
                }
            }
        }
    }

    /**
     * @param npc one of the company
     * @return who that is; empty if it is a guest
     */
    public Optional<Follower> follower(HumanoidNpc npc) {
        return here.entrySet().stream().filter(e -> e.getValue() == npc).findFirst().flatMap(e -> hero.saga().company().find(e.getKey()));
    }

    /** @return health of everybody in per cent, by number; -1 while knocked down */
    public Map<Integer, Integer> health() {
        Map<Integer, Integer> out = new HashMap<>();
        for (Follower f : hero.saga().company().people()) {
            out.put(f.id(), down.containsKey(f.id()) ? -1 : (int) Math.ceil(f.health() * 100));
        }
        return out;
    }

    /** Takes a body over, so that somebody who joins does not vanish and reappear. */
    public void adopt(HumanoidNpc from) {
        Vec3 at = from.position();
        float yaw = from.getYRot();
        from.discard();
        gather();
        here.values().stream().filter(n -> n.role().id().equals(from.role().id())).findFirst().ifPresent(n -> n.snapTo(at.x, at.y, at.z, yaw, 0));
    }

    /**
     * Somebody who was a prisoner walks along from now on.
     *
     * @param work because of which work
     * @param from the prisoner; may be null
     */
    public void guest(Contract work, HumanoidNpc from) {
        Vec3 at = from == null ? null : from.position();
        float yaw = from == null ? 0 : from.getYRot();
        if (from != null) {
            from.discard();
        }
        gather();
        if (at != null && guests.get(work.id()) instanceof HumanoidNpc n) {
            n.snapTo(at.x, at.y, at.z, yaw, 0);
        }
    }

    /** Lets everybody go when the player leaves the world. */
    public void disband() {
        here.values().forEach(Warhorse::dismiss);
        guests.values().forEach(Warhorse::dismiss);
        here.clear();
        guests.clear();
        thralls.forEach(HumanoidNpc::discard);
        thralls.clear();
    }

    /** Heals everybody, after a night's rest. */
    public void rest() {
        down.clear();
        hero.saga().company().people().forEach(f -> f.setHealth(1));
        for (HumanoidNpc n : here.values()) {
            n.setPermanentlyInvulnerable(false);
            n.pose("", Rest.STAND);
            n.setHealth(n.getMaxHealth());
        }
    }
}
