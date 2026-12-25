package dev.dynasty.mod.war;

import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.battle.Arm;
import dev.dynasty.combat.battle.Captain;
import dev.dynasty.combat.battle.Field;
import dev.dynasty.combat.battle.Force;
import dev.dynasty.combat.battle.Formation;
import dev.dynasty.combat.battle.Group;
import dev.dynasty.combat.battle.Order;
import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.content.TroopKind;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.Baggage;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.saga.Warpath;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.war.Resolver;
import dev.dynasty.strategy.war.Roster;
import dev.dynasty.strategy.war.Toll;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * A battle in the world. The {@link Field} decides what everybody does; this gives them bodies, brings up the reserves,
 * tells the field who fell, and lets players take part and give orders.
 */
public final class FieldBattle implements Field.World {
    /** Name of the group in which a player's own people fight. */
    public static final String COMPANY = "company";
    /** Ticks the winners stay and cheer, and after which nobody is left, whoever may still be looking. */
    private static final int CHEERS = 440;
    private static final int AFTERWARDS = 3600;
    /** Blocks behind their own edge of the field to which the winners march when it is over. */
    private static final int HOME = 60;
    /** People who get their bodies in the same tick; all at once would be felt. */
    private static final int AT_ONCE = 8;
    /** Blocks around their place in which somebody may appear if a tree stands on it. */
    private static final int SEARCH = 9;
    /** Blocks within which the winners look for a place to gather. */
    private static final int GATHER = 44;
    /** People who may look for a path in the same tick. */
    private static final int LOOKS = 3;
    /** Ticks a shout or horn keeps others from sounding right on top of it. */
    private static final int HUSH = 50;
    /** Drawn on the ground where somebody is told to stand. */
    private static final DustParticleOptions MARK = new DustParticleOptions(0xF2C75A, 1.7F);
    private static final int KEEP = 8;
    /** What good words are worth, and how long people shout about them. */
    private static final double WORDS = 1.3;
    private static final int SHOUTS = 70;
    /** Ticks until somebody picks up a standard that has fallen. */
    private static final int PICKED_UP = 45;
    /** Up to so many people it is not a battle that is heard, but a quarrel. */
    private static final int QUARREL = 24;
    /** Share of those who fall that are dead; the others are carried off and mend. */
    private static final double DEADLY = 0.5;

    /** What a battle is doing. */
    public enum Stage {
        /** Both sides form up. */
        FORMING,
        /** They fight. */
        FIGHTING,
        /** One side has won. */
        OVER
    }

    /** Somebody who plays. */
    private static final class Part {
        final Soldier soldier;
        final List<String> groups = new ArrayList<>();
        int felled;
        int ordered;
        Topics.Battle told;

        Part(Soldier soldier) {
            this.soldier = soldier;
        }
    }

    /** Reason for a soldier of a host to be here. */
    private static final class Enlisted implements Purpose {
        private final FieldBattle battle;
        private final Muster.Leader leads;
        private final boolean marshal;
        /** Whose people they are; a soldier answers for their marshal. */
        private final LordId marshalOf;

        Enlisted(FieldBattle battle, Muster.Leader leads, boolean marshal, LordId marshalOf) {
            this.battle = battle;
            this.leads = leads;
            this.marshal = marshal;
            this.marshalOf = marshalOf;
        }

        @Override
        public String talk(HumanoidNpc who, ServerPlayer player) {
            return battle.id < 0 || battle.stage == Stage.FIGHTING ? "" : marshal ? "marshal" : "trooper";
        }

        @Override
        public LordId lord() {
            return leads == null ? marshalOf : leads.lord();
        }

        @Override
        public String title() {
            return marshal ? "dynasty.title.marshal" : leads != null ? "dynasty.title.captain" : null;
        }

        /** Whoever leads a host is carried off the field, and lives to fight another day. */
        @Override
        public boolean spared(HumanoidNpc who, LivingEntity by) {
            if (leads == null) {
                return false;
            }
            who.setHealth(1);
            who.setPermanentlyInvulnerable(true);
            who.stopRiding();
            who.pose("hurt_sit", Rest.STAND);
            battle.fallen(who, by);
            return true;
        }
    }

    /** The standard of one group. */
    private static final class Bearer {
        HumanoidNpc who;
        int fell;
    }

    private final ServerLevel level;
    private final int id;
    private final Muster[] musters;
    /** Whether mages of the college march with the hosts. */
    private final boolean mages = Muster.hiresMages();
    private final Field field;
    private final Terrain ground;
    private final RandomGenerator random = RandomGenerator.of("L64X128MixRandom");
    private final List<List<TroopKind>> waiting = new ArrayList<>();
    private final Map<Soldier, HumanoidNpc> bodies = new LinkedHashMap<>();
    private final Map<ServerPlayer, Part> players = new HashMap<>();
    private final List<EnumMap<TroopKind, Integer>> fallen = List.of(new EnumMap<>(TroopKind.class), new EnumMap<>(TroopKind.class));
    private final Deque<HumanoidNpc> pending = new ArrayDeque<>();
    /** Who carries the standard of a group, and since when nobody does. */
    private final Map<Group, Bearer> bearers = new LinkedHashMap<>();
    private final List<Baggage> planted = new ArrayList<>();
    private final Clamour clamour;
    /** What is being stormed; null in the open. */
    private final Assault assault;
    /** Sides that have heard a speech; nobody wants a second one. */
    private final boolean[] spoken = new boolean[2];
    private int cheering;
    private Stage stage = Stage.FORMING;
    private int ids;
    private int time;
    private int over;
    private int quiet;
    private int looks;
    /** Ticks until the horn sounds; negative if nobody has reached for it. */
    private int horn = -1;

    /**
     * Draws two hosts up.
     *
     * @param level level
     * @param id number of the battle on the campaign map; -1 if it is on no map
     * @param at middle of the field
     * @param dx way from the first side to the second
     * @param dz way from the first side to the second
     * @param one the first side
     * @param two the second side
     */
    FieldBattle(ServerLevel level, int id, BlockPos at, double dx, double dz, Muster one, Muster two) {
        this(level, id, at, dx, dz, one, two, null, false, false);
    }

    /**
     * Draws a host up before the walls of a place, and the garrison on them.
     *
     * @param walls the walls; null for a battle in the open
     * @param breached whether there is a hole in them
     * @param shut whether their gate holds
     */
    FieldBattle(ServerLevel level, int id, BlockPos at, double dx, double dz, Muster one, Muster two, Masonry walls, boolean breached, boolean shut) {
        this.level = level;
        this.id = id;
        this.musters = new Muster[] {one, two.facing(one)};
        this.ground = new Terrain(level, at.getX(), at.getZ());
        this.clamour = new Clamour(level, ground);
        waiting.add(one.line());
        waiting.add(two.line());
        int a = one.people().size();
        int b = two.people().size();
        this.field = new Field(this, at.getX() + 0.5, at.getZ() + 0.5, dx, dz, new int[] {a, b}, new int[] {one.skill(), two.skill()},
                new double[] {one.boldness(), two.boldness()}, random);
        hold();
        this.assault = walls == null ? null : new Assault(level, this, walls, a, breached, shut);
        if (assault != null) {
            field.besiege(assault.works());
        }
        int[] room = Field.room(a, b);
        for (int side = 0; side < 2; side++) {
            Force f = field.force(side);
            List<HumanoidNpc> here = new ArrayList<>();
            for (TroopKind k : Muster.call(waiting.get(side), f.call(room[side]))) {
                here.add(enlist(side, k));
            }
            for (int i = 0; i < musters[side].captains().size(); i++) {
                here.add(captain(side, i));
            }
            field.deploy(side);
            for (HumanoidNpc npc : here) {
                Soldier s = npc.service().soldier();
                place(npc, s.placeX(), s.placeZ());
            }
            for (String name : new String[] {Captain.FOOT, Captain.HORSE}) {
                if (f.group(name) != null) {
                    bearers.put(f.group(name), new Bearer());
                }
            }
        }
    }

    // ---- people

    private HumanoidNpc enlist(int side, TroopKind counts) {
        // Nobody rides up a ladder.
        TroopKind kind = assault == null || !counts.rides() ? counts : counts.tier() > 2 ? TroopKind.GUARDSMAN : TroopKind.FOOTMAN;
        String name = kind.rides() ? Captain.HORSE : kind.shoots() ? Captain.BOWS : Captain.FOOT;
        Group g = field.force(side).group(name);
        return join(side, musters[side].role(kind, mages, random), counts, g != null ? g : new Group(side, name, kind.rides() ? Arm.HORSE : kind.shoots() ? Arm.BOW : Arm.FOOT), null);
    }

    private HumanoidNpc captain(int side, int n) {
        boolean rides = assault == null && n == 0 && musters[side].people().men().keySet().stream().anyMatch(TroopKind::rides);
        Group g = field.force(side).group(Captain.LEADERS);
        HumanoidNpc npc = join(side, musters[side].troop(rides ? TroopKind.LANCER : TroopKind.GUARDSMAN).role(), null, g != null ? g : new Group(side, Captain.LEADERS, null),
                musters[side].captains().get(n));
        npc.toughen(1.5);
        return npc;
    }

    /** Somebody new, who is not in the world yet. */
    private HumanoidNpc join(int side, String role, TroopKind kind, Group g, Muster.Leader leads) {
        HumanoidNpc npc = DynastyEntities.person(role).create(level, EntitySpawnReason.EVENT);
        npc.setLook(random.nextInt(1 << 16));
        npc.setOpen(true);
        npc.setName(leads == null ? "" : leads.name());
        npc.give(new Enlisted(this, leads, leads != null && musters[side].captains().getFirst() == leads,
                musters[side].captains().isEmpty() ? null : musters[side].captains().getFirst().lord()), null);
        take(npc, side, kind, g, kind != null, kind == null ? 3 : kind.tier());
        return npc;
    }

    private void take(HumanoidNpc npc, int side, TroopKind kind, Group g, boolean counted, int tier) {
        Soldier s = new Soldier(ids++, side, npc.role(), Combat.of(npc).fighter(), tier, random);
        field.join(s, g, counted);
        Service serves = new Service(this, s, kind);
        npc.enlist(serves, new BattleGoal(npc, serves));
        npc.setRanks(side + 1);
        // Where both sides dress alike, everybody binds the colour of their own around themselves.
        npc.wear(musters[side].arms(), musters[0].culture().equals(musters[1].culture()));
    }

    /** @return who stands for somebody in the world; null if nobody does any more */
    LivingEntity body(Soldier s) {
        LivingEntity npc = bodies.get(s);
        return npc != null ? npc : players.entrySet().stream().filter(e -> e.getValue().soldier == s).map(e -> (LivingEntity) e.getKey()).findFirst().orElse(null);
    }

    /** Decides where somebody will appear. */
    private void place(HumanoidNpc npc, double x, double z) {
        Force f = field.force(npc.service().side());
        float yaw = (float) Math.toDegrees(Math.atan2(-f.faceX(), f.faceZ()));
        npc.snapTo(x, level.getSeaLevel(), z, yaw, 0);
        npc.setYHeadRot(yaw);
        npc.yBodyRot = yaw;
        npc.service().soldier().stand(x, level.getSeaLevel(), z, yaw);
        pending.add(npc);
    }

    /**
     * The nearest place where somebody can stand: on the ground, not on a tree or in a pond, and with no shoulder in a wall.
     *
     * @param half half the width of whoever is to stand there
     */
    private Vec3 spot(double x, double z, double half) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int level = ground.height((int) field.middleX(), (int) field.middleZ());
        for (int r = 0; r <= SEARCH; r++) {
            Vec3 best = null;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 1 : 2 * r) {
                    if (best != null && Math.hypot(dx, dz) >= Math.hypot(best.x - x, best.z - z)) {
                        continue;
                    }
                    int y = ground.height(bx + dx, bz + dz);
                    if (!ground.standable(bx + dx, bz + dz) || Math.abs(y - level) >= 24) {
                        continue;
                    }
                    if (ground.roomy(x + dx, y, z + dz, half)) {
                        best = new Vec3(x + dx, y, z + dz);
                    } else if (ground.roomy(bx + dx + 0.5, y, bz + dz + 0.5, half)) {
                        best = new Vec3(bx + dx + 0.5, y, bz + dz + 0.5);
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        return new Vec3(x, ground.height(bx, bz), z);
    }

    /** Lets a few of those who wait appear, once the place is awake. */
    private void appear() {
        for (int n = 0; n < AT_ONCE && !pending.isEmpty(); n++) {
            HumanoidNpc npc = pending.peek();
            if (!level.isPositionEntityTicking(BlockPos.containing(npc.getX(), level.getSeaLevel(), npc.getZ()))) {
                return;
            }
            pending.poll();
            Vec3 at = spot(npc.getX(), npc.getZ(), npc.service().soldier().arm() == Arm.HORSE ? 0.75 : 0.35);
            npc.snapTo(at.x, at.y, at.z, npc.getYRot(), 0);
            level.addFreshEntity(npc);
            if (!npc.isPassenger() && assault == null) {
                Warhorse.under(level, npc, null, musters[npc.service().side()].arms());
            }
            bodies.put(npc.service().soldier(), npc);
            report(npc.service().soldier(), npc);
        }
    }

    // ---- time

    /** @return whether the battle goes on; false once everybody may be forgotten */
    boolean tick() {
        time++;
        looks = LOOKS;
        if (time % 20 == 0) {
            hold();
        }
        if (time % 1200 == 0) {
            ground.forget();
        }
        if (horn > 0 && --horn == 0 && !sound()) {
            horn = 20;
        }
        if (cheering > 0 && --cheering == 0 && stage != Stage.OVER) {
            calm();
        }
        appear();
        bodies.entrySet().removeIf(e -> {
            Soldier s = e.getKey();
            HumanoidNpc npc = e.getValue();
            if (npc.isRemoved()) {
                s.fall();
                return true;
            }
            if (s.up()) {
                report(s, npc);
                escape(s, npc);
            }
            return npc.isRemoved();
        });
        report();
        standards();
        field.tick();
        if (assault != null) {
            assault.tick();
        }
        if (stage == Stage.FIGHTING) {
            if (field.winner() >= 0) {
                finish();
            } else {
                clamour();
            }
        }
        if (time % 10 == 0) {
            players.forEach(this::tell);
        }
        if (stage != Stage.OVER) {
            return true;
        }
        if (++over == CHEERS) {
            depart();
        }
        if (over > AFTERWARDS || over > CHEERS && bodies.isEmpty() || !near(150)) {
            disband();
            return false;
        }
        return true;
    }

    private void clamour() {
        for (int side = 0; side < 2; side++) {
            for (Group g : field.force(side).groups()) {
                clamour.charge(g, time);
            }
        }
        if (field.force(0).steady() + field.force(1).steady() > QUARREL) {
            clamour.din(new Vec3(field.middleX(), ground.height((int) field.middleX(), (int) field.middleZ()), field.middleZ()), time);
        }
    }

    /** Each side plants one standard where it formed up, and carries one with every group that fights hand to hand. */
    private void standards() {
        if (planted.isEmpty() && pending.isEmpty() && stage != Stage.OVER) {
            for (int side = 0; side < 2; side++) {
                Force f = field.force(side);
                double back = assault == null ? Field.START + 9 : side == 0 ? Field.START + 6 : assault.works().wall().gateDeep() + 7;
                Vec3 at = spot(field.middleX() - f.faceX() * back, field.middleZ() - f.faceZ() * back, 0.45);
                planted.add(Baggage.put(level, Baggage.Kind.STANDARD, musters[side].arms(), at, (float) Math.toDegrees(Math.atan2(-f.faceX(), f.faceZ()))));
            }
        }
        bearers.forEach((g, b) -> {
            if (b.who != null && b.who.isAlive() && b.who.service() != null && !b.who.service().soldier().broken()) {
                return;
            }
            if (b.who != null) {
                if (b.who.isAlive()) {
                    b.who.bear("");
                }
                b.who = null;
                b.fell = time;
            }
            if (time < b.fell + PICKED_UP && b.fell > 0 || stage == Stage.OVER) {
                return;
            }
            // Somebody from the middle of the line, with a hand to spare.
            double[] m = middle(g);
            g.members().stream().filter(s -> s.steady() && bodies.get(s) instanceof HumanoidNpc n && n.role().weapon().type() == WeaponClass.ONE_HANDED && n.purpose() instanceof Enlisted)
                    .min(Comparator.comparingDouble(s -> Math.hypot(s.x() - m[0], s.z() - m[1]))).ifPresent(s -> {
                        b.who = bodies.get(s);
                        b.who.bear(musters[g.side()].arms());
                    });
        });
    }

    /** The winners go home, in the order in which they came. */
    private void depart() {
        Force f = field.force(field.winner());
        for (Group g : f.groups()) {
            if (g.steady() > 0 && !g.commanded()) {
                double[] m = middle(g);
                double back = (m[0] - f.edgeX()) * f.faceX() + (m[1] - f.edgeZ()) * f.faceZ() + HOME;
                g.hold(m[0] - f.faceX() * back, m[1] - f.faceZ() * back, -f.faceX(), -f.faceZ());
            }
        }
        calm();
        // Whoever fought for the company they are in goes on with it.
        List.copyOf(players.keySet()).forEach(this::dismiss);
    }

    private void hold() {
        level.getChunkSource().addTicketWithRadius(Battles.TICKET, ChunkPos.containing(BlockPos.containing(field.middleX(), 0, field.middleZ())), KEEP);
    }

    private static void report(Soldier s, HumanoidNpc npc) {
        s.stand(npc.getX(), npc.getY(), npc.getZ(), npc.getYRot());
        if (npc.getVehicle() instanceof Warhorse h) {
            s.ride(h.gait(), h.getYRot());
        } else if (s.steed() != null) {
            s.mount(null);
        }
    }

    private void report() {
        players.entrySet().removeIf(e -> {
            ServerPlayer p = e.getKey();
            Soldier s = e.getValue().soldier;
            if (p.isRemoved() || !p.isAlive() || p.isSpectator() || p.level() != level) {
                if (s.up() && !p.isAlive()) {
                    field.fallen(s, null);
                }
                s.fall();
                release(e.getValue());
                recall(p);
                Topics.tell(p, Topics.Battle.NONE);
                return true;
            }
            s.stand(p.getX(), p.getY(), p.getZ(), p.getYRot());
            if (p.getVehicle() instanceof Warhorse h) {
                if (s.steed() != h.steed()) {
                    s.mount(h.steed());
                }
                s.ride(h.gait(), h.getYRot());
            } else if (s.steed() != null) {
                s.mount(null);
            }
            return false;
        });
    }

    /** Whoever runs and has reached the edge is gone. */
    private void escape(Soldier s, HumanoidNpc npc) {
        if (!s.broken() && s.group().order() != Order.RETREAT && over < CHEERS) {
            return;
        }
        Force f = field.force(s.side());
        double back = -(s.x() - field.middleX()) * f.faceX() - (s.z() - field.middleZ()) * f.faceZ();
        if (back > Field.DEPTH - 4 && npc.purpose() instanceof Enlisted && (back > Field.DEPTH + 30 || Footing.unseen(level, npc.position()))) {
            s.fall();
            Warhorse.dismiss(npc);
        }
    }

    /** Whoever cheers has done so for long enough. */
    private void calm() {
        for (HumanoidNpc npc : bodies.values()) {
            if (npc.purpose() instanceof Enlisted && npc.pastime().equals("cheer")) {
                npc.pose("", Rest.STAND);
            }
        }
    }

    /**
     * Somebody speaks to a side before the fight. It is done once, well or badly.
     *
     * @param side the side
     * @param well whether anybody wanted to hear it
     */
    public void speech(int side, boolean well) {
        if (spoken[side] || stage != Stage.FORMING) {
            return;
        }
        spoken[side] = true;
        if (!well) {
            return;
        }
        field.force(side).hearten(WORDS);
        cheering = SHOUTS;
        bodies.forEach((s, npc) -> {
            if (s.side() == side && s.up() && npc.purpose() instanceof Enlisted && !npc.isPassenger() && random.nextInt(4) > 0) {
                npc.pose("cheer", Rest.STAND);
            }
        });
        clamour.cheer(field.force(side));
    }

    /**
     * @param side the side
     * @return whether it has heard a speech
     */
    public boolean spoken(int side) {
        return spoken[side];
    }

    /** @param ticks ticks until the fight begins, for those who want it sooner than was agreed */
    public void soundIn(int ticks) {
        if (stage == Stage.FORMING && horn < 0) {
            horn = ticks;
        }
    }

    /**
     * Begins the fight, if it has not begun.
     *
     * @return whether it begins now
     */
    public boolean sound() {
        if (stage != Stage.FORMING || !pending.isEmpty()) {
            return false;
        }
        stage = Stage.FIGHTING;
        field.begin();
        horn(DynastySounds.HORN_CHARGE, 0);
        horn(DynastySounds.HORN_CHARGE, 1);
        for (ServerPlayer p : players.keySet()) {
            Topics.tell(p, new Topics.Notice("battle", Line.of("dynasty.battle.begins"), Line.of("dynasty.battle.begins.text", musters[0].title(), musters[1].title())));
        }
        return true;
    }

    private void finish() {
        stage = Stage.OVER;
        int winner = field.winner();
        for (Map.Entry<Soldier, HumanoidNpc> e : bodies.entrySet()) {
            HumanoidNpc npc = e.getValue();
            if (e.getKey().up() && e.getKey().side() == winner && npc.isAlive()) {
                if (!npc.isPassenger() && random.nextInt(3) > 0) {
                    npc.pose("cheer", Rest.STAND);
                }
                if (random.nextInt(6) == 0) {
                    npc.playSound(DynastySounds.Voice.CRY.of(npc), 0.9F, npc.getVoicePitch());
                }
            }
        }
        List<Vec3> taken = new ArrayList<>();
        for (Group g : field.force(winner).groups()) {
            g.command(false);
            Vec3 at = gathering(g, field.force(winner), taken);
            taken.add(at);
            g.hold(at.x, at.z, field.force(winner).faceX(), field.force(winner).faceZ());
        }
        Vec3 at = new Vec3(field.middleX(), ground.height((int) field.middleX(), (int) field.middleZ()), field.middleZ());
        level.playSound(null, at.x, at.y + 4, at.z, DynastySounds.VICTORY, SoundSource.NEUTRAL, 6, 1);
        players.forEach((p, part) -> Topics.tell(p, page(p, part)));
        Battles.ended(this, toll());
    }

    /** Where a group gathers after the fight: on open ground close to where it stands, and beside the others. */
    private Vec3 gathering(Group g, Force f, List<Vec3> taken) {
        double[] from = middle(g);
        double wide = g.width() / 2 + 1;
        Vec3 best = new Vec3(from[0], 0, from[1]);
        double most = -1;
        for (int r = 0; r <= GATHER && most < 0.97; r += 4) {
            for (int i = 0; i < Math.max(1, r); i++) {
                double a = Math.PI * 2 * i / Math.max(1, r);
                Vec3 at = new Vec3(from[0] + Math.cos(a) * r, 0, from[1] + Math.sin(a) * r);
                if (taken.stream().anyMatch(t -> t.distanceTo(at) < 9)) {
                    continue;
                }
                // A little farther is as good as a little less even.
                double good = ground.open(at.x, at.z, f.faceX(), f.faceZ(), wide, 6) - r * 0.002;
                if (good > most) {
                    most = good;
                    best = at;
                }
            }
        }
        return best;
    }

    private static double[] middle(Group g) {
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
        return n == 0 ? new double[] {0, 0} : new double[] {x / n, z / n};
    }

    private Topics.Aftermath page(ServerPlayer p, Part part) {
        int side = part.soldier.side();
        int winner = field.winner();
        List<Topics.Host> hosts = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            hosts.add(new Topics.Host(musters[i].title(), musters[i].arms(), field.force(i).came(), field.force(i).came() - down(i), field.force(i).reserve(), courage(i)));
        }
        Warpath.Reward r = Warpath.fought(p, this, side, side == winner, part.felled);
        return new Topics.Aftermath(side == winner, side, hosts, part.felled, part.ordered, field.time() / 20, r.renown(), r.influence(), r.coin());
    }

    private int down(int side) {
        return fallen.get(side).values().stream().mapToInt(Integer::intValue).sum();
    }

    /** @return the dead as the campaign map counts them; the wounded mend */
    Toll toll() {
        return new Toll(field.winner() == 0, dead(new Roster(fallen.get(0))), dead(new Roster(fallen.get(1))));
    }

    /**
     * @param rest how what was left of the battle went
     * @return the dead of all of it
     */
    Toll toll(Resolver.Result rest) {
        return new Toll(rest.firstWon(), dead(new Roster(fallen.get(0)).plus(rest.firstFallen())), dead(new Roster(fallen.get(1)).plus(rest.secondFallen())));
    }

    private static Roster dead(Roster fallen) {
        return fallen.part((int) Math.round(fallen.size() * DEADLY));
    }

    /**
     * @param side 0 or 1
     * @return what it still has
     */
    Resolver.Side left(int side) {
        Resolver.Side all = musters[side].side();
        return new Resolver.Side(all.troops().minus(new Roster(fallen.get(side))), all.culture(), all.skill());
    }

    /** Everybody who still has a body goes. Players' own people stay with them. */
    void disband() {
        List.copyOf(players.keySet()).forEach(this::dismiss);
        for (HumanoidNpc npc : bodies.values()) {
            if (npc.purpose() instanceof Enlisted) {
                Warhorse.dismiss(npc);
            } else {
                npc.discharge();
            }
        }
        bodies.clear();
        pending.clear();
        planted.forEach(Baggage::discard);
        if (assault != null) {
            assault.close();
        }
    }

    // ---- what the field asks for

    @Override
    public void wave(Force force, int count) {
        List<TroopKind> come = Muster.call(waiting.get(force.side()), count);
        for (int i = 0; i < come.size(); i++) {
            double[] at = field.arrival(force, i, come.size());
            place(enlist(force.side(), come.get(i)), at[0], at[1]);
        }
        horn(DynastySounds.HORN_RESERVE, force.side());
        notice(force.side(), "reserve", come.size());
    }

    @Override
    public void draw(Soldier who, boolean side) {
        HumanoidNpc npc = bodies.get(who);
        if (npc != null) {
            npc.draw(side);
        }
    }

    /**
     * Somebody has loosed an arrow.
     *
     * @param archer who
     * @return whether it is one of a volley, and need not be heard for itself
     */
    public boolean loosed(HumanoidNpc archer) {
        Group g = archer.service().soldier().group();
        return g != null && clamour.loosed(archer, g, time);
    }

    /** A lance has done its work: it is splintered or stuck. */
    public void broke(HumanoidNpc rider) {
        rider.draw(true);
    }

    @Override
    public void nerve(Soldier who, boolean broken) {
        HumanoidNpc npc = bodies.get(who);
        if (npc != null && broken && random.nextInt(4) == 0) {
            npc.playSound(DynastySounds.Voice.HURT.of(npc), 0.8F, npc.getVoicePitch() * 1.08F);
        }
    }

    @Override
    public void routed(Force force) {
        horn(DynastySounds.HORN_RETREAT, force.side());
        notice(force.side(), "rout", 0);
    }

    /** Something happened at the wall that both sides care about. */
    void news(String what) {
        players.forEach((p, part) -> {
            String key = "dynasty.battle." + what + (part.soldier.side() == 0 ? "" : "_foe");
            Topics.tell(p, new Topics.Notice(part.soldier.side() == 0 ? "battle" : "battle_foe", Line.of(key), Line.of(key + ".text")));
        });
    }

    /** @return the walls that are being stormed; null in the open */
    Masonry walls() {
        return assault == null ? null : assault.masonry();
    }

    /** @return whether walls are being stormed */
    public boolean isAssault() {
        return assault != null;
    }

    private void notice(int side, String what, int count) {
        players.forEach((p, part) -> Topics.tell(p, new Topics.Notice(part.soldier.side() == side ? "battle" : "battle_foe",
                Line.of("dynasty.battle." + what + (part.soldier.side() == side ? "" : "_foe")), Line.of("dynasty.battle." + what + ".text", musters[side].title(), count))));
    }

    /** Sounds from behind a line, for everybody to hear. */
    private void horn(SoundEvent horn, int side) {
        Force f = field.force(side);
        double x = field.middleX() - f.faceX() * Field.START;
        double z = field.middleZ() - f.faceZ() * Field.START;
        if (time > quiet || side == 1) {
            level.playSound(null, x, ground.height((int) x, (int) z) + 2, z, horn, SoundSource.NEUTRAL, 7, side == 0 ? 1 : 0.89F);
        }
        quiet = time + HUSH;
    }

    // ---- what the world tells it

    /**
     * Somebody was hurt.
     *
     * @param who who
     * @param missile whether by an arrow
     */
    public void hurt(HumanoidNpc who, boolean missile) {
        who.service().soldier().harm(Math.max(0, who.getHealth() / who.getMaxHealth()), missile);
    }

    /**
     * Somebody fell.
     *
     * @param who who
     * @param by by whose hand; may be null
     */
    public void fallen(HumanoidNpc who, LivingEntity by) {
        Service s = who.service();
        if (s == null || !s.soldier().up()) {
            return;
        }
        Soldier killer = null;
        if (by instanceof HumanoidNpc npc && npc.service() != null) {
            killer = npc.service().soldier();
        } else if (by instanceof ServerPlayer p && players.get(p) instanceof Part part) {
            killer = part.soldier;
            part.felled += part.soldier.side() != s.side() ? 1 : 0;
        }
        if (s.kind() != null) {
            fallen.get(s.side()).merge(s.kind(), 1, Integer::sum);
        }
        if (stage == Stage.FIGHTING) {
            field.fallen(s.soldier(), killer);
        } else {
            DynastyMod.LOG.info("{} fell outside the fight at {}: {}", who.role().id(), who.position(), who.getLastDamageSource());
            s.soldier().fall();
        }
    }

    // ---- those who play

    /**
     * Somebody who plays joins a side, and brings their people.
     *
     * @param p who
     * @param side 0 or 1
     * @param groups names of the groups that will take their orders besides their own people
     */
    public void enter(ServerPlayer p, int side, Set<String> groups) {
        if (players.containsKey(p) || stage == Stage.OVER) {
            return;
        }
        Soldier s = new Soldier(ids++, side, Combat.of(p).fighter());
        s.stand(p.getX(), p.getY(), p.getZ(), p.getYRot());
        field.enter(s);
        Part part = new Part(s);
        players.put(p, part);
        Hero hero = Heroes.of(p);
        if (hero != null) {
            List<HumanoidNpc> own = hero.company().near(48);
            if (!own.isEmpty()) {
                Group g = new Group(side, COMPANY + p.getId(), null);
                for (HumanoidNpc npc : own) {
                    take(npc, side, null, g, false, 2);
                    if (assault == null && !(npc.getVehicle() instanceof Warhorse)) {
                        Warhorse.under(level, npc, null, "");
                    }
                    bodies.put(npc.service().soldier(), npc);
                    report(npc.service().soldier(), npc);
                }
                g.follow(s);
                g.command(true);
                part.groups.add(g.name());
            }
        }
        grant(p, groups);
    }

    /**
     * Puts groups under somebody's orders.
     *
     * @param p a player who takes part
     * @param groups names of groups of their side
     */
    public void grant(ServerPlayer p, Set<String> groups) {
        Part part = players.get(p);
        if (part == null) {
            return;
        }
        for (Group g : field.force(part.soldier.side()).groups()) {
            if (groups.contains(g.name()) && !g.commanded()) {
                g.command(true);
                part.groups.add(g.name());
            }
        }
        tell(p, part);
    }

    private void release(Part part) {
        for (Group g : field.force(part.soldier.side()).groups()) {
            if (part.groups.contains(g.name())) {
                g.command(false);
            }
        }
        part.groups.clear();
    }

    /** Gives a player's people back to them. */
    private void recall(ServerPlayer p) {
        bodies.entrySet().removeIf(e -> {
            HumanoidNpc npc = e.getValue();
            if (npc.purpose() instanceof dev.dynasty.mod.people.Retinue.Comrade c && c.leader() == p) {
                e.getKey().fall();
                npc.discharge();
                return true;
            }
            return false;
        });
    }

    /** Somebody who plays has nothing more to do with it. @param p who */
    public void dismiss(ServerPlayer p) {
        Part part = players.remove(p);
        if (part != null) {
            part.soldier.fall();
            release(part);
            recall(p);
            Topics.tell(p, Topics.Battle.NONE);
        }
    }

    /**
     * Passes on what a player shouts.
     *
     * @param p who
     * @param names groups it is meant for, separated by commas; {@code all} for everybody they command
     * @param order follow, hold, charge, retreat, line, wall, loose, wedge, fire, cease or delegate; or horn, which begins the
     *     fight and is meant for everybody
     */
    public void order(ServerPlayer p, String names, String order) {
        Part part = players.get(p);
        if (part == null || stage == Stage.OVER) {
            return;
        }
        if (order.equals("horn")) {
            if (begins(p) && !sound()) {
                soundIn(20);
            }
            return;
        }
        List<String> meant = List.of(names.split(","));
        int told = 0;
        Force f = field.force(part.soldier.side());
        for (Group g : f.groups()) {
            if (!part.groups.contains(g.name()) || !meant.contains("all") && !meant.contains(g.name())) {
                continue;
            }
            told++;
            switch (order) {
                case "follow" -> g.follow(part.soldier);
                case "hold" -> {
                    Vec3 at = aimed(p);
                    Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
                    double off = beside(part, f, g, meant);
                    g.hold(at.x + look.z * off, at.z - look.x * off, look.x, look.z);
                    mark(p, g, at.x + look.z * off, at.z - look.x * off, look);
                }
                case "charge" -> g.charge();
                case "retreat" -> g.retreat();
                case "line" -> g.form(Formation.LINE);
                case "wall" -> g.form(Formation.WALL);
                case "loose" -> g.form(Formation.LOOSE);
                case "wedge" -> g.form(Formation.WEDGE);
                case "fire" -> g.fire(true);
                case "cease" -> g.fire(false);
                case "delegate" -> {
                    g.command(false);
                    part.groups.remove(g.name());
                }
                default -> told--;
            }
        }
        if (told > 0) {
            part.ordered++;
            shout(p, order);
        }
        tell(p, part);
    }

    /** Groups that are sent to the same place stand beside each other. */
    private static double beside(Part part, Force f, Group g, List<String> meant) {
        double all = 0;
        double before = 0;
        for (Group o : f.groups()) {
            if (part.groups.contains(o.name()) && (meant.contains("all") || meant.contains(o.name())) && o.steady() > 0) {
                double w = o.width() + 3;
                if (o == g) {
                    before = all + w / 2;
                }
                all += w;
            }
        }
        return before - all / 2;
    }

    /** Shows whoever gave the word, and nobody else, where the front of a group will stand. */
    private void mark(ServerPlayer p, Group g, double x, double z, Vec3 look) {
        double wide = g.width() + 1;
        for (double d = -wide / 2; d <= wide / 2; d += 0.5) {
            double px = x + look.z * d;
            double pz = z - look.x * d;
            level.sendParticles(p, MARK, true, true, px, ground.height((int) Math.floor(px), (int) Math.floor(pz)) + 0.2, pz, 2, 0.08, 0.12, 0.08, 0);
        }
    }

    private void shout(ServerPlayer p, String order) {
        level.playSound(null, p, order.equals("charge") ? DynastySounds.HORN_SHORT : DynastySounds.Voice.CRY.of(p), SoundSource.PLAYERS, 1.6F, 1);
        // Those who are meant answer, if they are near enough to be heard.
        bodies.forEach((s, npc) -> {
            if (s.steady() && players.get(p) instanceof Part part && s.group() != null && part.groups.contains(s.group().name()) && random.nextInt(9) == 0) {
                npc.playSound(DynastySounds.Voice.CRY.of(npc), 0.7F, npc.getVoicePitch());
            }
        });
    }

    /** The place on the ground a player looks at. */
    private Vec3 aimed(ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        for (double d = 2; d < 96; d += 0.75) {
            Vec3 at = eye.add(look.scale(d));
            if (at.y <= ground.height((int) Math.floor(at.x), (int) Math.floor(at.z))) {
                return at;
            }
        }
        // Over the heads of everybody, at the horizon: a stone's throw in that direction.
        return eye.add(Vec3.directionFromRotation(0, p.getYRot()).scale(40));
    }

    private void tell(ServerPlayer p, Part part) {
        List<Topics.Host> hosts = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Force f = field.force(i);
            hosts.add(new Topics.Host(musters[i].title(), musters[i].arms(), f.came(), f.steady() + f.reserve(), f.reserve(), courage(i)));
        }
        List<Topics.Band> bands = new ArrayList<>();
        for (Group g : field.force(part.soldier.side()).groups()) {
            if (part.groups.contains(g.name())) {
                bands.add(new Topics.Band(g.name(), g.steady(), g.order().name().toLowerCase(Locale.ROOT), g.formation().name().toLowerCase(Locale.ROOT), g.fire(), g.arm() == Arm.BOW));
            }
        }
        Topics.Battle now = new Topics.Battle(stage.name().toLowerCase(Locale.ROOT), part.soldier.side(), hosts, bands, stage == Stage.FORMING && begins(p), stage == Stage.FORMING ? Theatre.hours(id) : -1);
        if (!now.equals(part.told)) {
            part.told = now;
            Topics.tell(p, now);
        }
    }

    /** In steps, so that not every wound is news. */
    private int courage(int side) {
        return (int) Math.ceil(field.courage(side) * 25) * 4;
    }

    /** Whether it is for this player to say when the fight begins: they lead people into it, or have staged it. */
    private boolean begins(ServerPlayer p) {
        return id < 0 || leads(p);
    }

    // ---- what anybody may ask

    /**
     * @param p a player
     * @return whether anybody but their own people listens to them
     */
    public boolean leads(ServerPlayer p) {
        Part part = players.get(p);
        return part != null && part.groups.stream().anyMatch(g -> !g.startsWith(COMPANY));
    }

    /** @return the rules it goes by */
    public Field field() {
        return field;
    }

    Terrain ground() {
        return ground;
    }

    /** @return whether somebody may look for a path in this tick; it takes more thought than a step does */
    boolean mayLook() {
        return looks-- > 0;
    }

    /** @return what it is doing */
    public Stage stage() {
        return stage;
    }

    /** @return its number on the campaign map; -1 if it is on none */
    public int id() {
        return id;
    }

    /** @return whether everybody has a body */
    public boolean isReady() {
        return pending.isEmpty();
    }

    /**
     * @param p a player
     * @return the side they fight for; -1 if they take no part
     */
    public int side(ServerPlayer p) {
        return players.get(p) instanceof Part part ? part.soldier.side() : -1;
    }

    /**
     * @param side one side
     * @param other a person or a player
     * @return whether that side fights them
     */
    public boolean isEnemy(int side, LivingEntity other) {
        if (stage != Stage.FIGHTING) {
            return false;
        }
        if (other instanceof HumanoidNpc npc) {
            return npc.service() != null && npc.service().battle() == this && npc.service().side() != side;
        }
        return other instanceof ServerPlayer p && side(p) == 1 - side;
    }

    /** @return everybody with a body who is not played */
    public Map<Soldier, HumanoidNpc> bodies() {
        return java.util.Collections.unmodifiableMap(bodies);
    }

    /**
     * @param side 0 or 1
     * @return who that is
     */
    public Muster muster(int side) {
        return musters[side];
    }

    /**
     * @param side 0 or 1
     * @return how many of them fell, the wounded included
     */
    public int fallen(int side) {
        return down(side);
    }

    boolean near(double distance) {
        return Footing.near(level, new Vec3(field.middleX(), 0, field.middleZ()), distance);
    }
}
