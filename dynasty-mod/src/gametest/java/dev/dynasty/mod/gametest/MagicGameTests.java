package dev.dynasty.mod.gametest;

import dev.dynasty.mod.magic.SpellBolt;
import java.util.HashSet;
import java.util.ArrayList;
import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Damage;
import dev.dynasty.combat.DamageType;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.BoundBlade;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.AuraState;
import dev.dynasty.mod.magic.Auras;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellSign;
import dev.dynasty.mod.magic.SpiritWolf;
import dev.dynasty.mod.people.Retinue;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Perk;
import dev.dynasty.rpg.character.Skill;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The six disciplines: what every spell does to the world, whom it leaves alone, and that nothing it calls outstays its time. */
public final class MagicGameTests {
    /** A player who can cast whatever they like. */
    private static final class Mage {
        private final Swordsman body;
        private final Hero hero;
        private final ServerLevel level;
        private final Vec3 at;

        Mage(ServerLevel level, boolean master) {
            this.level = level;
            at = CombatGameTests.place(level);
            body = new Swordsman(level, at, "arming_sword", null, 1);
            hero = Heroes.of(body.player);
            hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
            if (master) {
                for (Skill s : Skill.values()) {
                    hero.sheet().practise(s, 1e6);
                    // The first of every pair, then the second.
                    Campaign.rules().perks(s).stream().sorted(java.util.Comparator.comparingInt(Perk::pair)).forEach(hero.sheet()::take);
                }
            }
            body.player.teleportTo(level, at.x, at.y, at.z, Set.of(), 0, 0, true);
            look(0);
        }

        void look(float pitch) {
            body.player.setYRot(0);
            body.player.setYHeadRot(0);
            body.player.setXRot(pitch);
        }

        void cast(String spell) {
            hero.saga().mana(500);
            Magic.release(level, body.player, spell);
        }

        double wounds() {
            return hero.wounds();
        }

        /** What the server does for a player whose game answers it. */
        void live() {
            body.player.doTick();
        }

        HumanoidNpc outlaw(double x, double z) {
            return CombatGameTests.dummy(level, at.add(x, 0, z));
        }

        void struck(double harm) {
            HumanoidNpc by = outlaw(0, -6);
            Combat.strike(body.player, new Blow(new Damage(Map.of(DamageType.ARCANE, harm)), 0, 0, false, true, 180), by, by, body.player.getEyePosition());
            by.discard();
        }

        <T extends net.minecraft.world.entity.Entity> List<T> around(Class<T> kind) {
            return level.getEntitiesOfClass(kind, new AABB(at, at).inflate(24), net.minecraft.world.entity.Entity::isAlive);
        }

        void leave() {
            around(HumanoidNpc.class).forEach(net.minecraft.world.entity.Entity::discard);
            body.leave();
        }
    }

    private static float hurt(LivingEntity who) {
        return who.getMaxHealth() - who.getHealth();
    }

    /** Practice opens every perk there is, and no perk before its time. */
    @GameTest
    public void practiceOpensEveryPerk(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), true);
        int taken = m.hero.sheet().perks().size();
        m.leave();
        helper.assertTrue(taken == Skill.values().length * Skill.PERKS, "only " + taken + " perks can be taken");
        helper.succeed();
    }

    /** A ward takes blows until it breaks, and only what is left comes through. */
    @GameTest
    public void aWardTakesBlowsUntilItBreaks(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        m.cast("ward");
        double ward = Auras.on(m.body.player).ward();
        m.struck(20);
        double first = m.wounds();
        double left = Auras.on(m.body.player).ward();
        m.struck(60);
        double second = m.wounds();
        double end = Auras.on(m.body.player).ward();
        m.leave();
        helper.assertTrue(ward > 30, "the ward holds only " + ward);
        helper.assertTrue(first < 0.01 && left < ward, "a blow went through the ward: " + first);
        helper.assertTrue(end <= 0 && second > 1 && second < 60, "the ward did not break: " + end + " left, " + second + " came through");
        helper.succeed();
    }

    /** Whoever knows a spell uses it on an enemy who is still far away: the dead of the vaults, companions, and the mages of the college. */
    @GameTest(maxTicks = 420)
    public void whoeverKnowsSpellsCastsThem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Runnable> checks = new ArrayList<>();
        List<HumanoidNpc> all = new ArrayList<>();
        for (String role : List.of("drowned_acolyte", "ash_acolyte", "idris", "dace", "ysolt", "lantern_adept", "lantern_magus")) {
            Vec3 at = CombatGameTests.place(level);
            HumanoidNpc mage = CombatGameTests.person(level, role, at);
            HumanoidNpc foe = CombatGameTests.person(level, role.endsWith("acolyte") ? "guard" : "cutthroat", at.add(0, 0, 13));
            foe.setNoAi(true);
            foe.setHealth(foe.getMaxHealth());
            foe.toughen(20);
            all.addAll(List.of(mage, foe));
            mage.setTarget(foe);
            Set<Integer> bolts = new HashSet<>();
            for (int t = 5; t < 400; t += 3) {
                helper.runAfterDelay(t, () -> level.getEntitiesOfClass(SpellBolt.class, mage.getBoundingBox().inflate(24), b -> b.getOwner() == mage).forEach(b -> bolts.add(b.getId())));
            }
            checks.add(() -> helper.assertTrue(bolts.size() >= 3, "a " + role + " has cast " + bolts.size() + " spells in twenty seconds"));
        }
        helper.runAfterDelay(405, () -> {
            all.forEach(HumanoidNpc::discard);
            checks.forEach(Runnable::run);
            helper.succeed();
        });
    }

    /** What flies at a mirror flies back at whoever sent it. */
    @GameTest(maxTicks = 80)
    public void aMirrorSendsSpellsBack(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        HumanoidNpc acolyte = CombatGameTests.person(m.level, "drowned_acolyte", m.at.add(0, 0, 7));
        acolyte.setNoAi(true);
        acolyte.setYRot(180);
        acolyte.setYHeadRot(180);
        helper.runAfterDelay(3, () -> {
            m.cast("mirror");
            Magic.release(m.level, acolyte, "firebolt");
        });
        helper.runAfterDelay(50, () -> {
            double wounds = m.wounds();
            float back = hurt(acolyte);
            m.leave();
            helper.assertTrue(wounds < 0.01, "the mirror let through " + wounds);
            helper.assertTrue(back > 0, "the bolt did not come back: " + wounds);
            helper.succeed();
        });
    }

    /** A shield raised in the last moment throws a spell back as well. */
    @GameTest(maxTicks = 60)
    public void aShieldInTimeThrowsSpellsBack(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        HumanoidNpc acolyte = CombatGameTests.person(m.level, "drowned_acolyte", m.at.add(0, 0, 7));
        acolyte.setNoAi(true);
        acolyte.setYRot(180);
        acolyte.setYHeadRot(180);
        helper.runAfterDelay(3, () -> Magic.release(m.level, acolyte, "firebolt"));
        helper.runAfterDelay(5, () -> Combat.of(m.body.player).fighter().guard(true));
        helper.runAfterDelay(40, () -> {
            float back = hurt(acolyte);
            m.leave();
            helper.assertTrue(back > 0, "the bolt did not come back");
            helper.succeed();
        });
    }

    /** A rune sleeps under a neighbour's foot and bursts under an outlaw's. */
    @GameTest(maxTicks = 120)
    public void aRuneKnowsWhomItWaitsFor(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        HumanoidNpc[] outlaw = new HumanoidNpc[1];
        HumanoidNpc neighbour = CombatGameTests.person(m.level, "commoner", m.at.add(-4, 0, 0));
        neighbour.setNoAi(true);
        helper.runAfterDelay(3, () -> {
            m.look(35);
            m.cast("runic_trap");
        });
        Vec3[] where = new Vec3[1];
        helper.runAfterDelay(5, () -> {
            List<SpellSign> runes = m.around(SpellSign.class);
            helper.assertTrue(runes.size() == 1 && runes.getFirst().isRune(), "no rune was written: " + runes.size());
            where[0] = runes.getFirst().position();
            neighbour.snapTo(where[0].x, where[0].y, where[0].z, 0, 0);
        });
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(m.around(SpellSign.class).size() == 1, "the rune burst under a neighbour");
            outlaw[0] = CombatGameTests.dummy(m.level, where[0]);
        });
        helper.runAfterDelay(60, () -> {
            boolean gone = m.around(SpellSign.class).isEmpty();
            float hurt = hurt(outlaw[0]);
            float spared = hurt(neighbour);
            m.leave();
            helper.assertTrue(gone && hurt > 0, "the rune did not burst under an outlaw: " + hurt);
            helper.assertTrue(spared <= 0, "the rune hurt a neighbour");
            helper.succeed();
        });
    }

    /** Only so many runes lie on the ground at once. */
    @GameTest(maxTicks = 40)
    public void theOldestRuneGivesWay(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        for (int i = 0; i < 5; i++) {
            int n = i;
            helper.runAfterDelay(3 + 2 * i, () -> {
                m.look(25 + 8 * n);
                m.cast("runic_trap");
            });
        }
        helper.runAfterDelay(20, () -> {
            int runes = m.around(SpellSign.class).size();
            m.leave();
            helper.assertTrue(runes == 2, runes + " runes at once");
            helper.succeed();
        });
    }

    /** A wall rises only where there is air, replaces nothing and leaves nothing behind. */
    @GameTest(maxTicks = 520)
    public void raisedEarthCrumblesAndTakesNothingAlong(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        BlockPos in = BlockPos.containing(m.at.add(0, 0, 5));
        m.level.setBlockAndUpdate(in, Blocks.OAK_PLANKS.defaultBlockState());
        m.look((float) Math.toDegrees(Math.atan2(1.6, 4.2)));
        m.cast("earthshape");
        int[] stood = {count(m)};
        helper.assertTrue(stood[0] >= 10, "the wall has only " + stood[0] + " blocks");
        helper.assertTrue(m.level.getBlockState(in).is(Blocks.OAK_PLANKS), "the wall took the place of a plank");
        helper.runAfterDelay(500, () -> {
            int left = count(m);
            boolean plank = m.level.getBlockState(in).is(Blocks.OAK_PLANKS);
            m.level.removeBlock(in, false);
            m.leave();
            helper.assertTrue(left == 0, left + " blocks of the wall are still there");
            helper.assertTrue(plank, "the plank is gone");
            helper.succeed();
        });
    }

    private static int count(Mage m) {
        BlockPos c = BlockPos.containing(m.at);
        return (int) BlockPos.betweenClosedStream(c.offset(-16, -8, -16), c.offset(16, 12, 16)).filter(p -> m.level.getBlockState(p).is(DynastyBlocks.CONJURED_STONE)).count();
    }

    /** A bound blade cannot be laid down and does not outlast its time. */
    @GameTest(maxTicks = 1400)
    public void aBoundBladeBelongsToTheHandThatCalledIt(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        m.cast("bound_blade");
        ItemStack held = m.body.player.getMainHandItem();
        helper.assertTrue(BoundBlade.is(held), "nothing came into the hand but " + held);
        m.level.addFreshEntity(new ItemEntity(m.level, m.at.x, m.at.y + 1, m.at.z, held.copy()));
        helper.runAfterDelay(2, () -> helper.assertTrue(m.around(ItemEntity.class).stream().noneMatch(i -> BoundBlade.is(i.getItem())), "a bound blade lies on the ground"));
        helper.runAfterDelay(1300, () -> {
            m.live();
            boolean left = false;
            boolean sword = false;
            for (int i = 0; i < m.body.player.getInventory().getContainerSize(); i++) {
                left |= BoundBlade.is(m.body.player.getInventory().getItem(i));
                sword |= m.body.player.getInventory().getItem(i).is(dev.dynasty.mod.combat.DynastyItems.get("arming_sword"));
            }
            m.leave();
            helper.assertTrue(!left, "the blade is still there");
            helper.assertTrue(sword, "the blade took the place of the sword");
            helper.succeed();
        });
    }

    /** A wolf that was called goes for the outlaw and leaves the neighbour alone, and goes when its time is over. */
    @GameTest(maxTicks = 1400)
    public void aSpiritWolfFightsAndGoes(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        HumanoidNpc neighbour = CombatGameTests.person(m.level, "commoner", m.at.add(-3, 0, 3));
        neighbour.setNoAi(true);
        HumanoidNpc outlaw = m.outlaw(1, 6);
        helper.runAfterDelay(3, () -> m.cast("wolf_spirit"));
        helper.runAfterDelay(6, () -> helper.assertTrue(m.around(SpiritWolf.class).size() == 1, "no wolf came"));
        helper.runAfterDelay(160, () -> {
            helper.assertTrue(hurt(outlaw) > 0 || !outlaw.isAlive(), "the wolf did not bite");
            helper.assertTrue(hurt(neighbour) <= 0, "the wolf bit a neighbour");
        });
        helper.runAfterDelay(1300, () -> {
            int left = m.around(SpiritWolf.class).size();
            m.leave();
            helper.assertTrue(left == 0, "the wolf has stayed");
            helper.succeed();
        });
    }

    /** The fallen stand up again for whoever calls them, fight those they stood with, and lie down for good. */
    @GameTest(maxTicks = 1000)
    public void theFallenServeForAWhile(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        HumanoidNpc fallen = m.outlaw(0, 3);
        HumanoidNpc other = m.outlaw(0, 7);
        fallen.setNoAi(false);
        fallen.hurtServer(m.level, m.level.damageSources().generic(), 1000);
        helper.runAfterDelay(5, () -> m.cast("thrall"));
        helper.runAfterDelay(8, () -> helper.assertTrue(thralls(m) == 1, thralls(m) + " thralls"));
        helper.runAfterDelay(260, () -> helper.assertTrue(hurt(other) > 0 || !other.isAlive(), "the thrall did not fight"));
        helper.runAfterDelay(860, () -> {
            int left = thralls(m);
            m.leave();
            helper.assertTrue(left == 0, "the thrall has stayed");
            helper.succeed();
        });
    }

    private static int thralls(Mage m) {
        return (int) m.around(HumanoidNpc.class).stream().filter(n -> n.purpose() instanceof Retinue.Comrade).count();
    }

    /** Lightning leaps from outlaw to outlaw and past a neighbour; a star falls on whoever stands under it. */
    @GameTest(maxTicks = 120)
    public void lightningAndStarsChooseTheirTargets(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        List<HumanoidNpc> outlaws = List.of(m.outlaw(0, 6), m.outlaw(3, 8), m.outlaw(5, 11));
        HumanoidNpc neighbour = CombatGameTests.person(m.level, "commoner", m.at.add(-2, 0, 7));
        neighbour.setNoAi(true);
        float[] before = new float[3];
        helper.runAfterDelay(3, () -> {
            m.look(5);
            m.cast("chain_lightning");
            for (int i = 0; i < 3; i++) {
                before[i] = hurt(outlaws.get(i));
                helper.assertTrue(before[i] > 0, "lightning did not reach outlaw " + i);
            }
            helper.assertTrue(before[2] < before[0], "lightning does not tire");
            m.look((float) Math.toDegrees(Math.atan2(1.6, 6)));
            m.cast("starfall");
        });
        helper.runAfterDelay(12, () -> helper.assertTrue(hurt(outlaws.getFirst()) <= before[0] + 0.01, "the star fell without a warning"));
        helper.runAfterDelay(50, () -> {
            boolean fell = hurt(outlaws.getFirst()) > before[0];
            float spared = hurt(neighbour);
            m.leave();
            helper.assertTrue(fell, "no star fell");
            helper.assertTrue(spared <= 0, "a neighbour was hurt");
            helper.succeed();
        });
    }

    /** Clean light takes fire, poison and bleeding away and keeps them away. */
    @GameTest(maxTicks = 60)
    public void cleansingLasts(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        var p = m.body.player;
        p.igniteForSeconds(10);
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 400));
        Auras.on(p).bleed(30, null);
        m.cast("cleanse");
        helper.assertTrue(!p.isOnFire() && !p.hasEffect(MobEffects.POISON) && !Auras.on(p).has(AuraState.Mark.BLEEDING), "something bad is left");
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 400));
        Auras.on(p).bleed(30, null);
        helper.runAfterDelay(20, () -> {
            boolean clean = !p.hasEffect(MobEffects.POISON) && !Auras.on(p).has(AuraState.Mark.BLEEDING);
            m.leave();
            helper.assertTrue(clean, "something bad took hold again");
            helper.succeed();
        });
    }

    /** Stone skin stops its share, a leap ends softly, and a ring of light throws enemies back. */
    @GameTest
    public void stoneLeapAndLight(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        m.struck(20);
        double bare = m.wounds();
        m.cast("stoneflesh");
        m.struck(20);
        double stone = m.wounds() - bare;
        HumanoidNpc outlaw = m.outlaw(0, 3);
        helper.runAfterDelay(4, () -> {
            m.cast("radiant_burst");
            double healed = m.wounds();
            float thrown = hurt(outlaw);
            m.cast("leap");
            boolean up = m.body.player.getDeltaMovement().y > 0.4;
            m.body.player.causeFallDamage(20, 1, m.level.damageSources().fall());
            double fallen = m.wounds();
            m.leave();
            helper.assertTrue(stone < bare * 0.8, "stone skin stops too little: " + stone + " of " + bare);
            helper.assertTrue(healed < bare + stone && thrown > 0, "the ring of light healed to " + healed + " and hurt " + thrown);
            helper.assertTrue(up && fallen <= healed + 0.01, "the leap hurt: " + fallen);
            helper.succeed();
        });
    }

    /** Who has learnt not to die does so once in a while, and not twice at once. */
    @GameTest(maxTicks = 60)
    public void defianceHelpsOnce(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), true);
        m.struck(5000);
        boolean alive = m.body.player.isAlive();
        helper.runAfterDelay(25, () -> {
            m.struck(5000);
            boolean again = m.body.player.isAlive();
            m.leave();
            helper.assertTrue(alive, "the first blow killed");
            helper.assertTrue(!again, "the second blow did not kill");
            helper.succeed();
        });
    }

    /** Without mana, or without a place for it, a spell does nothing and costs nothing. */
    @GameTest
    public void whatCannotBeCastCostsNothing(GameTestHelper helper) {
        Mage m = new Mage(helper.getLevel(), false);
        m.hero.saga().mana(3);
        Magic.release(m.level, m.body.player, "ward");
        double poor = Auras.on(m.body.player).ward();
        double kept = m.hero.saga().mana();
        m.hero.saga().mana(80);
        Magic.release(m.level, m.body.player, "thrall");
        double after = m.hero.saga().mana();
        m.leave();
        helper.assertTrue(poor <= 0 && kept == 3, "a ward for nothing");
        helper.assertTrue(after == 80, "a thrall that nobody could call cost mana: " + after);
        helper.succeed();
    }
}
