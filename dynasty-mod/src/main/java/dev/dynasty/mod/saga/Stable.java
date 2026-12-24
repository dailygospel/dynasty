package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.rpg.company.Mount;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** A player's own horse. It comes when it is called, and waits where it is left. */
public final class Stable {
    /** Ticks between two whistles. */
    private static final int BREATH = 30;
    private static final double NEAR = 3.4;
    /**
     * Where it halts, in blocks before its rider and to their right: in view, and with the stirrup where a foot can find
     * it. If something stands in the first place it takes the next.
     */
    private static final double[][] HALTS = {{2.6, 1.4}, {2.6, -1.4}, {3.4, 0}, {1.8, 2.4}, {1.8, -2.4}, {4.6, 2}, {4.6, -2}};
    /** Where the first horse stands when the story opens: beside the road ahead, not across it, and clear of the sword arm if it can be. */
    private static final double[][] WAITS = {{4, -3}, {4, 3}, {2.6, -3}, {2.6, 3}, {5, 0}};
    private static final double THERE = 1.8;
    /** Blocks before its rider that it has to be at least: from behind it passes close by, and does not stop there. */
    private static final double SEEN = 0.8;
    private static final double CLOSE = 4.6;
    /** Ticks it tries to get exactly there. */
    private static final int PATIENCE = 300;
    /** So far away that it is quicker to let it come from somewhere else. */
    private static final double FAR = 64;
    private static final double HURRY = 1.9;
    /** So near that nobody has to be told where it is. */
    private static final double BESIDE = 8;

    private final Hero hero;
    private Warhorse horse;
    private boolean called;
    private int last = -BREATH;

    Stable(Hero hero) {
        this.hero = hero;
    }

    /** The player whistles. */
    void whistle() {
        ServerPlayer p = hero.player();
        if (p.tickCount - last < BREATH && p.tickCount >= last || p.isPassenger()) {
            return;
        }
        last = p.tickCount;
        Mount m = hero.saga().horse().orElse(null);
        if (m == null) {
            hero.notice("lost", Line.of("dynasty.horse.none"), Line.of("dynasty.horse.none.text"));
            return;
        }
        p.level().playSound(null, p, DynastySounds.WHISTLE, SoundSource.PLAYERS, 1.4F, 0.97F + p.getRandom().nextFloat() * 0.06F);
        long today = hero.campaign().day();
        if (!m.isSound(today)) {
            hero.notice("lost", Line.of("dynasty.horse.lame"), Line.of("dynasty.horse.lame.text", m.lame() - today));
            return;
        }
        if (horse == null || horse.isRemoved() || !horse.isAlive() || horse.distanceTo(p) > FAR) {
            fetch(p, m);
        }
        called = horse != null;
    }

    /** It comes from where nobody is looking. */
    private void fetch(ServerPlayer p, Mount m) {
        ServerLevel level = hero.campaign().level();
        if (p.level() != level || !Footing.outside(level, p.blockPosition().above())) {
            hero.notice("lost", Line.of("dynasty.horse.inside"), Line.NONE);
            return;
        }
        Vec3 at = null;
        for (int i = 0; i < 48 && at == null; i++) {
            double a = Math.toRadians(p.getYRot()) + Math.PI + (p.getRandom().nextDouble() - 0.5) * (0.8 + i * 0.1);
            double r = 16 + p.getRandom().nextDouble() * 12 - i * 0.2;
            BlockPos g = Footing.ground(level, (int) Math.floor(p.getX() - Math.sin(a) * r), (int) Math.floor(p.getZ() + Math.cos(a) * r));
            if (Math.abs(g.getY() - p.getY()) < 9 && fits(level, m.kind(), Vec3.atBottomCenterOf(g))) {
                at = Vec3.atBottomCenterOf(g);
            }
        }
        if (at == null) {
            hero.notice("lost", Line.of("dynasty.horse.no_way"), Line.NONE);
            return;
        }
        put(level, m, at, (float) Math.toDegrees(Math.atan2(-(p.getX() - at.x), p.getZ() - at.z)));
    }

    private void put(ServerLevel level, Mount m, Vec3 at, float yaw) {
        away();
        horse = Horses.create(level, m.kind());
        horse.setCoat(m.coat());
        horse.setBreed(m.breed());
        horse.setOwner(hero.player());
        horse.snapTo(at.x, at.y, at.z, yaw, 0);
        level.addFreshEntity(horse);
    }

    /** Everybody sets out with a horse, if not with a good one. It stands beside them where there is room, and else comes when it is called. */
    void first() {
        ServerPlayer p = hero.player();
        ServerLevel level = hero.campaign().level();
        List<String> names = Campaign.rules().horses();
        keep(new Mount(Mount.FIRST, p.getRandom().nextInt(Warhorse.COATS), names.get(p.getRandom().nextInt(names.size()))));
        if (p.level() != level) {
            return;
        }
        double yaw = Math.toRadians(p.getYRot());
        for (double[] h : WAITS) {
            double x = p.getX() - Math.sin(yaw) * h[0] - Math.cos(yaw) * h[1];
            double z = p.getZ() + Math.cos(yaw) * h[0] - Math.sin(yaw) * h[1];
            BlockPos g = Footing.ground(level, Mth.floor(x), Mth.floor(z));
            Vec3 at = new Vec3(x, g.getY(), z);
            if (Math.abs(at.y - p.getY()) < 2.5 && fits(level, Mount.FIRST, at)) {
                // Broadside on, so that nobody takes it for a stranger's.
                put(level, hero.saga().horse().orElseThrow(), at, p.getYRot() + (h[1] > 0 ? -70 : 70));
                return;
            }
        }
    }

    private static boolean fits(ServerLevel level, String kind, Vec3 at) {
        return level.getFluidState(BlockPos.containing(at)).isEmpty()
                && level.noCollision(Horses.kinds().get(kind).getDimensions().makeBoundingBox(at.add(0, 0.2, 0)));
    }

    /**
     * @param from where the player is
     * @return the horse, if it stands somewhere and is worth looking for; null otherwise
     */
    Warhorse apart(BlockPos from) {
        return horse == null || horse.isRemoved() || !horse.isAlive() || horse.isVehicle() || horse.blockPosition().closerThan(from, BESIDE) ? null : horse;
    }

    void tick() {
        ServerPlayer p = hero.player();
        if (!called || p.tickCount % 10 != 0) {
            return;
        }
        if (horse == null || horse.isRemoved() || !horse.isAlive() || horse.isVehicle()) {
            called = false;
        } else if (come(horse, p) || horse.distanceTo(p) < NEAR && p.tickCount - last > PATIENCE) {
            called = false;
            horse.getNavigation().stop();
        }
    }

    /**
     * Sends a horse to somebody. Call it a few times a second, because they may walk on.
     *
     * @param horse horse
     * @param to who whistled
     * @return whether it is there
     */
    public static boolean come(Warhorse horse, Player to) {
        double pace = horse.distanceTo(to) > 9 ? HURRY : 1.2;
        double yaw = Math.toRadians(to.getYRot());
        double x = -Math.sin(yaw);
        double z = Math.cos(yaw);
        Vec3 off = horse.position().subtract(to.position());
        boolean seen = off.x * x + off.z * z > SEEN;
        if (seen && off.length() < CLOSE && horse.getNavigation().isDone()) {
            // As near as it could get, or it stood there all along.
            return true;
        }
        for (double[] h : HALTS) {
            Vec3 at = to.position().add(x * h[0] - z * h[1], 0, z * h[0] + x * h[1]);
            BlockPos ground = Footing.ground((ServerLevel) to.level(), Mth.floor(at.x), Mth.floor(at.z));
            Vec3 halt = new Vec3(at.x, ground.getY(), at.z);
            if (seen && horse.position().distanceTo(halt) < THERE) {
                return true;
            }
            if (Math.abs(halt.y - to.getY()) < 2.5 && to.level().noCollision(horse, horse.getDimensions(horse.getPose()).makeBoundingBox(halt.add(0, 0.1, 0)))) {
                Path way = horse.getNavigation().createPath(halt.x, halt.y, halt.z, 1);
                if (way != null && way.canReach()) {
                    horse.getNavigation().moveTo(way, pace);
                    return false;
                }
            }
        }
        horse.getNavigation().moveTo(to, 2, pace);
        return false;
    }

    /** Somebody struck it down; it lives, but it will not carry anybody for a while. */
    public void struck() {
        hero.saga().horse().ifPresent(m -> {
            hero.saga().horse(m.struck(hero.campaign().day()));
            hero.notice("lost", Line.of("dynasty.horse.struck"), Line.of("dynasty.horse.struck.text", Mount.REST));
        });
    }

    /**
     * Makes a horse the player's.
     *
     * @param bought horse
     */
    void keep(Mount bought) {
        away();
        hero.saga().horse(bought);
        hero.notice("company", Line.of("dynasty.horse.yours", bought.name()), Line.of("dynasty.horse.yours.text"));
    }

    /**
     * A wild horse has given in. Whatever horse its new owner had waits in the stables of any town from now on.
     *
     * @param wild the horse; its rider sits on the same one, broken in, afterwards
     */
    public void tame(Warhorse wild) {
        ServerPlayer p = hero.player();
        List<String> names = Campaign.rules().horses();
        Mount now = new Mount(wild.steed().id(), wild.coat(), 0, names.get(p.getRandom().nextInt(names.size())), wild.breed());
        Mount old = hero.saga().horse().filter(m -> !m.isHumble()).orElse(null);
        hero.saga().ride(now);
        Vec3 at = wild.position();
        float yaw = wild.getYRot();
        p.stopRiding();
        wild.discard();
        put((ServerLevel) wild.level(), now, at, yaw);
        p.startRiding(horse, true, false);
        hero.notice("company", Line.of("dynasty.horse.yours", now.name()), old == null ? Line.of("dynasty.horse.yours.text") : Line.of("dynasty.horse.stabled", old.name().isEmpty() ? "@entity.dynasty." + old.kind() : old.name()));
        hero.sync();
    }

    /** @param which place among the horses in the stables of the one that is wanted */
    void fetch(int which) {
        away();
        hero.saga().ride(hero.saga().stabled().remove(which));
    }

    /** The horse goes, wherever it is. */
    void away() {
        if (horse != null && !horse.isRemoved() && horse.isAlive()) {
            horse.discard();
        }
        horse = null;
        called = false;
    }
}
