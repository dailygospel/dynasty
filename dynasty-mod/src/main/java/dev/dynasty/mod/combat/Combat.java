package dev.dynasty.mod.combat;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.CombatContent;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Outcome;
import dev.dynasty.combat.mounted.Impact;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.combat.net.CombatFx;
import dev.dynasty.mod.combat.net.SiegeFx;
import dev.dynasty.mod.combat.net.FightIntent;
import dev.dynasty.mod.combat.net.FighterState;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.magic.AuraState;
import dev.dynasty.mod.magic.Auras;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.magic.SpiritWolf;
import dev.dynasty.mod.saga.Gifts;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.character.Skill;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** The server's side of every fight: who fights by DYNASTY's rules, and how blows reach them. */
public final class Combat {
    /** DYNASTY counts health in hundreds, Minecraft in twenties. */
    public static final double POINTS = 5;

    /** Armour a blow rings on. */
    private static final Set<String> STEEL = Set.of("mail", "plate");
    private static final CombatContent CONTENT = CombatContent.loadBundled();
    /** Lives as long as the entity is loaded; a fight is not worth saving. */
    private static final AttachmentType<Combatant> COMBATANT = AttachmentRegistry.create(DynastyMod.id("combatant"));

    private Combat() {
    }

    /** @return weapons, armour and animations */
    public static CombatContent content() {
        return CONTENT;
    }

    /** Registers payloads and hooks into the game. */
    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(FightIntent.TYPE, FightIntent.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FighterState.TYPE, FighterState.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CombatFx.TYPE, CombatFx.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SiegeFx.TYPE, SiegeFx.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(FightIntent.TYPE, (intent, context) -> wish(context.player(), intent));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.tickRateManager().runsNormally()) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (p.isAlive() && !p.isSpectator()) {
                        of(p).tick();
                    }
                }
            }
        });
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (fights(entity)) {
                ServerPlayNetworking.send(player, FighterState.of(entity.getId(), of((LivingEntity) entity).fighter()));
            }
        });
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) ->
                ownRules(player, target) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> !(source.is(DamageTypeTags.IS_FALL) && Gifts.of(victim) instanceof Gifts g && g.isLight()));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(Combat::meetVanilla);
        ServerLivingEntityEvents.ALLOW_DEATH.register((victim, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(Gifts.of(victim) instanceof Gifts g) || !g.defies());
    }

    /**
     * Whether an attack goes by DYNASTY's rules, so that Minecraft's own click must do nothing.
     *
     * @param player who clicks
     * @param target what is under the crosshair, or null
     * @return whether vanilla must stay out
     */
    public static boolean ownRules(Player player, Entity target) {
        return player.getMainHandItem().getItem() instanceof WeaponItem || target instanceof HumanoidNpc;
    }

    /**
     * @param entity any entity
     * @return whether it fights by DYNASTY's rules
     */
    public static boolean fights(Entity entity) {
        return entity instanceof Player || entity instanceof HumanoidNpc;
    }

    /**
     * @param entity somebody who {@linkplain #fights fights}, on the server
     * @return its side of the fight
     */
    public static Combatant of(LivingEntity entity) {
        return entity.getAttachedOrCreate(COMBATANT, () -> new Combatant(entity));
    }

    private static void wish(ServerPlayer player, FightIntent intent) {
        if (!player.isAlive() || player.isSpectator() || player.isSleeping()) {
            return;
        }
        var fighter = of(player).fighter();
        switch (intent.wish()) {
            case PRESS -> fighter.press(intent.direction());
            case RELEASE -> fighter.release();
            case GUARD_UP -> fighter.guard(true);
            case GUARD_DOWN -> fighter.guard(false);
            case DODGE -> fighter.dodge(intent.direction());
        }
    }

    // ---- blows

    /**
     * Lets a blow reach somebody.
     *
     * @param victim who
     * @param blow the blow
     * @param attacker who struck; may be null
     * @param cause what touched the victim: the attacker, or an arrow
     * @param at where
     * @return what came of it
     */
    public static Outcome strike(LivingEntity victim, Blow blow, LivingEntity attacker, Entity cause, Vec3 at) {
        return strike(victim, blow, attacker, cause, at, null);
    }

    /**
     * Lets a blow or a spell reach somebody.
     *
     * @param victim who
     * @param given the blow
     * @param attacker who struck; may be null
     * @param cause what touched the victim: the attacker, an arrow, or something they called
     * @param at where
     * @param school discipline of the spell; null for the blow of a weapon
     * @return what came of it
     */
    public static Outcome strike(LivingEntity victim, Blow given, LivingEntity attacker, Entity cause, Vec3 at, Skill school) {
        ServerLevel level = (ServerLevel) victim.level();
        Auras auras = Auras.on(victim);
        if (cause instanceof Projectile && auras.has(AuraState.Mark.MIRROR)) {
            Magic.show(level, new SpellFx(SpellFx.Kind.WARD, "mirror", victim.getId(), at, 1));
            Magic.sound(level, at, DynastySounds.WARD, 1);
            return new Outcome(Outcome.Result.PERFECT_BLOCK, 0, false);
        }
        Gifts gifts = Gifts.of(attacker);
        Blow blow = gifts != null && school == null ? gifts.sharpen(victim, given, cause) : given;
        if (auras.has(AuraState.Mark.STONE)) {
            // Nobody staggers a rock.
            blow = new Blow(blow.damage(), 0, blow.guardDamage(), blow.heavy(), blow.missile(), blow.angle());
        }
        Outcome o = fights(victim) ? of(victim).fighter().receive(blow) : new Outcome(Outcome.Result.HIT, blow.damage().total(), false);
        if (o.result() == Outcome.Result.EVADED) {
            return o;
        }
        if (victim instanceof Warhorse h) {
            // It cannot parry, and does not know what is happening; what it wears helps a little.
            o = new Outcome(Outcome.Result.HIT, Impact.HORSEFLESH * blow.damage().against(h.steed().armour()), false);
        }
        boolean warded = auras.ward() > 0;
        o = new Outcome(o.result(), Gifts.soften(victim, o.health(), at), o.staggered());
        warded &= o.health() <= 0 && o.result() == Outcome.Result.HIT;
        DamageType type = blow.damage().mainType();
        var holder = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, DynastyMod.id(type.key())));
        DamageSource source = new DamageSource(holder, cause, attacker);
        if (o.health() > 0) {
            victim.hurtServer(level, source, (float) (o.health() / POINTS));
        } else if (attacker != null) {
            victim.setLastHurtByMob(attacker);
        }
        push(victim, cause, blow, o, source);
        if (gifts != null && (o.result() == Outcome.Result.HIT || o.result() == Outcome.Result.GUARD_BROKEN)) {
            gifts.landed(victim, blow, o.health(), school);
        }
        if (Gifts.of(victim) instanceof Gifts own) {
            own.met(attacker, blow, o);
        }
        if (warded) {
            // The ward has been seen and heard already, and nothing else was touched.
            return o;
        }
        boolean shield = fights(victim) && of(victim).fighter().loadout().shield().isPresent();
        CombatFx.Kind kind = switch (o.result()) {
            case BLOCKED -> CombatFx.Kind.BLOCK;
            case PERFECT_BLOCK -> CombatFx.Kind.PERFECT;
            case GUARD_BROKEN -> CombatFx.Kind.BROKEN;
            default -> type == DamageType.FIRE || type == DamageType.FROST || type == DamageType.ARCANE ? CombatFx.Kind.SEAR : CombatFx.Kind.FLESH;
        };
        show(level, new CombatFx(kind, attacker == null ? -1 : attacker.getId(), victim.getId(), at, blow.heavy(), blow.missile()));
        float pitch = 0.92F + level.getRandom().nextFloat() * 0.16F;
        boolean steel = fights(victim) && STEEL.contains(of(victim).fighter().loadout().armour().id());
        var sound = switch (kind) {
            case BLOCK -> shield ? DynastySounds.BLOCK_WOOD : DynastySounds.BLOCK_STEEL;
            case PERFECT -> DynastySounds.PERFECT;
            case BROKEN -> DynastySounds.GUARD_BREAK;
            default -> blow.heavy() ? DynastySounds.HIT_HEAVY : steel ? DynastySounds.HIT_MAIL : DynastySounds.HIT;
        };
        if (kind != CombatFx.Kind.SEAR) {
            level.playSound(null, at.x, at.y, at.z, sound, victim.getSoundSource(), 1, pitch);
        }
        Heroes.struck(attacker, victim, blow, o, school);
        return o;
    }

    /**
     * @param attacker who strikes
     * @param victim who is in the way
     * @return whether a blow may land: comrades and good neighbours are safe from each other's blades
     */
    public static boolean mayStrike(LivingEntity attacker, LivingEntity victim) {
        if (victim == attacker || !victim.isAlive() || victim.isSpectator() || victim.isPassengerOfSameVehicle(attacker)) {
            return false;
        }
        if (victim instanceof SpiritWolf w && w.getOwner() instanceof LivingEntity caller) {
            return caller != attacker && mayStrike(attacker, caller);
        }
        if (attacker instanceof SpiritWolf w && w.getOwner() instanceof LivingEntity caller) {
            return mayStrike(caller, victim);
        }
        if (attacker instanceof Player a) {
            if (victim instanceof Warhorse h) {
                return h.rider() != null && h.owner() != a && mayStrike(attacker, h.rider());
            }
            return victim instanceof Player b ? a.canHarmPlayer(b) : !(victim instanceof HumanoidNpc npc) || npc.mayBeStruck(a);
        }
        return !(attacker instanceof HumanoidNpc npc) || npc.isEnemy(victim);
    }

    /**
     * Harms somebody without a blow: they ran into something.
     *
     * @param level level
     * @param who who is hurt
     * @param by whom they have to thank for it
     * @param points points of harm
     */
    public static void wound(ServerLevel level, LivingEntity who, LivingEntity by, double points) {
        wound(level, who, by, DamageType.PIERCE, points);
    }

    /**
     * Harms somebody without a blow.
     *
     * @param level level
     * @param who who is hurt
     * @param by whom they have to thank for it; may be null
     * @param type kind of harm
     * @param points points of harm
     */
    public static void wound(ServerLevel level, LivingEntity who, LivingEntity by, DamageType type, double points) {
        var holder = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, DynastyMod.id(type.key())));
        who.hurtServer(level, new DamageSource(holder, by, by), (float) (points / POINTS));
    }

    /**
     * A lance breaks on somebody.
     *
     * @param level level
     * @param at where
     * @param way where it was going
     */
    public static void splinter(ServerLevel level, Vec3 at, Vec3 way) {
        show(level, new CombatFx(CombatFx.Kind.LANCE, -1, -1, at.add(way.scale(0.1)), true, false));
    }


    private static void push(LivingEntity victim, Entity cause, Blow blow, Outcome o, DamageSource source) {
        double power = switch (o.result()) {
            case HIT -> blow.heavy() ? 0.55 : o.staggered() ? 0.35 : 0.16;
            case BLOCKED -> blow.heavy() ? 0.4 : 0.14;
            case GUARD_BROKEN -> 0.5;
            default -> 0;
        };
        if (power > 0) {
            Vec3 from = cause instanceof Projectile ? victim.position().subtract(cause.getDeltaMovement()) : cause.position();
            victim.knockback(power, from.x - victim.getX(), from.z - victim.getZ(), source, 0);
            // Blows push, they do not toss.
            Vec3 v = victim.getDeltaMovement();
            victim.setDeltaMovement(v.x, Math.min(v.y, 0.12), v.z);
            victim.syncVelocity = true;
        }
    }

    /**
     * Shows an effect to everybody near.
     *
     * @param level level
     * @param fx the effect
     */
    static void show(ServerLevel level, CombatFx fx) {
        for (ServerPlayer p : PlayerLookup.around(level, fx.at(), 48)) {
            ServerPlayNetworking.send(p, fx);
        }
    }

    /**
     * @param victim who is struck
     * @param from where the blow comes from
     * @return degrees between that and where the victim looks
     */
    public static double angle(LivingEntity victim, Vec3 from) {
        double want = Math.toDegrees(Math.atan2(-(from.x - victim.getX()), from.z - victim.getZ()));
        return Math.abs(Math.IEEEremainder(want - victim.getYHeadRot(), 360));
    }

    /** Wolves and skeletons know nothing of guards; this lets a guard and a dash work against them all the same. */
    private static boolean meetVanilla(LivingEntity victim, DamageSource source, float amount) {
        if (!fights(victim) || !(source.getEntity() instanceof LivingEntity attacker) || attacker == victim || amount <= 0
                || source.is(DamageTypeTags.BYPASSES_SHIELD) || source.typeHolder().unwrapKey().orElseThrow().identifier()
                .getNamespace().equals(DynastyMod.MOD_ID)) {
            return true;
        }
        Entity cause = source.getDirectEntity() == null ? attacker : source.getDirectEntity();
        boolean missile = cause instanceof Projectile;
        Vec3 from = missile ? victim.position().subtract(cause.getDeltaMovement()) : attacker.position();
        double points = amount * POINTS;
        Outcome o = of(victim).fighter().receive(new Blow(new Damage(Map.of(DamageType.BLUNT, points)), points * 0.5, points * 1.4, false, missile,
                angle(victim, from)));
        if (o.result() == Outcome.Result.HIT || o.result() == Outcome.Result.GUARD_BROKEN) {
            Vec3 on = victim.getBoundingBox().getCenter();
            if (Gifts.of(victim) instanceof Gifts own) {
                own.met(attacker, new Blow(Damage.NONE, 0, 0, false, missile, 0), o);
            }
            double left = Gifts.soften(victim, points, on);
            if (left == points) {
                return true;
            }
            // Whatever the ward and the stone let through is a wound of our own making.
            if (left > 0) {
                wound((ServerLevel) victim.level(), victim, attacker, DamageType.BLUNT, left);
            }
            return false;
        }
        if (o.connected()) {
            ServerLevel level = (ServerLevel) victim.level();
            Vec3 at = victim.getEyePosition().add(victim.getLookAngle().scale(0.6)).subtract(0, 0.4, 0);
            boolean perfect = o.result() == Outcome.Result.PERFECT_BLOCK;
            show(level, new CombatFx(perfect ? CombatFx.Kind.PERFECT : CombatFx.Kind.BLOCK, attacker.getId(), victim.getId(), at, false, missile));
            level.playSound(null, victim, perfect ? DynastySounds.PERFECT : DynastySounds.BLOCK_WOOD, victim.getSoundSource(), 1, 1);
            if (perfect && !missile) {
                attacker.knockback(0.8, victim.getX() - attacker.getX(), victim.getZ() - attacker.getZ(), source, 0);
            }
        }
        return false;
    }
}
