package dev.dynasty.mod.gametest;

import com.google.gson.JsonObject;
import dev.dynasty.combat.Act;
import dev.dynasty.combat.Box;
import dev.dynasty.combat.Direction;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Move;
import dev.dynasty.combat.Swing;
import dev.dynasty.combat.Weapon;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.band.Bands;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** M3 on a real server: blades meet bodies where the animation has them, guards hold, bandits can be beaten, but not carelessly. */
public final class CombatGameTests {
    private static final AtomicInteger PLACES = new AtomicInteger();
    /** How far hits may be from what the animation shows, in blocks. */
    private static final double TOLERANCE = 0.05;
    private static final int ROUNDS = Integer.getInteger("dynasty.duel.rounds", 8);
    private static final int FIGHT_TICKS = 2400;

    // ---- hits

    /** What is drawn is what cuts: every blade's model ends where its reach does. */
    @GameTest
    public void bladesAreDrawnAsLongAsTheyCut(GameTestHelper helper) throws IOException {
        for (String id : List.of("arming_sword", "falchion", "greatsword", "bearded_axe", "spear", "lance", "imperial_sword", "bell_maul", "crosier")) {
            try (var in = new InputStreamReader(DynastyMod.class.getResourceAsStream("/assets/dynasty/models/item/" + id + ".json"),
                    StandardCharsets.UTF_8)) {
                var model = GsonHelper.parse(in);
                double top = 0;
                for (var e : model.getAsJsonArray("elements")) {
                    top = Math.max(top, top(e.getAsJsonObject()));
                }
                double scale = model.getAsJsonObject("display").getAsJsonObject("thirdperson_righthand").getAsJsonArray("scale").get(0).getAsDouble();
                double drawn = (top - 8) / 16 * scale * Swing.SCALE;
                double reach = Combat.content().weapon(id).reach();
                helper.assertTrue(Math.abs(drawn - reach) < TOLERANCE, id + " is drawn " + drawn + " long and cuts " + reach);
            }
        }
        helper.succeed();
    }

    /** @return how high a box of a model reaches; those of our weapons are turned about the x axis, because their sprites lie on the diagonal */
    private static double top(JsonObject box) {
        double turn = 0;
        double y0 = 0;
        double z0 = 0;
        if (box.has("rotation")) {
            JsonObject r = box.getAsJsonObject("rotation");
            turn = Math.toRadians(r.get("angle").getAsDouble());
            y0 = r.getAsJsonArray("origin").get(1).getAsDouble();
            z0 = r.getAsJsonArray("origin").get(2).getAsDouble();
        }
        double top = Double.NEGATIVE_INFINITY;
        for (String y : List.of("from", "to")) {
            for (String z : List.of("from", "to")) {
                top = Math.max(top, y0 + (box.getAsJsonArray(y).get(1).getAsDouble() - y0) * Math.cos(turn) - (box.getAsJsonArray(z).get(2).getAsDouble() - z0) * Math.sin(turn));
            }
        }
        return top;
    }

    /**
     * M3 acceptance: hits match the animation. For every attack, works out from the animation alone how far ahead it
     * reaches; somebody a hand's breadth nearer is struck, once, and somebody a hand's breadth further away is not.
     */
    @GameTest(maxTicks = 200)
    public void bladesHitWhereTheAnimationHasThem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Runnable> checks = new ArrayList<>();
        List<Swordsman> people = new ArrayList<>();
        for (String id : List.of("arming_sword", "greatsword", "bearded_axe")) {
            Weapon weapon = Combat.content().weapon(id);
            for (Direction way : List.of(Direction.NONE, Direction.LEFT, Direction.FORWARD, Direction.BACK)) {
                boolean heavy = way == Direction.BACK;
                Move move = heavy ? weapon.moves().heavy() : weapon.moves().light(way, 0);
                Vec3 at = place(level);
                Swordsman s = new Swordsman(level, at, id, null, 1);
                people.add(s);
                double reach = reach(move, weapon);
                HumanoidNpc near = dummy(level, at.add(0, 0, reach - TOLERANCE));
                HumanoidNpc far = dummy(level, at.add(0, 0, reach + TOLERANCE));
                float before = near.getHealth();
                List<Float> healths = new ArrayList<>();
                helper.runAfterDelay(3, () -> s.fighter().press(heavy ? Direction.NONE : way));
                helper.runAfterDelay(heavy ? 9 : 5, () -> s.fighter().release());
                for (int t = 4; t < 60; t++) {
                    helper.runAfterDelay(t, () -> healths.add(near.getHealth()));
                }
                checks.add(() -> {
                    String what = id + " " + move.id() + " at " + "%.2f".formatted(reach);
                    helper.assertTrue(far.getHealth() == far.getMaxHealth(), what + " struck somebody out of reach");
                    helper.assertTrue(near.getHealth() < before, what + " missed");
                    helper.assertTrue(healths.stream().distinct().count() == 2, what + " struck more than once: " + healths);
                });
            }
        }
        helper.runAfterDelay(70, () -> {
            people.forEach(Swordsman::leave);
            checks.forEach(Runnable::run);
            helper.succeed();
        });
    }

    /** Greatest distance ahead at which an attack touches a standing body, from the animation alone. */
    private static double reach(Move move, Weapon weapon) {
        Swing.Stand stand = new Swing.Stand(0, 0, 0, 0, 0, 1);
        double best = 0;
        for (double d = 0.8; d < 4; d += 0.005) {
            Box body = Box.standing(0, 0, d, 0.6, 1.9);
            Swing.Blade last = null;
            boolean hit = false;
            for (int i = move.activeStart() * Swing.STEPS; i <= move.activeEnd() * Swing.STEPS && !hit; i++) {
                Swing.Blade b = Swing.blade(move, i / (double) Swing.STEPS / Move.TICKS, weapon, stand);
                hit = last != null && Swing.contact(last, b, body, weapon.girth()) != null;
                last = b;
            }
            if (hit) {
                best = d;
            }
        }
        return best;
    }

    /** M3 acceptance: only the server's own swing does harm. Clicks sent straight at somebody, from anywhere, do nothing. */
    @GameTest(maxTicks = 100)
    public void aClientCannotClaimAHit(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = place(level);
        Swordsman armed = new Swordsman(level, at, "arming_sword", null, 1);
        Swordsman bare = new Swordsman(level, at.add(2, 0, 0), null, null, 1);
        HumanoidNpc victim = dummy(level, at.add(1, 0, 1.5));
        Swordsman player = new Swordsman(level, at.add(0, 0, -1.6), null, null, 1);
        for (int t = 3; t < 60; t++) {
            helper.runAfterDelay(t, () -> {
                armed.player.connection.handleAttack(new ServerboundAttackPacket(victim.getId()));
                armed.player.connection.handleAttack(new ServerboundAttackPacket(player.player.getId()));
                bare.player.connection.handleAttack(new ServerboundAttackPacket(victim.getId()));
            });
        }
        helper.runAfterDelay(65, () -> {
            List.of(armed, bare, player).forEach(Swordsman::leave);
            helper.assertTrue(victim.getHealth() == victim.getMaxHealth(), "a bare attack packet hurt a commoner");
            helper.assertTrue(player.player.getHealth() == player.player.getMaxHealth(), "a bare attack packet from a sword hurt a player");
            helper.succeed();
        });
    }

    /** A wall between two people stops a blade. */
    @GameTest(maxTicks = 100)
    public void wallsStopBlades(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = place(level);
        Swordsman s = new Swordsman(level, at, "greatsword", null, 1);
        HumanoidNpc behind = dummy(level, at.add(0, 0, 1.9));
        for (int x = -3; x <= 3; x++) {
            for (int y = 0; y < 3; y++) {
                level.setBlockAndUpdate(BlockPos.containing(at.add(x, y, 1)), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }
        helper.runAfterDelay(3, () -> s.fighter().press(Direction.NONE));
        helper.runAfterDelay(5, () -> s.fighter().release());
        helper.runAfterDelay(40, () -> {
            s.leave();
            helper.assertTrue(behind.getHealth() == behind.getMaxHealth(), "the blade went through stone");
            helper.succeed();
        });
    }

    // ---- guards

    /** Shield up: no wound, but it costs breath. Shield up at the last moment: the attacker reels. From behind: no help. */
    @GameTest(maxTicks = 100)
    public void guardsHoldFromTheFrontOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Exchange early = new Exchange(level, 0);
        Exchange late = new Exchange(level, 0);
        Exchange behind = new Exchange(level, 180);
        int start = early.attacker.fighter().loadout().weapon().moves().light(Direction.NONE, 0).activeStart();
        helper.runAfterDelay(3, () -> List.of(early, late, behind).forEach(e -> e.attacker.fighter().press(Direction.NONE)));
        helper.runAfterDelay(4, () -> List.of(early, behind).forEach(e -> e.defender.fighter().guard(true)));
        helper.runAfterDelay(5, () -> List.of(early, late, behind).forEach(e -> e.attacker.fighter().release()));
        helper.runAfterDelay(3 + start - 1, () -> late.defender.fighter().guard(true));
        boolean[] reeled = new boolean[2];
        for (int t = 5; t < 40; t++) {
            helper.runAfterDelay(t, () -> {
                reeled[0] |= early.attacker.fighter().act() == Act.REEL;
                reeled[1] |= late.attacker.fighter().act() == Act.REEL;
            });
        }
        double[] stamina = new double[1];
        helper.runAfterDelay(3 + start + 5, () -> stamina[0] = early.defender.fighter().stamina());
        helper.runAfterDelay(45, () -> {
            List.of(early, late, behind).forEach(Exchange::end);
            helper.assertTrue(early.unhurt(), "a raised shield let a sword through");
            helper.assertTrue(stamina[0] < Fighter.STAMINA, "blocking cost nothing");
            helper.assertFalse(reeled[0], "an early guard turned the blow");
            helper.assertTrue(late.unhurt(), "a perfect block let a sword through");
            helper.assertTrue(reeled[1], "a perfect block did not throw the attacker off balance");
            helper.assertFalse(behind.unhurt(), "a shield stopped a blow from behind");
            helper.succeed();
        });
    }

    /** Two players at arm's length; the second faces the first, turned by some degrees. */
    private static final class Exchange {
        final Swordsman attacker;
        final Swordsman defender;

        Exchange(ServerLevel level, float turned) {
            Vec3 at = place(level);
            attacker = new Swordsman(level, at, "arming_sword", null, 1);
            defender = new Swordsman(level, at.add(0, 0, 1.6), "arming_sword", "round_shield", 1);
            defender.player.setYRot(180 + turned);
            defender.player.setYHeadRot(180 + turned);
        }

        boolean unhurt() {
            return defender.player.getHealth() == defender.player.getMaxHealth();
        }

        void end() {
            attacker.leave();
            defender.leave();
        }
    }

    /** A heavy blow staggers, and whoever is staggered cannot strike back at once. */
    @GameTest(maxTicks = 100)
    public void heavyBlowsStagger(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = place(level);
        Swordsman s = new Swordsman(level, at, "greatsword", null, 1);
        Swordsman victim = new Swordsman(level, at.add(0, 0, 1.8), "arming_sword", null, 1);
        boolean[] staggered = new boolean[2];
        helper.runAfterDelay(3, () -> s.fighter().press(Direction.NONE));
        helper.runAfterDelay(10, () -> s.fighter().release());
        for (int t = 5; t < 60; t++) {
            helper.runAfterDelay(t, () -> {
                if (victim.fighter().act() == Act.STAGGER) {
                    staggered[0] = true;
                    victim.fighter().press(Direction.NONE);
                    staggered[1] |= victim.fighter().act() == Act.STRIKE;
                }
            });
        }
        helper.runAfterDelay(65, () -> {
            s.leave();
            victim.leave();
            helper.assertTrue(staggered[0], "a greatsword's heavy blow did not stagger");
            helper.assertFalse(staggered[1], "struck back while staggered");
            helper.succeed();
        });
    }

    // ---- bands

    /** A band has the right people in it, on their feet and armed; it finds a traveller and closes in. */
    @GameTest(maxTicks = 400)
    public void bandsSpawnAndHunt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = place(level);
        List<HumanoidNpc> band = Bands.spawn(level, BlockPos.containing(at), 5, 6, Purpose.NONE);
        helper.assertTrue(band.size() == 5, "only " + band.size() + " of 5 found room");
        helper.assertTrue(band.stream().map(n -> n.role().id()).sorted().toList()
                .equals(List.of("archer", "brute", "cutthroat", "cutthroat", "cutthroat")), "wrong people: " + band);
        for (HumanoidNpc n : band) {
            helper.assertTrue(level.noCollision(n) && !n.getMainHandItem().isEmpty(), n + " is stuck or unarmed");
        }
        Swordsman traveller = new Swordsman(level, at.add(0, 0, 15), null, null, 1);
        helper.onEachTick(() -> {
            if (!traveller.player.isAlive()) {
                traveller.leave();
                band.forEach(HumanoidNpc::discard);
                helper.succeed();
            }
        });
    }

    // ---- duels

    private record Duel(String weapon, String shield, Swordsman.Habit habit, List<String> foes) {
        @Override
        public String toString() {
            return habit.name().toLowerCase(java.util.Locale.ROOT) + ", " + weapon + (shield == null ? "" : " and " + shield) + " v " + foes;
        }
    }

    private static final List<Duel> SKILLED = List.of(
            new Duel("arming_sword", "round_shield", Swordsman.Habit.SKILLED, List.of("cutthroat")),
            new Duel("arming_sword", "round_shield", Swordsman.Habit.SKILLED, List.of("brute")),
            new Duel("arming_sword", "heater_shield", Swordsman.Habit.SKILLED, List.of("archer")),
            new Duel("falchion", null, Swordsman.Habit.SKILLED, List.of("cutthroat")),
            new Duel("greatsword", null, Swordsman.Habit.SKILLED, List.of("cutthroat")),
            new Duel("greatsword", null, Swordsman.Habit.SKILLED, List.of("brute")),
            new Duel("bearded_axe", null, Swordsman.Habit.SKILLED, List.of("cutthroat")),
            new Duel("hunting_bow", null, Swordsman.Habit.SKILLED, List.of("brute")));
    private static final List<Duel> HAMMERING = List.of(
            new Duel("arming_sword", "round_shield", Swordsman.Habit.HAMMERING, List.of("cutthroat")),
            new Duel("greatsword", null, Swordsman.Habit.HAMMERING, List.of("brute")));
    private static final List<String> THREE = List.of("cutthroat", "cutthroat", "brute");

    /** The ten duels of the M3 checklist, several rounds of each, and one against three. */
    @GameTest(maxTicks = FIGHT_TICKS + 100)
    public void duelsGoToSkillAndNotToHammering(GameTestHelper helper) {
        List<Bout> bouts = new ArrayList<>();
        List<Duel> all = new ArrayList<>(SKILLED);
        all.addAll(HAMMERING);
        all.add(new Duel("arming_sword", "round_shield", Swordsman.Habit.SKILLED, THREE));
        all.add(new Duel("arming_sword", "round_shield", Swordsman.Habit.HAMMERING, THREE));
        for (Duel d : all) {
            for (int i = 0; i < rounds(d); i++) {
                bouts.add(new Bout(helper.getLevel(), d, i));
            }
        }
        helper.onEachTick(() -> {
            bouts.forEach(Bout::tick);
            if (helper.getTick() < FIGHT_TICKS && bouts.stream().anyMatch(b -> !b.over())) {
                return;
            }
            bouts.forEach(Bout::end);
            for (Duel d : all) {
                List<Bout> these = bouts.stream().filter(b -> b.duel == d).toList();
                DynastyMod.LOG.info("Duel: {} won {} of {}, {} undecided, {} s, at most {} striking at once", d,
                        these.stream().filter(b -> b.won).count(), these.size(), these.stream().filter(b -> !b.over()).count(),
                        these.stream().mapToInt(b -> b.ticks).sum() / 20 / these.size(), these.stream().mapToInt(b -> b.most).max().orElse(0));
            }
            helper.assertTrue(bouts.stream().allMatch(Bout::over), "a fight had no end");
            helper.assertTrue(share(bouts, SKILLED) >= 0.65, "good players win only " + share(bouts, SKILLED));
            helper.assertTrue(share(bouts, HAMMERING) <= 0.5, "button mashers win " + share(bouts, HAMMERING));
            helper.assertTrue(share(bouts, List.of(all.getLast())) <= 0.2, "button mashers beat three at once");
            helper.assertTrue(bouts.stream().filter(b -> b.duel.foes == THREE).allMatch(b -> b.most <= 2), "a band struck all at once");
            helper.succeed();
        });
    }

    /** Three times as many of those that decide by the fewest duels, so that luck does not. */
    private static int rounds(Duel d) {
        return HAMMERING.contains(d) ? 3 * ROUNDS : ROUNDS;
    }

    private static double share(List<Bout> bouts, List<Duel> duels) {
        return bouts.stream().filter(b -> duels.contains(b.duel)).mapToInt(b -> b.won ? 1 : 0).average().orElseThrow();
    }

    private static final class Bout {
        final Duel duel;
        final Swordsman hero;
        final List<HumanoidNpc> foes = new ArrayList<>();
        boolean won;
        int ticks;
        int most;

        Bout(ServerLevel level, Duel duel, int round) {
            this.duel = duel;
            Vec3 at = place(level);
            hero = new Swordsman(level, at, duel.weapon, duel.shield, round * 7919L + duel.hashCode());
            for (String role : duel.foes) {
                foes.add(person(level, role, at.add(foes.size() * 2.5 - duel.foes.size() + 1, 0, role.equals("archer") ? 14 : 8)));
            }
        }

        boolean over() {
            return won || !hero.player.isAlive();
        }

        void tick() {
            if (over()) {
                return;
            }
            ticks++;
            hero.fight(foes, duel.habit);
            most = Math.max(most, (int) foes.stream().filter(f -> f.isAlive() && Combat.of(f).fighter().isCutting()).count());
            won = foes.stream().noneMatch(LivingEntity::isAlive);
        }

        void end() {
            hero.leave();
            foes.forEach(HumanoidNpc::discard);
        }
    }

    // ---- speed

    /** M3 performance target: twenty people fighting leave the server at most 25 ms a tick. Runs on its own. */
    @GameTest(maxTicks = 600, environment = "dynasty-gametest:alone")
    public void twentyFightersAreFastEnough(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = place(level);
        List<HumanoidNpc> all = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            all.add(person(level, i % 5 == 4 ? "archer" : i % 2 == 0 ? "cutthroat" : "brute", at.add(i * 1.6 - 8, 0, 6)));
            HumanoidNpc c = person(level, "commoner", at.add(i * 1.6 - 8, 0, -2));
            c.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(DynastyItems.get(i % 2 == 0 ? "arming_sword" : "greatsword")));
            all.add(c);
        }
        for (HumanoidNpc n : all) {
            n.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            n.setHealth(1000);
        }
        List<Double> times = new ArrayList<>();
        long[] begin = new long[1];
        boolean[] on = new boolean[1];
        ServerTickEvents.START_SERVER_TICK.register(s -> begin[0] = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (on[0]) {
                times.add((System.nanoTime() - begin[0]) / 1e6);
            }
        });
        // Measured are only ticks in which the world really moved on and people really fought.
        long[] clock = new long[1];
        double[] health = new double[1];
        helper.runAfterDelay(200, () -> {
            on[0] = true;
            clock[0] = level.getGameTime();
            health[0] = all.stream().mapToDouble(LivingEntity::getHealth).sum();
        });
        helper.runAfterDelay(500, () -> {
            on[0] = false;
            long busy = all.stream().filter(n -> n.getTarget() != null).count();
            double lost = health[0] - all.stream().mapToDouble(LivingEntity::getHealth).sum();
            long passed = level.getGameTime() - clock[0];
            all.forEach(HumanoidNpc::discard);
            double[] t = times.stream().mapToDouble(d -> d).sorted().toArray();
            double mean = Arrays.stream(t).average().orElseThrow();
            DynastyMod.LOG.info("Twenty fighters: {} ms per tick on average, {} at the 95th percentile, {} at worst; {} had an enemy, {} health lost in {} ticks", "%.2f".formatted(mean),
                    "%.2f".formatted(t[t.length * 95 / 100]), "%.2f".formatted(t[t.length - 1]), busy, (int) lost, passed);
            helper.assertTrue(passed >= 295 && times.size() >= 295, "the world stood still: " + passed + " ticks passed, " + times.size() + " measured");
            helper.assertTrue(busy >= 18 && lost > 100, "only " + busy + " were fighting, " + lost + " health lost");
            helper.assertTrue(mean <= 25, "a tick takes " + mean + " ms");
            helper.succeed();
        });
    }

    // ---- helpers

    /** A stretch of flat ground of its own, far from every other test. */
    static Vec3 place(ServerLevel level) {
        int n = PLACES.getAndIncrement();
        int cx = 200 + n % 16 * 10;
        int cz = 200 + n / 16 * 10;
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                level.setChunkForced(cx + x, cz + z, true);
                level.getChunk(cx + x, cz + z);
            }
        }
        int x = cx * 16 + 8;
        int z = cz * 16 + 8;
        return new Vec3(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5);
    }

    static HumanoidNpc person(ServerLevel level, String role, Vec3 at) {
        HumanoidNpc n = DynastyEntities.person(role).create(level, EntitySpawnReason.COMMAND);
        n.snapTo(at.x, at.y, at.z, 180, 0);
        n.setPersistenceRequired();
        level.addFreshEntity(n);
        return n;
    }

    /** An outlaw who does nothing: townspeople cannot be struck by a player at all. */
    static HumanoidNpc dummy(ServerLevel level, Vec3 at) {
        HumanoidNpc n = person(level, "cutthroat", at);
        n.setNoAi(true);
        return n;
    }
}
