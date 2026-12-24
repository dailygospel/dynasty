package dev.dynasty.mod.war;

import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.combat.battle.Works;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.block.Rungs;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.combat.net.SiegeFx;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.SiegeEngine;
import dev.dynasty.terrain.Curtain;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Walls that are being stormed: what the {@link Works} reckon with, in timber and stone. */
public final class Assault implements Works.Watcher {
    /** Blocks along the wall from the gatehouse, or from a hole in it, to the first ladder, and from one ladder to the next. */
    private static final double FIRST = 4;
    private static final double NEXT = 5.5;
    /** Blocks along the wall from the gatehouse to the siege tower. */
    private static final double TOWER = 15;
    /** People it takes before anybody builds a tower, and for each ladder. */
    private static final int MANY = 60;
    private static final int LADDER = 25;
    /** Ticks a stone falls, and what it does to whoever is under it. */
    private static final int FALL = 16;
    private static final double STONE = 34;
    /** Walls nobody can stand on are as good as endlessly high. */
    private static final int ENDLESS = 99;
    /** Everything anybody holds on to in any level, so that none of it is left behind. */
    private static final Set<BlockPos> HELD = new HashSet<>();

    /** A stone on its way down. */
    private static final class Drop {
        final SiegeEngine stone;
        final Soldier at;
        final Soldier by;
        int falls;

        Drop(SiegeEngine stone, Soldier at, Soldier by) {
            this.stone = stone;
            this.at = at;
            this.by = by;
        }
    }

    private final ServerLevel level;
    private final FieldBattle battle;
    private final Masonry masonry;
    private final Curtain curtain;
    private final Works works;
    private final float yaw;
    private final Map<Works.Engine, SiegeEngine> engines = new IdentityHashMap<>();
    private final Map<Works.Engine, List<BlockPos>> rungs = new IdentityHashMap<>();
    private final List<SiegeEngine> still = new ArrayList<>();
    private final List<BlockPos> stairs = new ArrayList<>();
    private final List<Drop> drops = new ArrayList<>();
    private int time;

    /**
     * Brings everything up.
     *
     * @param level level
     * @param battle the battle this is part of
     * @param masonry the walls
     * @param host people who storm them
     * @param breached whether trebuchets have made a hole
     * @param shut whether the gate still holds
     */
    Assault(ServerLevel level, FieldBattle battle, Masonry masonry, int host, boolean breached, boolean shut) {
        this.level = level;
        this.battle = battle;
        this.masonry = masonry;
        this.curtain = masonry.curtain();
        this.yaw = (float) Math.toDegrees(Math.atan2(-curtain.inX(), curtain.inZ()));
        double weak = curtain.weak();
        boolean hole = breached && !Double.isNaN(weak);
        List<double[]> stretches = new ArrayList<>();
        for (double[] s : curtain.stretches()) {
            double[] rest = s.clone();
            if (hole && weak < 0 == s[1] < 0) {
                rest[1] = weak - Math.signum(weak) * (Curtain.GAP / 2.0 + 2);
            }
            if (Math.abs(rest[1]) - Math.abs(rest[0]) >= 4) {
                stretches.add(rest);
            }
        }
        Terrain ground = battle.ground();
        double tower = Double.NaN;
        if (host >= MANY) {
            for (double[] s : stretches) {
                double at = s[0] + Math.signum(s[1]) * Math.min(TOWER, Math.abs(s[1]) - Math.abs(s[0]) - 3);
                if (Double.isNaN(tower) && Math.abs(at) - Math.abs(s[0]) >= 4 && masonry.isLevel(at, 2, -34, ground)) {
                    tower = Math.round(at);
                }
            }
        }
        int most = Math.clamp(host / LADDER, 2, 4);
        List<Double> ladders = new ArrayList<>();
        for (double off = FIRST; off < 40 && ladders.size() < most; off += NEXT) {
            for (double[] s : stretches) {
                double at = Math.round(s[0] + Math.signum(s[1]) * off);
                if (ladders.size() < most && Math.abs(at) < Math.abs(s[1]) - 1 && !(Math.abs(at - tower) < 4.5) && masonry.isLevel(at, 0.5, -6, ground)) {
                    ladders.add(at);
                }
            }
        }
        int high = curtain.high() > 0 ? curtain.high() : ENDLESS;
        works = new Works(new Works.Rampart(high, curtain.thick(), curtain.passage(), curtain.deep(), curtain.towers(), curtain.out()), curtain.x(), curtain.z(), curtain.inX(), curtain.inZ(), curtain.base(),
                stretches, hole ? weak : Double.NaN, ladders.stream().mapToDouble(Double::doubleValue).toArray(), tower, shut, this);
        if (shut) {
            masonry.shut();
        } else {
            masonry.hew(0);
        }
        if (hole) {
            masonry.batter(1);
            masonry.clear(weak, 3, -22, 0, 4);
        }
        for (Works.Engine e : works.engines()) {
            boolean tall = curtain.high() > 9;
            SiegeEngine.Kind kind = switch (e.kind()) {
                case GATE -> SiegeEngine.Kind.RAM;
                case TOWER -> tall ? SiegeEngine.Kind.TOWER_HIGH : SiegeEngine.Kind.TOWER_LOW;
                default -> tall ? SiegeEngine.Kind.LADDER_HIGH : SiegeEngine.Kind.LADDER_LOW;
            };
            switch (kind) {
                case TOWER_HIGH, TOWER_LOW -> masonry.clear(e.u(), 3, -42, 0, curtain.high() + 5);
                case RAM -> masonry.clear(e.u(), 2, -44, -curtain.out(), 5);
                default -> masonry.clear(e.u(), 1, -16, 0, curtain.high() + 4);
            }
            engines.put(e, SiegeEngine.put(level, kind, place(e), yaw, 0));
        }
        // From the court one gets up to the walls by ladders of one's own.
        for (Works.Passage p : works.passages()) {
            if (p.kind() == Works.Kind.STAIR) {
                double v = curtain.thick() + 1.3;
                still.add(SiegeEngine.put(level, curtain.high() > 9 ? SiegeEngine.Kind.LADDER_HIGH : SiegeEngine.Kind.LADDER_LOW, new Vec3(curtain.x(p.u(), v), curtain.base(), curtain.z(p.u(), v)), yaw + 180, 1));
                hang((int) Math.round(p.u()), curtain.thick(), curtain.high() + 1, stairs);
            }
        }
        ground.forget();
        ground.tunnel(masonry.at(-(int) curtain.towers(), -curtain.out(), 0), masonry.at((int) curtain.towers(), curtain.deep(), 0));
    }

    /** @return what the battle reckons with */
    Works works() {
        return works;
    }

    /** @param at a place @return whether somebody may be holding on to it at the moment */
    public static boolean holds(BlockPos at) {
        return HELD.contains(at);
    }

    private double ground(double u, double v) {
        return battle.ground().height((int) Math.floor(curtain.x(u, v)), (int) Math.floor(curtain.z(u, v)));
    }

    private Vec3 place(Works.Engine e) {
        double v = e.v();
        // The middle of its wheels, not the stone its front has just reached.
        double y = e.kind() == Works.Kind.LADDER ? ground(e.u(), v) : (ground(e.u(), v - 1.5) + ground(e.u(), v - 4.5)) / 2;
        return new Vec3(curtain.x(e.u(), v), y, curtain.z(e.u(), v));
    }

    /** Puts something to hold on to before the wall, or behind it, from the ground up. */
    private void hang(int u, int v, int high, List<BlockPos> into) {
        BlockPos foot = masonry.at(u, v, 0);
        for (int y = -1; y <= high; y++) {
            put(foot.above(y), false, into);
        }
    }

    private void put(BlockPos at, boolean floor, List<BlockPos> into) {
        if (level.getBlockState(at).isAir()) {
            level.setBlock(at, DynastyBlocks.RUNGS.defaultBlockState().setValue(Rungs.FLOOR, floor), Block.UPDATE_CLIENTS);
            into.add(at.immutable());
            HELD.add(at.immutable());
        }
    }

    private void take(List<BlockPos> from) {
        for (BlockPos p : from) {
            if (level.getBlockState(p).is(DynastyBlocks.RUNGS)) {
                level.removeBlock(p, false);
            }
            HELD.remove(p);
        }
        from.clear();
    }

    // ---- as it goes on

    void tick() {
        time++;
        engines.forEach((e, body) -> {
            Vec3 to = place(e);
            boolean moves = to.distanceToSqr(body.position()) > 1e-6;
            if (moves) {
                // Over a bump it goes gently.
                double y = body.getY() + Math.clamp(to.y - body.getY(), -0.08, 0.08);
                body.setPos(to.x, Math.abs(to.y - body.getY()) > 3 ? to.y : y, to.z);
                if (e.kind() != Works.Kind.LADDER && time % 38 == 0) {
                    sound(DynastySounds.SIEGE_ROLL, body.position().add(0, 1, 0), 1.6F, 0.92F + level.getRandom().nextFloat() * 0.16F);
                }
            }
            switch (e.kind()) {
                case LADDER -> body.raise(e.way().open() ? 1 - 0.3 * e.way().pushed() : e.raised());
                case TOWER -> body.raise(e.way().open() ? 1 : 0);
                default -> { }
            }
        });
        drops.removeIf(this::falls);
    }

    private boolean falls(Drop d) {
        d.falls++;
        HumanoidNpc on = battle.bodies().get(d.at);
        Vec3 now = d.stone.position();
        Vec3 to = new Vec3(d.at.x(), curtain.base(), d.at.z());
        double t = d.falls / (double) FALL;
        d.stone.setPos(now.x + (to.x - now.x) * 0.2, now.y - 0.9 * t * 1.9 * curtain.high() / FALL, now.z + (to.z - now.z) * 0.2);
        if (d.falls < FALL && d.stone.getY() > curtain.base() + 1.4) {
            return false;
        }
        Vec3 at = d.stone.position();
        show(SiegeFx.Kind.STONE, at, new Vec3(0, 1, 0));
        sound(DynastySounds.SIEGE_STONE, at, 1.4F, 1);
        HumanoidNpc by = battle.bodies().get(d.by);
        if (on != null && on.isAlive()) {
            Combat.wound(level, on, by, STONE);
        }
        level.players().stream().filter(p -> battle.side(p) == 0 && p.position().distanceTo(at) < 1.5).forEach(p -> Combat.wound(level, p, by, STONE * 0.7));
        d.stone.discard();
        return true;
    }

    /** Everything that was brought goes. What is broken stays broken. */
    void close() {
        engines.values().forEach(SiegeEngine::discard);
        still.forEach(SiegeEngine::discard);
        drops.forEach(d -> d.stone.discard());
        rungs.values().forEach(this::take);
        take(stairs);
    }

    // ---- what the works report

    private void show(SiegeFx.Kind kind, Vec3 at, Vec3 way) {
        show(level, kind, at, way);
    }

    /** Shows something breaking to whoever is near enough. */
    static void show(ServerLevel level, SiegeFx.Kind kind, Vec3 at, Vec3 way) {
        SiegeFx fx = new SiegeFx(kind, at, way);
        level.players().stream().filter(p -> p.position().distanceTo(at) < 180).forEach(p -> net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, fx));
    }

    private void sound(SoundEvent what, Vec3 at, float loud, float pitch) {
        level.playSound(null, at.x, at.y, at.z, what, SoundSource.NEUTRAL, loud, pitch);
    }

    private Vec3 out() {
        return new Vec3(-curtain.inX(), 0, -curtain.inZ());
    }

    @Override
    public void rammed(double left) {
        engines.forEach((e, body) -> {
            if (e.kind() == Works.Kind.GATE) {
                body.stroke();
            }
        });
        Vec3 at = Vec3.atCenterOf(masonry.knocker());
        show(SiegeFx.Kind.RAM, at, out());
        sound(DynastySounds.SIEGE_RAM, at, 4.5F, 0.94F + 0.1F * level.getRandom().nextFloat());
        if (left > 0) {
            masonry.hew(left);
        }
    }

    @Override
    public void broken() {
        masonry.hew(0);
        battle.ground().forget();
        Vec3 at = Vec3.atCenterOf(masonry.knocker());
        show(SiegeFx.Kind.GATE, at, new Vec3(curtain.inX(), 0, curtain.inZ()));
        sound(DynastySounds.SIEGE_GATE, at, 6, 1);
        battle.news("gate");
    }

    @Override
    public void raised(Works.Engine ladder) {
        List<BlockPos> hold = rungs.computeIfAbsent(ladder, k -> new ArrayList<>());
        hang((int) Math.round(ladder.u()), -1, curtain.high() + 1, hold);
        Vec3 at = new Vec3(curtain.x(ladder.u(), 0), curtain.base() + curtain.high() + 1, curtain.z(ladder.u(), 0));
        show(SiegeFx.Kind.THUD, at, out());
        sound(DynastySounds.SIEGE_LADDER, at, 2.4F, 1);
        if (time > 20 && rungs.values().stream().filter(r -> !r.isEmpty()).count() == 1) {
            battle.news("ladders");
        }
    }

    @Override
    public void toppled(Works.Engine ladder, List<Soldier> on) {
        take(rungs.getOrDefault(ladder, new ArrayList<>()));
        Vec3 at = new Vec3(curtain.x(ladder.u(), -curtain.high() * 0.6), curtain.base(), curtain.z(ladder.u(), -curtain.high() * 0.6));
        show(SiegeFx.Kind.THUD, at, out());
        sound(DynastySounds.SIEGE_TOPPLE, at, 3, 1);
        for (Soldier s : on) {
            HumanoidNpc npc = battle.bodies().get(s);
            if (npc != null) {
                npc.setDeltaMovement(-curtain.inX() * 0.35, 0.12, -curtain.inZ() * 0.35);
                npc.playSound(DynastySounds.Voice.HURT.of(npc), 1.2F, npc.getVoicePitch());
            }
        }
    }

    @Override
    public void docked(Works.Engine tower) {
        List<BlockPos> hold = rungs.computeIfAbsent(tower, k -> new ArrayList<>());
        int u = (int) Math.round(tower.u());
        hang(u, -4, curtain.high() + 1, hold);
        for (int i = -1; i <= 1; i++) {
            for (int v = -4; v < 0; v++) {
                if (v > -4 || i != 0) {
                    put(masonry.at(u + i, v, curtain.high()), true, hold);
                }
            }
        }
        Vec3 at = new Vec3(curtain.x(tower.u(), 1), curtain.base() + curtain.high() + 1, curtain.z(tower.u(), 1));
        show(SiegeFx.Kind.THUD, at, out());
        sound(DynastySounds.SIEGE_BRIDGE, at, 4, 1);
        battle.news("tower");
    }

    @Override
    public void stone(Soldier by, Soldier at) {
        HumanoidNpc thrower = battle.bodies().get(by);
        if (thrower == null || battle.bodies().get(at) == null || drops.size() > 6) {
            return;
        }
        SiegeEngine stone = SiegeEngine.put(level, SiegeEngine.Kind.BOULDER, new Vec3(at.x(), curtain.base() + curtain.high() + 1.2, at.z()), yaw, 0);
        drops.add(new Drop(stone, at, by));
    }

    /** @return the walls it is about */
    Masonry masonry() {
        return masonry;
    }
}
