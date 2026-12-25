package dev.dynasty.mod.gametest;

import dev.dynasty.mod.block.VaultSeal;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.entity.DynastyArrow;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.Vault;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** What the first playable adds to the world: spells, and a vault that can be walked from its door to its bell. */
public final class WandererGameTests {
    private static final double FAR = 8;

    /** Fire wounds and burns, frost wounds and slows, and neither goes through a wall. */
    @GameTest(maxTicks = 100)
    public void boltsWoundAndLeaveTheirMark(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Runnable> checks = new ArrayList<>();
        for (String spell : List.of("firebolt", "frost_lance")) {
            for (boolean wall : new boolean[] {false, true}) {
                Vec3 at = CombatGameTests.place(level);
                HumanoidNpc caster = CombatGameTests.person(level, "drowned_acolyte", at);
                caster.setNoAi(true);
                caster.setYRot(0);
                caster.setYHeadRot(0);
                HumanoidNpc victim = CombatGameTests.dummy(level, at.add(0, 0, FAR));
                float before = victim.getHealth();
                for (int x = -2; wall && x <= 2; x++) {
                    for (int y = 0; y < 5; y++) {
                        level.setBlockAndUpdate(BlockPos.containing(at.x + x, at.y + y, at.z + FAR / 2), Blocks.STONE.defaultBlockState());
                    }
                }
                boolean[] marked = new boolean[1];
                helper.runAfterDelay(3, () -> Magic.release(level, caster, spell));
                for (int t = 4; t < 40; t++) {
                    helper.runAfterDelay(t, () -> marked[0] |= spell.equals("firebolt") ? victim.isOnFire() : victim.hasEffect(MobEffects.SLOWNESS));
                }
                checks.add(() -> {
                    helper.assertTrue(victim.getHealth() < before != wall, spell + (wall ? " went through a wall" : " did not wound"));
                    helper.assertTrue(marked[0] != wall, spell + (wall ? " worked through a wall" : " left no mark"));
                    caster.discard();
                    victim.discard();
                });
            }
        }
        helper.runAfterDelay(45, () -> {
            checks.forEach(Runnable::run);
            helper.succeed();
        });
    }

    /** A bolt leaves the hand, beside the eyes, and still meets whatever the eyes look at, near or far, in the middle or at the edge. */
    @GameTest(maxTicks = 200)
    public void boltsGoWhereTheEyesLook(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> missed = new ArrayList<>();
        double[][] aims = {{0, 1.62}, {0, 0.9}, {0.24, 1.3}, {-0.24, 1.3}, {0, 1.78}};
        for (double far : new double[] {1, 2, 3.5, 6, 9, 15}) {
            Vec3 at = CombatGameTests.place(level);
            HumanoidNpc caster = CombatGameTests.person(level, "drowned_acolyte", at);
            caster.setNoAi(true);
            HumanoidNpc victim = CombatGameTests.dummy(level, at.add(0, 0, far));
            for (int k = 0; k < aims.length; k++) {
                double[] aim = aims[k];
                String name = far + " blocks away, " + aim[0] + " aside, " + aim[1] + " up";
                helper.runAfterDelay(3 + 30 * k, () -> {
                    victim.setHealth(victim.getMaxHealth());
                    Vec3 to = new Vec3(victim.getX() + aim[0], victim.getY() + aim[1] * victim.getBbHeight() / 1.8, victim.getZ()).subtract(caster.getEyePosition());
                    caster.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                    caster.setYHeadRot(caster.getYRot());
                    caster.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
                    Magic.release(level, caster, "frost_lance");
                });
                helper.runAfterDelay(3 + 30 * k + 28, () -> {
                    if (victim.getHealth() >= victim.getMaxHealth()) {
                        missed.add(name);
                    }
                    victim.snapTo(at.x, at.y, at.z + far, 180, 0);
                });
            }
            helper.runAfterDelay(180, () -> {
                caster.discard();
                victim.discard();
            });
        }
        helper.runAfterDelay(182, () -> {
            helper.assertTrue(missed.isEmpty(), "missed " + missed);
            helper.succeed();
        });
    }

    /** Wherever somebody stands, no bolt and no arrow passes through them between two ticks. */
    @GameTest(maxTicks = 420)
    public void boltsAndArrowsPassThroughNobody(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> missed = new ArrayList<>();
        for (boolean arrow : new boolean[] {false, true}) {
            Vec3 at = CombatGameTests.place(level);
            HumanoidNpc shooter = CombatGameTests.person(level, "drowned_acolyte", at);
            shooter.setNoAi(true);
            shooter.setYRot(0);
            shooter.setYHeadRot(0);
            HumanoidNpc victim = CombatGameTests.dummy(level, at.add(0, 0, 5));
            for (int k = 0; k < 36; k++) {
                double far = (arrow ? 7.2 : 4) + k * 0.05;
                helper.runAfterDelay(3 + k * 11, () -> {
                    victim.snapTo(at.x, at.y, at.z + far, 180, 0);
                    victim.setHealth(victim.getMaxHealth());
                    if (arrow) {
                        level.addFreshEntity(DynastyArrow.shoot(level, shooter, Combat.content().weapon("hunting_bow"), 1, 0));
                    } else {
                        Magic.release(level, shooter, "firebolt");
                    }
                });
                helper.runAfterDelay(3 + k * 11 + 10, () -> {
                    if (victim.getHealth() >= victim.getMaxHealth()) {
                        missed.add("%s %.2f".formatted(arrow ? "arrow" : "bolt", far));
                    }
                });
            }
            helper.runAfterDelay(410, () -> {
                shooter.discard();
                victim.discard();
            });
        }
        helper.runAfterDelay(412, () -> {
            helper.assertTrue(missed.isEmpty(), "went through somebody: " + missed);
            helper.succeed();
        });
    }

    /** Fire that bursts against a wall burns whoever stands before it, and nobody behind it. */
    @GameTest(maxTicks = 100)
    public void fireDoesNotBurstThroughWalls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = CombatGameTests.place(level);
        BlockPos wall = BlockPos.containing(at).offset(0, 0, 8);
        BlockPos.betweenClosed(wall.offset(-4, 0, 0), wall.offset(4, 4, 0)).forEach(p -> level.setBlockAndUpdate(p, Blocks.STONE_BRICKS.defaultBlockState()));
        HumanoidNpc shooter = CombatGameTests.person(level, "drowned_acolyte", at);
        shooter.setNoAi(true);
        shooter.setYRot(0);
        shooter.setYHeadRot(0);
        HumanoidNpc before = CombatGameTests.dummy(level, at.add(1.2, 0, 7));
        HumanoidNpc behind = CombatGameTests.dummy(level, at.add(0, 0, 9));
        helper.runAfterDelay(5, () -> Magic.release(level, shooter, "firebolt"));
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(before.getHealth() < before.getMaxHealth(), "a burst does not reach who stands beside it");
            helper.assertTrue(behind.getHealth() >= behind.getMaxHealth(), "a burst goes through a wall");
            List.of(shooter, before, behind).forEach(HumanoidNpc::discard);
            BlockPos.betweenClosed(wall.offset(-4, 0, 0), wall.offset(4, 4, 0)).forEach(p -> level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState()));
            helper.succeed();
        });
    }

    /** A player's arrows and spells spare whom their sword would spare, and fly on to the outlaw behind them. */
    @GameTest(maxTicks = 100)
    public void arrowsAndSpellsSpareTheInnocent(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Runnable> checks = new ArrayList<>();
        for (String what : List.of("arrow", "firebolt", "frost_lance")) {
            for (String role : List.of("commoner", "guard")) {
                Vec3 at = CombatGameTests.place(level);
                Swordsman archer = new Swordsman(level, at, "hunting_bow", null, 1);
                HumanoidNpc innocent = CombatGameTests.person(level, role, at.add(0, 0, 4));
                HumanoidNpc outlaw = CombatGameTests.person(level, "cutthroat", at.add(0, 0, 7));
                innocent.setNoAi(true);
                outlaw.setNoAi(true);
                helper.runAfterDelay(5, () -> {
                    if (what.equals("arrow")) {
                        level.addFreshEntity(DynastyArrow.shoot(level, archer.player, Combat.content().weapon("hunting_bow"), 1, 0));
                    } else {
                        // Only a character of their own has anything to cast with.
                        Heroes.of(archer.player).begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
                        archer.player.teleportTo(level, at.x, at.y, at.z, Set.of(), 0, 0, true);
                        Magic.release(level, archer.player, what);
                    }
                });
                checks.add(() -> {
                    archer.leave();
                    boolean spared = innocent.getHealth() >= innocent.getMaxHealth();
                    boolean met = outlaw.getHealth() < outlaw.getMaxHealth();
                    innocent.discard();
                    outlaw.discard();
                    helper.assertTrue(spared, "a player's " + what + " hurt a " + role);
                    helper.assertTrue(met, "a player's " + what + " did not get past a " + role);
                });
            }
        }
        helper.runAfterDelay(40, () -> {
            checks.forEach(Runnable::run);
            helper.succeed();
        });
    }

    /** Mend closes wounds and puts out fire. */
    @GameTest(maxTicks = 40)
    public void mendHeals(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        HumanoidNpc hurt = CombatGameTests.dummy(level, CombatGameTests.place(level));
        helper.runAfterDelay(3, () -> {
            hurt.setHealth(hurt.getMaxHealth() / 4);
            hurt.igniteForSeconds(5);
            float before = hurt.getHealth();
            Magic.release(level, hurt, "mend");
            helper.assertTrue(hurt.getHealth() > before && !hurt.isOnFire(), "mend did nothing: " + before + " to " + hurt.getHealth());
            hurt.discard();
            helper.succeed();
        });
    }

    /** M4 acceptance: the dungeon can be finished. On the blocks of the world, every place in it can be walked to. */
    @GameTest(maxTicks = 3000)
    public void theVaultCanBeWalkedToItsEnd(GameTestHelper helper) {
        ServerLevel level = ContinentGameTests.level(helper, "continent");
        Vault vault = LiveLand.model().vault();
        Set<BlockPos> gates = new HashSet<>();
        for (String g : List.of("gate/enter", "gate/shrine", "gate/bell", "seal")) {
            vault.spots(g).forEach(s -> gates.add(pos(s)));
        }
        helper.assertTrue(level.getBlockState(pos(vault.spots("seal").getFirst())).getBlock() instanceof VaultSeal, "the vault has no sealed door");
        Set<BlockPos> been = new HashSet<>();
        BlockPos step = pos(vault.spot("step"));
        ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(step));
        been.add(open.peek());
        while (!open.isEmpty() && been.size() < 60_000) {
            BlockPos p = open.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                for (int up = 1; up >= -3; up--) {
                    BlockPos q = p.relative(d).above(up);
                    if (!free(level, gates, q) || !free(level, gates, q.above()) || up > 0 && !free(level, gates, p.above(2))) {
                        if (up <= 0) {
                            break;
                        }
                        continue;
                    }
                    if (!free(level, gates, q.below()) || level.getBlockState(q.below()).getCollisionShape(level, q.below()).max(Direction.Axis.Y) > 0) {
                        if (vault.holds(q.getX(), q.getY(), q.getZ()) || q.distSqr(step) < 200) {
                            if (been.add(q)) {
                                open.add(q);
                            }
                        }
                        break;
                    }
                }
            }
        }
        List<String> missing = new ArrayList<>();
        for (String kind : List.of("odo", "tome", "shrine", "cache/treasury", "foe/ante/drowned_sentinel", "foe/hall/drowned_sentinel", "foe/hall/drowned_acolyte",
                "foe/script/drowned_acolyte", "foe/cistern/drowned_acolyte", "foe/warden/warden", "foe/bell/prelate", "return")) {
            for (Spot s : vault.spots(kind)) {
                if (BlockPos.betweenClosedStream(pos(s).offset(-2, -2, -2), pos(s).offset(2, 2, 2)).noneMatch(been::contains)) {
                    missing.add(kind + " at " + pos(s).toShortString());
                }
            }
        }
        helper.assertTrue(missing.isEmpty(), "nobody can walk to " + missing + "; reached " + been.size() + " places");
        helper.succeed();
    }

    private static boolean free(ServerLevel level, Set<BlockPos> gates, BlockPos p) {
        return gates.contains(p) || ContinentGameTests.passable(level, p);
    }

    private static BlockPos pos(Spot s) {
        return new BlockPos(s.x(), s.y(), s.z());
    }
}
