package dev.dynasty.mod.gametest;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Grade;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.Enchanted;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.Auras;
import dev.dynasty.mod.saga.Answers;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.work.Toil;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Work at an anvil and at a magister's table, and what the enchantments laid there do in a fight. */
public final class CraftGameTests {
    /** Somebody with a Masterwork in their hand and a town around them. */
    private static final class Smith {
        final ServerLevel level;
        final Vec3 at;
        final Swordsman body;
        final Hero hero;
        final Settlement town;

        Smith(GameTestHelper helper) {
            level = helper.getLevel();
            at = CombatGameTests.place(level);
            body = new Swordsman(level, at, "arming_sword", "heater_shield", 1);
            hero = Heroes.of(body.player);
            hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
            body.player.teleportTo(level, at.x, at.y, at.z, Set.of(), 0, 0, true);
            town = hero.campaign().sim().state().settlements().values().stream().filter(s -> s.type() == SettlementType.TOWN).findFirst().orElseThrow();
        }

        ItemStack wear(EquipmentSlot slot, String item, Grade grade) {
            ItemStack stack = Make.set(new ItemStack(DynastyItems.get(item)), grade);
            body.player.setItemSlot(slot, stack);
            return stack;
        }

        void raise() {
            hero.saga().standing().swear(hero.campaign().sim().state().kingdomOf(town).value(), 1, 0);
            hero.saga().standing().seat(true);
        }

        void hit(LivingEntity e, double harm) {
            Combat.strike(e, new Blow(new Damage(Map.of(DamageType.SLASH, harm)), 0, 0, false, false, 180), body.player, body.player, e.getEyePosition());
        }

        void leave() {
            body.leave();
        }
    }

    private static double hurt(LivingEntity who) {
        return (who.getMaxHealth() - who.getHealth()) * Combat.POINTS;
    }

    /** Only a lord with practice and a Masterwork gets anywhere at the table; then it takes coin and stays on the piece for good. */
    @GameTest
    public void craftAMagisterLaysMagicOnAMasterwork(GameTestHelper helper) {
        Smith s = new Smith(helper);
        ItemStack sword = s.wear(EquipmentSlot.MAINHAND, "arming_sword", Grade.MASTERWORK);
        s.hero.sheet().pay(5_000_000);
        helper.assertTrue(!Answers.lay(s.hero, "emberbrand", s.town.id()), "without any practice");
        s.hero.sheet().practise(Skill.ENCHANTING, 1e6);
        helper.assertTrue(!Answers.lay(s.hero, "emberbrand", s.town.id()), "for somebody of no rank");
        s.raise();
        helper.assertTrue(s.hero.saga().rank() == Rank.LORD, "is a " + s.hero.saga().rank());
        long before = s.hero.sheet().purse();
        helper.assertTrue(!Answers.lay(s.hero, "ironbound", s.town.id()), "on no armour at all");
        Make.set(sword, Grade.SUPERB);
        helper.assertTrue(!Answers.lay(s.hero, "emberbrand", s.town.id()), "on lesser steel");
        Make.set(sword, Grade.MASTERWORK);
        helper.assertTrue(s.hero.sheet().purse() == before, "paid for nothing");
        long price = Answers.enchantments(s.hero, s.town.id()).stream().filter(r -> r.id().equals("enchant:emberbrand")).findFirst().orElseThrow().buy();
        helper.assertTrue(Answers.lay(s.hero, "emberbrand", s.town.id()), "not even for a lord");
        helper.assertTrue(price > 0 && s.hero.sheet().purse() == before - price, "said " + price + " and took " + (before - s.hero.sheet().purse()));
        helper.assertTrue(Enchanted.of(sword).size() == 1, "nothing is on it");
        // It is written down with the piece, and another takes its place.
        var ops = s.level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        ItemStack back = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, sword).getOrThrow()).getOrThrow();
        helper.assertTrue(Enchanted.of(back).equals(Enchanted.of(sword)), "forgotten in a chest");
        helper.assertTrue(Answers.lay(s.hero, "rimebrand", s.town.id()) && Enchanted.of(sword).size() == 1 && Enchanted.of(sword).getFirst().id().equals("rimebrand"), "holds " + Enchanted.of(sword));
        s.leave();
        helper.succeed();
    }

    /** Three pieces of work a day, paid better by practice; the hard ones are not for beginners. */
    @GameTest
    public void craftADaysWorkIsPaidAndTeaches(GameTestHelper helper) {
        Smith s = new Smith(helper);
        long before = s.hero.sheet().purse();
        helper.assertTrue(!Answers.toil(s.hero, "armour", Skill.SMITHING, s.town.id()), "a beginner made a harness");
        helper.assertTrue(!Answers.toil(s.hero, "lamps", Skill.SMITHING, s.town.id()), "a smith mended lamps");
        for (int i = 0; i < Toil.DAILY; i++) {
            helper.assertTrue(Answers.toil(s.hero, "nails", Skill.SMITHING, s.town.id()), "no work after " + i);
        }
        helper.assertTrue(!Answers.toil(s.hero, "nails", Skill.SMITHING, s.town.id()), "worked all night");
        helper.assertTrue(s.hero.sheet().purse() > before + 100 && s.hero.sheet().get(Skill.SMITHING) > 0, "worth nothing");
        helper.assertTrue(Answers.toil(s.hero, "lamps", Skill.ENCHANTING, s.town.id()), "the table is another trade");
        s.leave();
        helper.succeed();
    }

    /** Fire burns, frost slows, lightning leaps on, and thirst heals whoever strikes. */
    @GameTest(maxTicks = 60)
    public void craftEveryBrandDoesItsPart(GameTestHelper helper) {
        Smith s = new Smith(helper);
        ItemStack sword = s.wear(EquipmentSlot.MAINHAND, "arming_sword", Grade.MASTERWORK);
        HumanoidNpc one = CombatGameTests.dummy(s.level, s.at.add(0, 0, 2));
        HumanoidNpc two = CombatGameTests.dummy(s.level, s.at.add(2, 0, 3));
        helper.runAfterDelay(4, () -> {
            s.hit(one, 10);
            double plain = hurt(one);
            one.setHealth(one.getMaxHealth());
            Enchanted.lay(sword, "emberbrand", 1, 1);
            s.hit(one, 10);
            double fire = hurt(one);
            helper.assertTrue(plain > 0 && fire > plain + 3, "fire adds " + (fire - plain));
            one.setHealth(one.getMaxHealth());
            helper.assertTrue(hurt(two) == 0, "somebody else burned");
            Enchanted.lay(sword, "stormbrand", 1, 1);
            s.hit(one, 40);
            helper.assertTrue(hurt(two) > 1, "the lightning stayed");
            one.setHealth(one.getMaxHealth());
            Enchanted.lay(sword, "rimebrand", 1, 1);
            s.hit(one, 10);
            helper.assertTrue(one.hasEffect(MobEffects.SLOWNESS), "frost does not slow");
            one.setHealth(one.getMaxHealth());
            Enchanted.lay(sword, "thirst", 1, 1);
            s.body.player.setHealth(4);
            s.hit(one, 60);
            helper.assertTrue(s.body.player.getHealth() > 4, "nothing came back");
            one.discard();
            two.discard();
            s.leave();
            helper.succeed();
        });
    }

    /** What is worn works while it is worn, and only where it belongs. */
    @GameTest(maxTicks = 120)
    public void craftEnchantedGearWorksWhileItIsWorn(GameTestHelper helper) {
        Smith s = new Smith(helper);
        ItemStack suit = s.wear(EquipmentSlot.CHEST, "mail_armour", Grade.MASTERWORK);
        Enchanted.lay(suit, "featherweave", 1, 2);
        Enchanted.lay(suit, "evergreen", 1, 2);
        double slow = s.body.player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        ItemStack sword = s.wear(EquipmentSlot.MAINHAND, "arming_sword", Grade.MASTERWORK);
        Enchanted.lay(sword, "emberbrand", 1, 1);
        helper.assertTrue(Enchanted.boon(s.body.player, Boon.EMBER) == 7 && Enchanted.boon(s.body.player, Boon.FEATHER) == 1, "gives nothing");
        s.body.player.setItemSlot(EquipmentSlot.OFFHAND, sword.copy());
        s.body.player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        helper.assertTrue(Enchanted.boon(s.body.player, Boon.EMBER) == 0, "a sword on the wrong arm burns");
        // Somebody who has just arrived counts as fresh from a fight.
        s.body.player.tickCount = 400;
        for (int i = 1; i <= 50; i++) {
            helper.runAfterDelay(i, s.body.player::doTick);
        }
        helper.runAfterDelay(51, () -> {
            helper.assertTrue(s.body.player.getAttributeValue(Attributes.MOVEMENT_SPEED) > slow, "no faster");
            helper.assertTrue(Auras.on(s.body.player).ward() >= 25, "a ward of " + Auras.on(s.body.player).ward());
            s.body.player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        });
        for (int i = 52; i <= 80; i++) {
            helper.runAfterDelay(i, s.body.player::doTick);
        }
        helper.runAfterDelay(81, () -> {
            helper.assertTrue(Math.abs(s.body.player.getAttributeValue(Attributes.MOVEMENT_SPEED) - slow) < 1e-6, "still fast without it");
            s.leave();
            helper.succeed();
        });
    }

    /** Whoever sets out has a star clock, whoever set out before there were any is given one, and nobody gets two. */
    @GameTest(maxTicks = 200)
    public void craftEverybodyHasOneStarClock(GameTestHelper helper) {
        Smith s = new Smith(helper);
        helper.assertTrue(clocks(s, 0) == 1, "sets out with " + clocks(s, 0));
        clocks(s, 1);
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(clocks(s, 0) == 0, "another one for whoever has lost theirs");
            s.hero.saga().flags().remove("star_clock");
            helper.runAfterDelay(45, () -> {
                helper.assertTrue(clocks(s, 0) == 1, "an old hand has " + clocks(s, 0));
                s.leave();
                helper.succeed();
            });
        });
    }

    private static int clocks(Smith s, int remove) {
        return s.body.player.getInventory().clearOrCountMatchingItems(i -> i.is(DynastyItems.STAR_CLOCK), remove == 0, remove, s.body.player.inventoryMenu.getCraftSlots());
    }
}
