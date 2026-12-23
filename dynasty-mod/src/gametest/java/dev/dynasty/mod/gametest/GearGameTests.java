package dev.dynasty.mod.gametest;

import dev.dynasty.combat.Armour;
import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.combat.Gear;
import dev.dynasty.combat.Grade;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.ArmourItem;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.Kit;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.saga.Forge;
import dev.dynasty.mod.saga.Hero;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Gear on the body of a player: that it protects, weighs something, is remembered, and can be won. */
public final class GearGameTests {
    private static ItemStack piece(String name, Grade grade) {
        return Make.set(new ItemStack(DynastyItems.get(name)), grade);
    }

    /** The same blow takes less from somebody in better armour, and exactly as much less as the rules say. */
    @GameTest(maxTicks = 40)
    public void armourTakesItsShareOfABlow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = CombatGameTests.place(level);
        List<Swordsman> all = new ArrayList<>();
        List<Armour> worn = new ArrayList<>();
        all.add(new Swordsman(level, at, null, null, 1));
        for (String kind : Gear.KINDS) {
            for (Grade g : new Grade[] {Grade.PLAIN, Grade.MASTERWORK}) {
                Swordsman s = new Swordsman(level, at.add(all.size() * 3, 0, 0), null, null, 1);
                s.player.setItemSlot(EquipmentSlot.CHEST, piece(kind + "_armour", g));
                s.player.setItemSlot(EquipmentSlot.HEAD, piece(kind + "_helmet", g));
                all.add(s);
            }
        }
        HumanoidNpc foe = CombatGameTests.dummy(level, at.add(0, 0, 4));
        Damage harm = new Damage(Map.of(DamageType.SLASH, 40.0));
        helper.runAfterDelay(5, () -> {
            for (Swordsman s : all) {
                worn.add(Kit.loadout(s.player).armour());
                float before = s.player.getHealth();
                Combat.strike(s.player, new Blow(harm, 0, 0, false, true, 0), foe, foe, s.player.getEyePosition());
                double lost = (before - s.player.getHealth()) * Combat.POINTS;
                double wanted = harm.against(worn.getLast());
                helper.assertTrue(Math.abs(lost - wanted) < 0.5, worn.size() + ": lost " + lost + " instead of " + wanted);
            }
            helper.assertTrue(worn.getFirst().resistance(DamageType.SLASH) == 0, "a shirt stops nothing");
            helper.assertTrue(Kit.effort(all.getFirst().player) == 1 && Kit.effort(all.getLast().player) > 1.1, "plate weighs nothing");
            all.forEach(Swordsman::leave);
            foe.discard();
            helper.succeed();
        });
    }

    /** Minecraft's best armour is no match for a mail hauberk, and does not add to one. */
    @GameTest
    public void minecraftsArmourDoesNotReplaceTheSmiths(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Swordsman s = new Swordsman(level, CombatGameTests.place(level), null, null, 1);
        s.player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        s.player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
        helper.runAfterDelay(3, () -> {
            // Nobody sits at this player's keyboard, so somebody has to tell them that time passes.
            s.player.doTick();
            double vanilla = Kit.loadout(s.player).armour().resistance(DamageType.SLASH);
            s.player.setItemSlot(EquipmentSlot.CHEST, piece("mail_armour", Grade.PLAIN));
            double mail = Kit.loadout(s.player).armour().resistance(DamageType.SLASH);
            helper.assertTrue(vanilla > 0 && vanilla <= 0.2, "netherite stops " + vanilla);
            helper.assertTrue(Math.abs(mail - 0.36) < 1e-6, "mail stops " + mail);
            s.leave();
            helper.succeed();
        });
    }

    /** A grade is written down with the piece, and a better sword hits harder. */
    @GameTest
    public void aGradeStaysWithThePiece(GameTestHelper helper) {
        ItemStack sword = piece("arming_sword", Grade.SUPERB);
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Tag saved = ItemStack.CODEC.encodeStart(ops, sword).getOrThrow();
        ItemStack back = ItemStack.CODEC.parse(ops, saved).getOrThrow();
        helper.assertTrue(Make.of(back) == Grade.SUPERB && ItemStack.isSameItemSameComponents(sword, back), "came back as " + back);
        WeaponItem w = (WeaponItem) back.getItem();
        helper.assertTrue(w.weapon(back).damage().total() > w.weapon().damage().total() * 1.2, "no better than plain");
        helper.assertTrue(Make.of(new ItemStack(DynastyItems.get("arming_sword"))) == Grade.PLAIN, "plain by itself");
        helper.succeed();
    }

    /** Everything the smith's book names is a real thing; pieces with a history carry their name through every grade. */
    @GameTest
    public void theSmithsBookNamesRealThings(GameTestHelper helper) {
        var book = Campaign.rules().smithing();
        List<String> all = new ArrayList<>(book.pieces().keySet());
        book.steps().values().forEach(s -> all.add(s.material()));
        Campaign.rules().shops().values().forEach(shop -> shop.stream().filter(w -> !w.item().isEmpty()).forEach(w -> all.add(w.item())));
        all.forEach(id -> helper.assertTrue(!Hero.stack(id).isEmpty(), id + " is nothing"));
        book.storied().forEach((id, s) -> {
            ItemStack stack = Forge.storied(id);
            helper.assertTrue(Make.of(stack) == s.grade() && Make.isStoried(stack), id + " has no history");
            Make.set(stack, Grade.MASTERWORK);
            helper.assertTrue(stack.getHoverName().getString().equals(s.title()), id + " is now called " + stack.getHoverName().getString());
        });
        helper.succeed();
    }

    /** Out of two hundred outlaws some leave armour behind, and most do not. */
    @GameTest(maxTicks = 60)
    public void outlawsSometimesLeaveArmour(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = CombatGameTests.place(level);
        Swordsman s = new Swordsman(level, at.add(0, 0, 9), "arming_sword", null, 1);
        // The ground has to be awake before anything can lie on it.
        helper.runAfterDelay(20, () -> robbed(level, s, at));
        helper.runAfterDelay(25, () -> {
            List<ItemEntity> left = level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(12));
            int armour = left.stream().filter(e -> e.getItem().getItem() instanceof ArmourItem).mapToInt(e -> e.getItem().getCount()).sum();
            helper.assertTrue(armour >= 4 && armour <= 50, armour + " pieces of armour from two hundred outlaws");
            left.forEach(ItemEntity::discard);
            s.leave();
            helper.succeed();
        });
    }

    private static void robbed(ServerLevel level, Swordsman s, Vec3 at) {
        for (int i = 0; i < 200; i++) {
            HumanoidNpc n = CombatGameTests.person(level, i % 2 == 0 ? "cutthroat" : "brute", at);
            n.hurtServer(level, level.damageSources().playerAttack(s.player), 10_000);
        }
    }
}
