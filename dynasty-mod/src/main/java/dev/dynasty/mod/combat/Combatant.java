package dev.dynasty.mod.combat;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Box;
import dev.dynasty.combat.FightEvent;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Outcome;
import dev.dynasty.combat.Role;
import dev.dynasty.combat.Swing;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import dev.dynasty.combat.mounted.Impact;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.combat.net.CombatFx;
import dev.dynasty.mod.combat.net.FighterState;
import dev.dynasty.mod.entity.DynastyArrow;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.stage.Sparring;
import dev.dynasty.mod.vault.VaultDirector;
import dev.dynasty.mod.war.Battles;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** Ties a {@link Fighter} to a body in the world. Server only. */
public final class Combatant {
    /** Ticks without a wound or a swing until healing begins. */
    private static final int CALM = 160;

    private final LivingEntity body;
    private final Fighter fighter;
    private FighterState sent;
    private int quiet;
    private boolean rang;
    private int calm;
    private float lastHealth;
    private boolean bared;
    /** Tick of the last dash. */
    private int dash = -1000;

    Combatant(LivingEntity body) {
        this.body = body;
        this.fighter = new Fighter(Combat.content().rules(), Kit.loadout(body));
    }

    /** @return its state in the fight */
    public Fighter fighter() {
        return fighter;
    }

    /**
     * @param ticks a short while
     * @return whether they have dashed within it
     */
    public boolean dashed(int ticks) {
        return body.tickCount - dash <= ticks;
    }

    /** Lets a tick pass: moves the fight on, strikes whoever the blade meets, tells everybody who watches. */
    public void tick() {
        fighter.equip(Kit.loadout(body));
        if (body instanceof ServerPlayer p && Heroes.of(p) instanceof Hero hero && hero.isMade()) {
            fighter.prowess(hero.prowess(fighter.loadout().weapon().type()).burdened(effort(hero.sheet(), body)));
        }
        fighter.run(body instanceof Player p && runs(p));
        fighter.tick();
        ServerLevel level = (ServerLevel) body.level();
        for (FightEvent e : fighter.drainEvents()) {
            on(level, e);
        }
        if (fighter.isCutting()) {
            cut(level);
        }
        if (body instanceof ServerPlayer) {
            unsheathe(level);
        }
        if (body instanceof ServerPlayer p && CampaignManager.simulation().isPresent()) {
            mend(p);
        }
        tell();
    }

    /**
     * @param sheet who somebody is
     * @param body their body
     * @return how much more every move costs them in what they wear; whoever knows how a harness should sit carries it more lightly
     */
    public static double effort(Sheet sheet, LivingEntity body) {
        return 1 + (Kit.effort(body) - 1) * (1 - sheet.boon(Campaign.rules(), Boon.LIGHT));
    }

    /**
     * @param who a player
     * @return whether they run or swim on their own legs, so that it costs them breath
     */
    public static boolean runs(Player who) {
        return who.isSprinting() && !who.isPassenger() && !who.getAbilities().flying && !who.isFallFlying();
    }

    /** Out of danger, wounds close slowly, and faster after a meal. Hunger has no say in it: DYNASTY has none. */
    private void mend(ServerPlayer p) {
        p.getFoodData().setFoodLevel(20);
        calm = p.getHealth() < lastHealth || fighter.act() == Act.STRIKE ? 0 : calm + 1;
        if (calm > CALM && calm % 10 == 0 && p.getHealth() < p.getMaxHealth()) {
            p.heal(0.2F * (float) Heroes.of(p).mending());
        }
        lastHealth = p.getHealth();
    }

    // ---- what happens

    private void on(ServerLevel level, FightEvent e) {
        float pitch = 0.94F + level.getRandom().nextFloat() * 0.12F;
        switch (e) {
            case FightEvent.Began(Act act) -> {
                rang = false;
                if (act == Act.CAST) {
                    sound(level, DynastySounds.gather(fighter.casting().id()), 0.8F, pitch);
                } else if (act == Act.DODGE) {
                    dash = body.tickCount;
                    sound(level, DynastySounds.DODGE, 0.7F, pitch);
                    if (body instanceof ServerPlayer p) {
                        Sparring.dodged(p);
                    }
                } else if (act == Act.DRAW) {
                    sound(level, DynastySounds.BOW_DRAW, 0.7F, pitch);
                }
            }
            case FightEvent.WoundUp w -> {
                sound(level, DynastySounds.WARNING, 0.8F, pitch);
                Vec3 at = body.getEyePosition();
                Combat.show(level, new CombatFx(CombatFx.Kind.WARNING, body.getId(), -1, at, true, false));
            }
            case FightEvent.Swung s -> {
                boolean big = s.move().heavy() || fighter.loadout().weapon().type() == WeaponClass.TWO_HANDED;
                sound(level, big ? DynastySounds.SWING_HEAVY : DynastySounds.SWING, 0.8F, pitch);
                if (isAlive(body) && level.getRandom().nextFloat() < (s.move().heavy() ? 0.9F : 0.3F)) {
                    sound(level, DynastySounds.Voice.EFFORT.of(body), 0.6F, throat());
                }
                if (!(body instanceof Player)) {
                    lunge(body, Math.min(s.move().lunge(), room()));
                }
            }
            case FightEvent.Loosed l -> {
                loose(level, l);
                if (body instanceof HumanoidNpc npc && npc.service() != null) {
                    npc.service().soldier().loosed();
                }
            }
            case FightEvent.Cast c -> Magic.release(level, body, c.casting().id());
            case FightEvent.Exhausted x -> sound(level, DynastySounds.EXHAUSTED, 0.7F, pitch);
        }
    }

    /** The drowned have no breath left to lose. */
    private static boolean isAlive(LivingEntity who) {
        return !(who instanceof HumanoidNpc npc) || npc.role().side() != Role.Side.DROWNED;
    }

    private float throat() {
        return body instanceof HumanoidNpc npc ? npc.getVoicePitch() : 0.96F + body.getRandom().nextFloat() * 0.08F;
    }

    /** A player's blade is heard as it leaves its sheath and as it goes back. */
    private void unsheathe(ServerLevel level) {
        boolean blade = fighter.loadout().weapon().isBlade();
        if (blade != bared && body.tickCount > 40) {
            sound(level, blade ? DynastySounds.DRAW : DynastySounds.SHEATHE, 0.6F, 1);
        }
        bared = blade;
    }

    private void sound(ServerLevel level, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, body, sound, body.getSoundSource(), volume, pitch);
    }

    /** Blocks a giant can lunge before it stands in its enemy. */
    private double room() {
        return body instanceof HumanoidNpc npc && npc.berth() > 0 && npc.getTarget() != null
                ? Math.max(0, npc.distanceTo(npc.getTarget()) - 1.5 - npc.berth()) : Double.MAX_VALUE;
    }

    /**
     * Carries somebody into a blow.
     *
     * @param body who
     * @param blocks how far
     */
    public static void lunge(LivingEntity body, double blocks) {
        if (body.onGround() && !body.isPassenger()) {
            double yaw = Math.toRadians(body.getYRot());
            body.setDeltaMovement(body.getDeltaMovement().add(-Math.sin(yaw) * blocks * 0.4, 0, Math.cos(yaw) * blocks * 0.4));
        }
    }

    private void loose(ServerLevel level, FightEvent.Loosed l) {
        if (body instanceof ServerPlayer p && !p.hasInfiniteMaterials()) {
            int slot = p.getInventory().findSlotMatchingItem(new ItemStack(DynastyItems.ARROW));
            if (slot < 0) {
                return;
            }
            if (gift(Boon.FRUGAL) <= level.getRandom().nextFloat()) {
                p.getInventory().removeItem(slot, 1);
            }
        }
        if (!(body instanceof HumanoidNpc npc && npc.service() != null && npc.service().battle().loosed(npc))) {
            sound(level, DynastySounds.BOW_LOOSE, 0.9F, 0.9F + 0.2F * (float) l.power());
        }
        level.addFreshEntity(DynastyArrow.shoot(level, body, fighter.loadout().weapon(), l.power(), l.spread()));
        if (gift(Boon.TWIN) > level.getRandom().nextFloat()) {
            // It was on the string with the first, so nobody picks it up twice.
            DynastyArrow twin = DynastyArrow.shoot(level, body, fighter.loadout().weapon(), l.power(), l.spread() + 1.6);
            twin.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            level.addFreshEntity(twin);
        }
    }

    private double gift(Boon boon) {
        return body instanceof ServerPlayer p && Heroes.of(p) instanceof Hero h && h.isMade() ? h.sheet().boon(Campaign.rules(), boon, Skill.ARCHERY) : 0;
    }

    // ---- the blade

    private Swing.Stand stand() {
        double size = body instanceof HumanoidNpc npc ? npc.role().size() : 1;
        return new Swing.Stand(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot(), size);
    }

    private void cut(ServerLevel level) {
        List<Swing.Blade> path = new ArrayList<>();
        Swing.path(fighter, stand(), path::add);
        if (body instanceof Player) {
            Vector3d tip = path.getLast().tip();
            VaultDirector.struck(level, new Vec3(tip.x, tip.y, tip.z), 0.9);
        }
        double reach = fighter.loadout().weapon().reach() + 2.5;
        double girth = fighter.loadout().weapon().girth();
        AABB around = body.getBoundingBox().inflate(reach);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, around, v -> Combat.mayStrike(body, v))) {
            AABB b = victim.getBoundingBox();
            Vector3d hit = contact(path, b, girth);
            if (hit == null || victim instanceof Warhorse h && h.rider() != null && meets(path, h.rider(), girth)) {
                continue;
            }
            Vec3 at = new Vec3(hit.x, hit.y, hit.z);
            if (wall(level, body.getEyePosition(), b.getCenter()) != null && wall(level, body.getEyePosition(), at) != null) {
                continue;
            }
            // A rider and a horse are one to a blade: it bites into whichever it meets first.
            Entity whole = victim.getVehicle() instanceof Warhorse h ? h : victim;
            if (fighter.claim(whole)) {
                meet(victim, at);
                if (!fighter.isCutting()) {
                    return;
                }
            }
        }
        if (!rang) {
            Swing.Blade tip = path.getLast();
            Vec3 stone = wall(level, body.getEyePosition(), new Vec3(tip.tip().x, tip.tip().y, tip.tip().z));
            if (stone != null && fighter.loadout().weapon().type() != WeaponClass.UNARMED) {
                rang = true;
                level.playSound(null, stone.x, stone.y, stone.z, DynastySounds.WALL, body.getSoundSource(), 0.5F, 1);
                Combat.show(level, new CombatFx(CombatFx.Kind.WALL, body.getId(), -1, stone, false, false));
            }
        }
    }

    private static Vector3d contact(List<Swing.Blade> path, AABB b, double girth) {
        Box box = new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
        for (int i = 1; i < path.size(); i++) {
            Vector3d hit = Swing.contact(path.get(i - 1), path.get(i), box, girth);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    /** Whoever hits the rider has not hit the horse as well. */
    private static boolean meets(List<Swing.Blade> path, LivingEntity rider, double girth) {
        return contact(path, rider.getBoundingBox(), girth) != null;
    }

    private Vec3 wall(ServerLevel level, Vec3 from, Vec3 to) {
        HitResult r = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, body));
        return r.getType() == HitResult.Type.BLOCK ? r.getLocation() : null;
    }

    private void meet(LivingEntity victim, Vec3 at) {
        Blow blow = Battles.tempered(body, victim, fighter.blow(Combat.angle(victim, body.position())), fighter.loadout().weapon());
        if (body.getVehicle() instanceof Warhorse h) {
            blow = Impact.carried(blow, h.gait());
        }
        if (body instanceof HumanoidNpc npc && npc.purpose().restraint() != 1) {
            blow = new Blow(blow.damage().scaled(npc.purpose().restraint()), blow.poiseDamage(), blow.guardDamage(), blow.heavy(), blow.missile(), blow.angle());
        }
        if (body instanceof Player p) {
            p.setLastHurtMob(victim);
        }
        Outcome o = Combat.strike(victim, blow, body, body, at);
        if (o.result() == Outcome.Result.PERFECT_BLOCK) {
            fighter.deflected();
        } else if (o.result() == Outcome.Result.BLOCKED) {
            fighter.rebuffed();
        }
    }

    // ---- telling

    private void tell() {
        FighterState now = FighterState.of(body.getId(), fighter);
        quiet++;
        boolean news = sent == null || sent.serial() != now.serial() || sent.holding() != now.holding() || !sent.clip().equals(now.clip())
                || sent.exhausted() != now.exhausted();
        boolean drift = sent != null && quiet >= 4 && (sent.stamina() != now.stamina() || sent.poise() != now.poise());
        if (news || drift) {
            sent = now;
            quiet = 0;
            for (ServerPlayer p : PlayerLookup.tracking(body)) {
                ServerPlayNetworking.send(p, now);
            }
            if (body instanceof ServerPlayer p) {
                ServerPlayNetworking.send(p, now);
            }
        }
    }
}
