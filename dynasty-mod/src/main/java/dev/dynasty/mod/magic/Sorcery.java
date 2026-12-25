package dev.dynasty.mod.magic;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Outcome;
import dev.dynasty.mod.block.ConjuredStone;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.BoundBlade;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.people.Retinue;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.vault.VaultDirector;
import dev.dynasty.mod.work.Worksites;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Moment;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.magic.Spell;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The spells of a player that throw nothing: what each of them does to the world. Whether it can be done at all is known before any mana is spent. */
public final class Sorcery {
    /** Blocks around somebody in which their company shares in what they cast. */
    static final double COMPANY = 12;
    private static final int SECOND = 20;
    /** Cosine of the angle beside the crosshair at which lightning still finds somebody. */
    private static final double AIM = 0.955;
    /** How much of the power of the caster goes into what cannot simply be multiplied, and the most that stone can stop. */
    private static final double TOUGHER = 0.3;
    private static final double HARDEST = 0.6;
    /** Ticks for which the fallen can still be called back, and how many of them are remembered. */
    private static final int WARM = 700;
    private static final int GRAVES = 24;

    /** Somebody who fell. */
    private record Fallen(ServerLevel level, Vec3 at, float yaw, String role, int look, long when, HumanoidNpc body) {
    }

    /** Those whose story ends with them. */
    private static final Set<String> NAMED = Set.of("rook", "vane", "hob", "hamo");

    private static final Deque<Fallen> FALLEN = new ArrayDeque<>();

    private Sorcery() {
    }

    /** What a spell will do once it is paid for. */
    @FunctionalInterface
    interface Work {
        /**
         * @param power how much stronger than written it is
         * @return how much the caster learns from it; what strikes an enemy teaches by itself
         */
        double run(double power);
    }

    /**
     * Looks whether a spell can be cast here and now.
     *
     * @param level level
     * @param hero caster
     * @param spell which
     * @param hand where it leaves the hand
     * @return what it will do; null if it cannot be done, and the caster was told why
     */
    static Work prepare(ServerLevel level, Hero hero, Spell spell, Vec3 hand) {
        ServerPlayer p = hero.player();
        double reach = spell.reaching(hero.sheet(), Campaign.rules());
        double lasting = spell.lasting(hero.sheet(), Campaign.rules()) * SECOND;
        return switch (spell.shape()) {
            case BOLT -> power -> {
                level.addFreshEntity(SpellBolt.cast(level, p, spell, hand, power, reach));
                return 0;
            };
            case MEND -> power -> {
                double needed = hero.wounds();
                heal(level, hero, p, spell.measure("heal") * power, spell.id());
                Combat.of(p).fighter().refresh(hero.sheet().boon(Campaign.rules(), Boon.SECOND_WIND));
                double share = hero.sheet().boon(Campaign.rules(), Boon.COMMUNION);
                if (share > 0) {
                    hero.company().near(COMPANY * reach).forEach(f -> heal(level, hero, f, spell.measure("heal") * power * share, spell.id()));
                }
                return 0.6 + Math.min(1.4, needed / 40);
            };
            case CHAIN -> power -> {
                chain(level, hero, spell, hand, power, reach);
                return 0;
            };
            case STARFALL -> {
                Vec3 at = ground(level, p, spell.measure("reach") * reach);
                yield at == null ? refuse(hero, "far") : power -> {
                    SpellSign.write(level, p, spell, at, power, spell.measure("radius"), (int) (spell.measure("delay") * SECOND));
                    return 0;
                };
            }
            case CLEANSE -> power -> {
                double needed = p.isOnFire() || Auras.on(p).has(AuraState.Mark.BLEEDING) || !p.getActiveEffects().isEmpty() ? 1.2 : 0;
                for (LivingEntity who : friends(hero, spell.measure("reach") * reach)) {
                    Auras.on(who).cleanse((int) (spell.measure("seconds") * lasting));
                    heal(level, hero, who, spell.measure("heal") * power, spell.id());
                    Magic.show(level, new SpellFx(SpellFx.Kind.CLEANSE, spell.id(), who.getId(), who.position(), 1));
                }
                return 0.5 + needed;
            };
            case RADIANCE -> power -> radiance(level, hero, spell, power, reach);
            case WARD -> power -> {
                double points = spell.measure("points") * power;
                int ticks = (int) (spell.measure("seconds") * lasting);
                Auras.on(p).ward(points, ticks);
                wrap(level, p, spell);
                double share = hero.sheet().boon(Campaign.rules(), Boon.CIRCLE, Skill.WARDING);
                if (share > 0) {
                    for (HumanoidNpc f : hero.company().near(COMPANY)) {
                        Auras.on(f).ward(points * share, ticks);
                        wrap(level, f, spell);
                    }
                }
                return 1;
            };
            case RUNE -> {
                Vec3 at = ground(level, p, spell.measure("reach"));
                yield at == null ? refuse(hero, "far") : power -> {
                    int most = (int) (spell.measure("count") + hero.sheet().boon(Campaign.rules(), Boon.MORE, Skill.WARDING));
                    List<? extends SpellSign> own = level.getEntities(DynastyEntities.SIGN, s -> s.isRune() && s.caster() == p && !s.isRemoved());
                    own.stream().sorted(Comparator.comparingInt((SpellSign s) -> s.tickCount).reversed()).limit(Math.max(0, own.size() - most + 1)).forEach(Entity::discard);
                    SpellSign.write(level, p, spell, at, power, spell.measure("radius") * reach, (int) (spell.measure("seconds") * lasting));
                    return 0.6;
                };
            }
            case MIRROR -> power -> {
                Auras.on(p).mirror((int) (spell.measure("seconds") * lasting));
                wrap(level, p, spell);
                return 1.2;
            };
            case STONE -> power -> {
                double share = Math.min(HARDEST, spell.measure("share") * (1 + TOUGHER * (power - 1)));
                int ticks = (int) (spell.measure("seconds") * lasting);
                Auras.on(p).stone(share, spell.measure("slow"), ticks);
                fleet(hero, ticks);
                wrap(level, p, spell);
                return 1;
            };
            case LEAP -> power -> {
                hero.gifts().leapt();
                double force = spell.measure("force") * Math.min(1.5, 1 + 0.2 * (power - 1));
                Vec3 look = p.getLookAngle();
                Vec3 flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1e-6 ? Vec3.ZERO : flat.normalize().scale(force * Math.max(0.25, Math.cos(Math.toRadians(p.getXRot()))));
                p.setDeltaMovement(flat.x, spell.measure("lift") + 0.35 * Math.max(0, look.y), flat.z);
                p.syncVelocity = true;
                fleet(hero, 6 * SECOND);
                Magic.show(level, new SpellFx(SpellFx.Kind.LEAP, spell.id(), p.getId(), p.position(), 1));
                return 0.7;
            };
            case EARTH -> {
                List<BlockPos> wall = wall(level, p, spell, reach);
                yield wall.isEmpty() ? refuse(hero, "room") : power -> {
                    wall.forEach(b -> ConjuredStone.raise(level, b, (int) (spell.measure("seconds") * lasting) + level.getRandom().nextInt(12)));
                    fleet(hero, 6 * SECOND);
                    BlockPos mid = wall.get(wall.size() / 2);
                    double low = wall.stream().mapToInt(BlockPos::getY).min().orElse(mid.getY());
                    Magic.show(level, new SpellFx(SpellFx.Kind.EARTH, spell.id(), p.getId(), new Vec3(mid.getX() + 0.5, low, mid.getZ() + 0.5), (float) spell.measure("width")));
                    return 1.2;
                };
            }
            case BLADE -> !BoundBlade.fits(p) ? refuse(hero, "hands") : power -> {
                BoundBlade.call(p, (int) (spell.measure("seconds") * lasting));
                hero.gifts().bind(power);
                Magic.show(level, new SpellFx(SpellFx.Kind.CALL, spell.id(), p.getId(), hand, 0.4F));
                return 0.8;
            };
            case WOLF -> power -> {
                int most = (int) spell.measure("count") + more(hero);
                List<? extends SpiritWolf> own = level.getEntities(DynastyEntities.SPIRIT_WOLF, w -> w.getOwner() == p && w.isAlive());
                own.stream().sorted(Comparator.comparingInt((SpiritWolf w) -> w.tickCount).reversed()).limit(Math.max(0, own.size() - most + 1)).forEach(w -> w.part(level));
                SpiritWolf w = new SpiritWolf(DynastyEntities.SPIRIT_WOLF, level);
                Vec3 at = beside(level, p, w);
                w.snapTo(at.x, at.y, at.z, p.getYRot(), 0);
                w.serve(p, spell.measure("health") * power, spell.measure("harm") * power, (int) (spell.measure("seconds") * lasting));
                level.addFreshEntity(w);
                Magic.show(level, new SpellFx(SpellFx.Kind.CALL, spell.id(), w.getId(), at, 1));
                return 1.2;
            };
            case THRALL -> {
                Fallen who = nearest(level, p, spell.measure("reach"));
                yield who == null ? refuse(hero, "fallen") : power -> {
                    FALLEN.remove(who);
                    if (who.body != null && !who.body.isRemoved()) {
                        who.body.discard();
                    }
                    Retinue company = hero.company();
                    company.release((int) spell.measure("count") + more(hero) - 1);
                    HumanoidNpc t = company.raise(level, who.role, who.look, who.at, who.yaw, spell.measure("health") * power, (int) (spell.measure("seconds") * lasting));
                    Magic.show(level, new SpellFx(SpellFx.Kind.CALL, spell.id(), t.getId(), who.at, 1));
                    return 1.6;
                };
            }
        };
    }

    private static Work refuse(Hero hero, String why) {
        hero.notice("lost", Line.of("dynasty.notice.spell." + why), Line.NONE);
        return null;
    }

    private static int more(Hero hero) {
        return (int) hero.sheet().boon(Campaign.rules(), Boon.MORE, Skill.CONJURATION);
    }

    private static void fleet(Hero hero, int ticks) {
        Auras.on(hero.player()).fleet(hero.sheet().boon(Campaign.rules(), Boon.FLEET, Skill.ALTERATION), ticks);
    }

    private static void wrap(ServerLevel level, LivingEntity who, Spell spell) {
        Magic.show(level, new SpellFx(SpellFx.Kind.WRAP, spell.id(), who.getId(), who.position(), 1));
    }

    // ---- friend and foe

    /**
     * Whom magic that chooses for itself goes for. It is more careful than a blade: it leaves alone cattle, neighbours and whatever fights for the caster.
     *
     * @param caster who cast it
     * @param other somebody
     * @return whether they are an enemy
     */
    public static boolean isFoe(LivingEntity caster, LivingEntity other) {
        if (caster == null || !Combat.mayStrike(caster, other)) {
            return false;
        }
        return other instanceof HumanoidNpc || other instanceof ServerPlayer || other instanceof Enemy || Worksites.isBeast(other)
                || other instanceof Mob m && (m.getTarget() == caster || caster.getLastHurtByMob() == m);
    }

    static List<LivingEntity> foes(ServerLevel level, LivingEntity caster, Vec3 at, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), e -> e.isAlive() && isFoe(caster, e) && e.getBoundingBox().distanceToSqr(at) < radius * radius);
    }

    private static List<LivingEntity> friends(Hero hero, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        out.add(hero.player());
        hero.company().near(radius).stream().filter(n -> !n.isPermanentlyInvulnerable()).forEach(out::add);
        return out;
    }

    /**
     * Harms every enemy around a place, without a blow that could be parried.
     *
     * @param level level
     * @param by whom they have to thank for it
     * @param at where
     * @param radius blocks
     * @param type kind of harm
     * @param points points of harm
     */
    public static void shock(ServerLevel level, LivingEntity by, Vec3 at, double radius, DamageType type, double points) {
        for (LivingEntity e : foes(level, by, at, radius)) {
            Combat.wound(level, e, by, type, points);
            Vec3 away = e.position().subtract(at).multiply(1, 0, 1);
            if (away.lengthSqr() > 1e-4) {
                away = away.normalize().scale(0.35);
                e.setDeltaMovement(e.getDeltaMovement().add(away.x, 0.12, away.z));
                e.syncVelocity = true;
            }
        }
    }

    // ---- light

    /** Closes wounds, with everything the caster has learnt about it. */
    static void heal(ServerLevel level, Hero hero, LivingEntity who, double points, String id) {
        var rules = Campaign.rules();
        double much = points * (who.getHealth() < who.getMaxHealth() * Moment.FAILING ? 1 + hero.sheet().boon(rules, Boon.DESPERATION) : 1);
        double over = much - (who.getMaxHealth() - who.getHealth()) * Combat.POINTS;
        Magic.mend(level, who, much, id);
        Auras.on(who).glow(much * hero.sheet().boon(rules, Boon.AFTERGLOW));
        Auras.on(who).thicken(over * hero.sheet().boon(rules, Boon.OVERFLOW), much, 15 * SECOND);
    }

    private static double radiance(ServerLevel level, Hero hero, Spell spell, double power, double reach) {
        ServerPlayer p = hero.player();
        double radius = spell.measure("reach") * reach;
        double needed = hero.wounds();
        friends(hero, radius).forEach(f -> heal(level, hero, f, spell.measure("heal") * power, spell.id()));
        Vec3 mid = p.position().add(0, 0.9, 0);
        for (LivingEntity e : foes(level, p, mid, radius)) {
            Combat.strike(e, new Blow(new Damage(Map.of(DamageType.ARCANE, spell.measure("harm") * power)), spell.measure("poise"), 50, true, false, Combat.angle(e, mid)), p, p,
                    e.getBoundingBox().getCenter(), spell.school());
        }
        VaultDirector.struck(level, mid, radius);
        Magic.show(level, new SpellFx(SpellFx.Kind.RADIANCE, spell.id(), p.getId(), p.position(), (float) radius));
        return 0.8 + Math.min(1.2, needed / 50);
    }

    // ---- lightning

    private static void chain(ServerLevel level, Hero hero, Spell spell, Vec3 hand, double power, double far) {
        ServerPlayer p = hero.player();
        double reach = spell.measure("reach") * far;
        LivingEntity at = aimed(level, p, reach);
        if (at == null) {
            Vec3 eye = p.getEyePosition();
            BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            Magic.show(level, new SpellFx(SpellFx.Kind.ARC, spell.id(), p.getId(), hit.getLocation(), 0.5F));
            VaultDirector.struck(level, hit.getLocation(), 1);
            return;
        }
        int bodies = (int) (spell.measure("bodies") + hero.sheet().boon(Campaign.rules(), Boon.CONDUCT));
        double harm = spell.measure("harm") * power;
        Set<LivingEntity> met = new HashSet<>();
        Entity from = p;
        for (int i = 0; i < bodies && at != null; i++) {
            met.add(at);
            Vec3 mid = at.getBoundingBox().getCenter();
            Magic.show(level, new SpellFx(SpellFx.Kind.ARC, spell.id(), from.getId(), mid, 1));
            Combat.strike(at, new Blow(new Damage(Map.of(DamageType.ARCANE, harm)), spell.measure("poise"), 35, false, true, Combat.angle(at, from.position())), p, p, mid, spell.school());
            harm *= spell.measure("fade");
            from = at;
            at = foes(level, p, mid, spell.measure("leap") * far).stream().filter(e -> !met.contains(e) && sees(level, p, mid, e))
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(mid))).orElse(null);
        }
        Magic.sound(level, met.iterator().next().position(), DynastySounds.impact(spell.id()), 1.2F);
    }

    private static boolean sees(ServerLevel level, Entity who, Vec3 from, Entity to) {
        return level.clip(new ClipContext(from, to.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
    }

    /** Whoever is nearest to where the caster looks. */
    private static LivingEntity aimed(ServerLevel level, ServerPlayer p, double reach) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        LivingEntity best = null;
        double most = AIM;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach), e -> e.isAlive() && Combat.mayStrike(p, e))) {
            AABB b = e.getBoundingBox();
            Vec3 way = b.getCenter().subtract(eye);
            if (way.length() > reach + 1) {
                continue;
            }
            // Whoever is right under the crosshair comes first, however large they are.
            double cos = b.inflate(0.15).clip(eye, eye.add(look.scale(reach))).isPresent() ? 2 - way.length() / (2 * reach) : way.normalize().dot(look);
            if (cos > most && sees(level, p, eye, e)) {
                most = cos;
                best = e;
            }
        }
        return best;
    }

    // ---- ground

    /** The ground where somebody looks; null if there is none within reach. */
    private static Vec3 ground(ServerLevel level, ServerPlayer p, double reach) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 at = hit.getLocation().subtract(look.scale(0.3));
        if (hit.getType() != HitResult.Type.MISS && hit.getDirection() == Direction.UP) {
            return hit.getLocation().add(0, 0.02, 0);
        }
        // Against a wall or into the sky: whatever lies below.
        BlockHitResult down = level.clip(new ClipContext(at, at.subtract(0, reach, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return down.getType() == HitResult.Type.MISS || down.isInside() ? null : down.getLocation().add(0, 0.02, 0);
    }

    /** The free places on which a wall can stand, across the way somebody looks. */
    private static List<BlockPos> wall(ServerLevel level, ServerPlayer p, Spell spell, double far) {
        Vec3 at = ground(level, p, spell.measure("reach") * far);
        List<BlockPos> out = new ArrayList<>();
        if (at == null) {
            return out;
        }
        double yaw = Math.toRadians(p.getYRot());
        Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        int half = (int) spell.measure("width") / 2;
        Set<BlockPos> seen = new HashSet<>();
        for (double i = -half; i <= half; i += 0.5) {
            BlockPos foot = BlockPos.containing(at.add(side.scale(i)).add(0, 0.1, 0));
            // The wall follows the ground, a step up or down.
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos b = foot.above(dy);
                if (level.getBlockState(b).canBeReplaced() && level.getBlockState(b.below()).isFaceSturdy(level, b.below(), Direction.UP)) {
                    if (seen.add(b)) {
                        // The ends are lower than the middle.
                        int tall = (int) spell.measure("height") - (Math.abs(i) > half - 0.6 ? 1 : 0);
                        for (int y = 0; y < tall && isFree(level, b.above(y)); y++) {
                            out.add(b.above(y));
                        }
                    }
                    break;
                }
            }
        }
        return out;
    }

    private static boolean isFree(ServerLevel level, BlockPos at) {
        var state = level.getBlockState(at);
        // What lies there would be lost: only air gives way, and grass that stands in it does not.
        return state.isAir() && level.getEntitiesOfClass(Entity.class, new AABB(at), e -> e.isAlive() && e.isPickable()).isEmpty();
    }

    /** A free place beside somebody. */
    private static Vec3 beside(ServerLevel level, ServerPlayer p, Entity who) {
        double yaw = Math.toRadians(p.getYRot());
        for (double[] off : new double[][] {{1.6, 1.2}, {-1.6, 1.2}, {0, 2}, {1.8, 0}, {-1.8, 0}, {0, -1.6}}) {
            Vec3 at = p.position().add(Math.cos(yaw) * off[0] - Math.sin(yaw) * off[1], 0, Math.sin(yaw) * off[0] + Math.cos(yaw) * off[1]);
            for (double dy : new double[] {0, 1, -1}) {
                if (level.noCollision(who, who.getDimensions(who.getPose()).makeBoundingBox(at.add(0, dy + 0.02, 0)))) {
                    return at.add(0, dy + 0.02, 0);
                }
            }
        }
        return p.position();
    }

    // ---- those who come back

    /**
     * Somebody fell. For a while they can be called back.
     *
     * @param who the fallen
     */
    public static void fell(HumanoidNpc who) {
        if (who.purpose() instanceof Retinue.Comrade || who.role().side() == dev.dynasty.combat.Role.Side.DROWNED || who.role().size() > 1.2 || NAMED.contains(who.role().id()) || who.service() != null) {
            return;
        }
        FALLEN.addLast(new Fallen((ServerLevel) who.level(), who.position(), who.getYRot(), who.role().id(), who.look(), who.level().getGameTime(), who));
        if (FALLEN.size() > GRAVES) {
            FALLEN.removeFirst();
        }
    }

    private static Fallen nearest(ServerLevel level, ServerPlayer p, double reach) {
        for (Iterator<Fallen> i = FALLEN.iterator(); i.hasNext();) {
            Fallen f = i.next();
            if (f.level.getServer() != level.getServer() || f.level == level && level.getGameTime() - f.when > WARM) {
                i.remove();
            }
        }
        return FALLEN.stream().filter(f -> f.level == level && f.at.distanceTo(p.position()) <= reach).min(Comparator.comparingDouble(f -> f.at.distanceTo(p.position()))).orElse(null);
    }

    /**
     * Something that was called goes back.
     *
     * @param level level
     * @param what it
     * @param caller who called it; may be null
     */
    public static void parted(ServerLevel level, LivingEntity what, LivingEntity caller) {
        Vec3 at = what.getBoundingBox().getCenter();
        String id = what instanceof SpiritWolf ? "wolf_spirit" : "thrall";
        double points = caller instanceof ServerPlayer p && Heroes.of(p) instanceof Hero h && h.isMade() ? h.sheet().boon(Campaign.rules(), Boon.PARTING) : 0;
        if (points > 0) {
            shock(level, caller, at, 3, DamageType.ARCANE, points);
        }
        Magic.show(level, new SpellFx(SpellFx.Kind.PART, id, what.getId(), what.position(), points > 0 ? 1.6F : 1));
        Magic.sound(level, at, DynastySounds.impact(id), 0.7F);
    }
}
