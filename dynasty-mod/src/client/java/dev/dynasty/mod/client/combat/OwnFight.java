package dev.dynasty.mod.client.combat;

import com.mojang.blaze3d.platform.InputConstants;
import dev.dynasty.combat.Act;
import dev.dynasty.combat.Armour;
import dev.dynasty.combat.Casting;
import dev.dynasty.combat.Direction;
import dev.dynasty.combat.FightEvent;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Guard;
import dev.dynasty.combat.Loadout;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.Combatant;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.combat.net.CombatFx;
import dev.dynasty.mod.combat.net.FightIntent;
import dev.dynasty.mod.combat.net.FighterState;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Meals;
import dev.dynasty.rpg.character.Meal;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec2;

/**
 * The player at this screen. Buttons are answered at once by a {@link Fighter} of their own, run by the same rules as the
 * server's; the server is only told which buttons were pressed and has the last word.
 */
public final class OwnFight {
    /** Keys of DYNASTY in the controls menu. */
    public static final KeyMapping.Category KEYS = KeyMapping.Category.register(DynastyMod.id("combat"));

    private static final int DASH = 7;

    private static KeyMapping dodge;
    private static LocalPlayer player;
    private static Fighter fighter;
    private static boolean pressing;
    private static boolean guarding;

    private OwnFight() {
    }

    static void register() {
        dodge = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dynasty.dodge", InputConstants.Type.KEYBOARD,
                InputConstants.KEY_LALT, KEYS));
        ClientPreAttackCallback.EVENT.register((client, who, clicks) -> {
            if (!Combat.ownRules(who, client.hitResult instanceof EntityHitResult e ? e.getEntity() : null)
                    || who.isSpectator() || who != player) {
                return false;
            }
            if (clicks > 0) {
                if (needsArrow(who)) {
                    return true;
                }
                pressing = true;
                fighter.press(heading());
                tell(FightIntent.Wish.PRESS);
            }
            return true;
        });
    }

    /** @return name of the key that dashes out of the way */
    public static Component dodge() {
        return dodge.getTranslatedKeyMessage();
    }

    /** @return the player's fighter; null outside a world */
    public static Fighter fighter() {
        return fighter;
    }

    /**
     * Begins to cast. The server is asked at the same time.
     *
     * @param slot slot of the wheel
     * @param casting gesture and timing
     */
    public static void cast(int slot, Casting casting) {
        if (fighter != null && player.isAlive() && !player.isPassenger()) {
            fighter.cast(casting);
            ClientPlayNetworking.send(new Wish(Wish.Kind.CAST, "", slot));
        }
    }

    private static boolean needsArrow(LocalPlayer who) {
        return fighter.loadout().weapon().type() == WeaponClass.BOW && !who.hasInfiniteMaterials()
                && who.getInventory().findSlotMatchingItem(new ItemStack(DynastyItems.ARROW)) < 0;
    }

    private static Direction heading() {
        Vec2 m = player.input.getMoveVector();
        return Direction.of(m.y, m.x);
    }

    private static void tell(FightIntent.Wish wish) {
        ClientPlayNetworking.send(new FightIntent(wish, heading()));
    }

    /** Before the world moves: buttons in, body carried along. */
    static void tick(Minecraft client) {
        if (client.player == null) {
            player = null;
            fighter = null;
            return;
        }
        if (client.isPaused()) {
            return;
        }
        if (client.player != player) {
            player = client.player;
            fighter = new Fighter(Combat.content().rules(), loadout());
            pressing = false;
            guarding = false;
        }
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }
        boolean free = client.gui.screen() == null;
        while (dodge.consumeClick()) {
            if (free && !player.isPassenger() && player.onGround()) {
                fighter.dodge(heading());
                tell(FightIntent.Wish.DODGE);
            }
        }
        boolean guard = free && client.options.keyUse.isDown() && mayGuard();
        if (guard != guarding) {
            guarding = guard;
            fighter.guard(guard);
            tell(guard ? FightIntent.Wish.GUARD_UP : FightIntent.Wish.GUARD_DOWN);
        }
        if (pressing && !(free && client.options.keyAttack.isDown())) {
            pressing = false;
            fighter.release();
            tell(FightIntent.Wish.RELEASE);
        }
        fighter.equip(loadout());
        Known.sheet().ifPresent(s -> fighter.prowess(s.prowess(Campaign.rules(), Hero.skill(fighter.loadout().weapon().type()))
                .nourished(Known.saga().meal(Campaign.rules(), player.level().getGameTime()).map(Meal::stamina).orElse(0.0))));
        fighter.tick();
        for (FightEvent e : fighter.drainEvents()) {
            if (e instanceof FightEvent.Swung(var move)) {
                Combatant.lunge(player, move.lunge());
            }
        }
        if (fighter.act() == Act.DODGE && fighter.actTick() < DASH) {
            dash();
        }
        Onlooker self = Onlookers.of(player);
        if (self != null) {
            self.follow(fighter);
        }
    }

    private static boolean mayGuard() {
        // Nobody eats from behind a raised shield.
        return Meals.of(player.getMainHandItem()).isEmpty() && (player.getMainHandItem().getItem() instanceof WeaponItem || player.getMainHandItem().isEmpty()
                || player.getOffhandItem().getItem() instanceof ShieldItem);
    }

    private static void dash() {
        double yaw = Math.toRadians(player.getYRot());
        double v = Fighter.DODGE_DISTANCE / DASH;
        Direction d = fighter.dodging();
        player.setDeltaMovement((-Math.sin(yaw) * d.forward() + Math.cos(yaw) * d.left()) * v, player.getDeltaMovement().y,
                (Math.cos(yaw) * d.forward() + Math.sin(yaw) * d.left()) * v);
    }

    /** What is worn matters only on the server, which reports the balance that is left. */
    private static Loadout loadout() {
        Weapon weapon = player.getMainHandItem().getItem() instanceof WeaponItem w ? w.weapon() : Combat.content().weapon("unarmed");
        Optional<Guard> shield = player.getOffhandItem().getItem() instanceof ShieldItem s ? Optional.of(s.guard()) : Optional.empty();
        return new Loadout(weapon, shield, new Armour("worn", Map.of(), 30));
    }

    static void correct(LocalPlayer who, FighterState s) {
        if (fighter != null && who == player) {
            fighter.correct(s.act(), s.stamina(), s.exhausted(), s.poise() / 100.0);
            if (Onlookers.of(who) instanceof Onlooker o) {
                o.balance(s);
            }
        }
    }

    /** The player's own blow was caught. */
    static void met(CombatFx.Kind kind) {
        if (kind == CombatFx.Kind.BLOCK) {
            fighter.rebuffed();
        } else if (kind == CombatFx.Kind.PERFECT) {
            fighter.deflected();
        }
    }

    /**
     * Slows the player down while busy fighting.
     *
     * @param who a player
     * @param input movement keys
     * @return the movement that is left
     */
    public static Vec2 pace(LocalPlayer who, Vec2 input) {
        return fighter != null && who == player && Combat.fights(who) ? input.scale((float) fighter.pace()) : input;
    }

}
