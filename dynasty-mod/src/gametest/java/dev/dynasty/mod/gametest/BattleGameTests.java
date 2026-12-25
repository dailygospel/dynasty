package dev.dynasty.mod.gametest;

import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.magic.SpellBolt;
import dev.dynasty.combat.battle.Meadow;
import dev.dynasty.combat.battle.Recruit;
import dev.dynasty.combat.battle.Soldier;
import dev.dynasty.combat.mounted.Breed;
import dev.dynasty.combat.mounted.Gallop;
import dev.dynasty.content.TroopKind;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.entity.Baggage;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.mount.Wildness;
import dev.dynasty.mod.saga.Stable;
import dev.dynasty.mod.war.Battles;
import dev.dynasty.mod.war.FieldBattle;
import dev.dynasty.mod.war.Muster;
import dev.dynasty.mod.war.WarCommands;
import dev.dynasty.strategy.war.Roster;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Battles in the world. The rules they go by are tested without it, in {@code dynasty-combat}. Tests of one environment
 * run side by side, so whatever is measured or needs many chunks at once has an environment of its own.
 */
public final class BattleGameTests {
    /**
     * Ticks after which a test has hung. The test server does not wait between ticks, but the ground of a battlefield takes
     * its time to load: on a slow machine more than a thousand ticks may pass before anybody can stand on it.
     */
    private static final int PATIENCE = 40_000;

    /** M6: a hundred against a hundred fight until one side has won, and the server takes at most 50 ms a tick. Runs on its own. */
    @GameTest(maxTicks = PATIENCE, environment = "dynasty-gametest:hundred")
    public void aHundredFightAHundred(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = field(level, 0);
        FieldBattle b = Battles.begin(level, -1, BlockPos.containing(at), 0, 1, army("ostrane", 100), army("vaelmark", 100));
        List<Double> times = new ArrayList<>();
        long[] begin = new long[1];
        int[] passed = new int[1];
        int[] most = new int[1];
        ServerTickEvents.START_SERVER_TICK.register(s -> begin[0] = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (b.stage() == FieldBattle.Stage.FIGHTING) {
                times.add((System.nanoTime() - begin[0]) / 1e6);
            }
        });
        helper.onEachTick(() -> {
            passed[0]++;
            most[0] = Math.max(most[0], (int) b.bodies().keySet().stream().filter(Soldier::up).count());
            if (b.isReady() && b.stage() == FieldBattle.Stage.FORMING && passed[0] > 100) {
                b.sound();
            }
            if (Boolean.getBoolean("dynasty.battle.trace") && passed[0] % 100 == 0) {
                trace(b, passed[0]);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(b.stage() == FieldBattle.Stage.OVER, "they still fight"))
                .thenExecute(() -> {
                    double[] t = times.stream().mapToDouble(d -> d).sorted().toArray();
                    double mean = Arrays.stream(t).average().orElseThrow();
                    int winner = b.field().winner();
                    DynastyMod.LOG.info("A hundred against a hundred: side {} won after {} s with {} against {} fallen, at most {} at once; {} ms per tick on average, {} at the 95th percentile, {} at worst",
                            winner, b.field().time() / 20, b.fallen(0), b.fallen(1), most[0], "%.2f".formatted(mean), "%.2f".formatted(t[t.length * 95 / 100]), "%.2f".formatted(t[t.length - 1]));
                    Battles.drop(b);
                    helper.assertTrue(winner >= 0, "nobody won");
                    // On a bad day a host runs early: in a thousand such battles without the game 5 fell at least, and 55 as a rule.
                    helper.assertTrue(b.fallen(1 - winner) > 2, "they ran without a fight");
                    helper.assertTrue(mean <= 50, "a tick takes " + mean + " ms");
                })
                .thenSucceed();
    }

    /** Guards against peasants, riders against foot, and two small armies of all arms. */
    private static final String MATCHES = "ostrane:footman=18,bowman=6/vaelmark:levy=24,bowman=6;sarith:footman=10,rider=8/grael:footman=22;celestine:levy=8,footman=8,bowman=6/druhmar:levy=8,footman=8,bowman=6";

    /** Places on which every match is fought at the same time, and how often it is fought before one looks at what came of it. */
    private static final int PLACES = 6;
    private static final int LOOK = 12;
    /** How often a match is fought at most, and how often without the game. */
    private static final int MOST = 48;
    private static final int REHEARSALS = 300;
    /** The game may differ from the rules by this share of the battles won, or of a host. */
    private static final double MARGIN = 0.1;

    /**
     * The resolver is measured with battles that are fought without the game, so those had better go as they do in it. Fights a few of
     * them many times both ways and compares who wins and how many fall. Where the two seem to differ, it may be the dice: then they fight
     * on, and all their battles are judged together. {@code -Ddynasty.battle.lab="ostrane:footman=40/vaelmark:footman=40;..."} tries
     * others, and {@code -Ddynasty.battle.times=100} fights each of them that often before it looks.
     */
    @GameTest(maxTicks = PATIENCE, environment = "dynasty-gametest:compared")
    public void battlesGoAsTheyDoOnTheMeadow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int look = Integer.getInteger("dynasty.battle.times", LOOK);
        List<Match> matches = Arrays.stream(System.getProperty("dynasty.battle.lab", MATCHES).split(";")).map(m -> new Match(m, look)).toList();
        List<BlockPos> places = IntStream.range(0, matches.size() * PLACES).mapToObj(n -> BlockPos.containing(field(level, n + 1))).toList();
        Map<BlockPos, FieldBattle> now = new HashMap<>();
        helper.onEachTick(() -> {
            for (int n = 0; n < places.size(); n++) {
                Match match = matches.get(n % matches.size());
                FieldBattle b = now.get(places.get(n));
                if (b == null) {
                    if (match.begun < match.wanted) {
                        now.put(places.get(n), Battles.begin(level, -1, places.get(n), 0, match.begun++ % 2 == 0 ? 1 : -1, army(match.sides[0]), army(match.sides[1])));
                    }
                } else if (b.stage() == FieldBattle.Stage.FORMING) {
                    b.sound();
                } else if (b.stage() == FieldBattle.Stage.OVER) {
                    match.fought.add(tally(b.field().winner(), b.fallen(0), b.fallen(1)));
                    Battles.drop(b);
                    now.remove(places.get(n));
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(matches.stream().filter(m -> !m.decided()).count() == 0, "they still fight"))
                .thenExecute(() -> matches.forEach(m -> helper.assertTrue(m.odd.isEmpty(), String.join("; ", m.odd))))
                .thenSucceed();
    }

    /** Two armies that fight each other again and again, in the game and without it. */
    private static final class Match {
        private static final String[] WHAT = {"battles won by the first side", "fallen of the first side", "fallen of the second side"};

        private final String name;
        private final String[] sides;
        private final List<double[]> fought = new ArrayList<>();
        private List<double[]> rehearsed;
        private int begun;
        private int wanted;
        private boolean decided;
        /** In what the battles in the game went other than they do without it. */
        private final List<String> odd = new ArrayList<>();

        Match(String name, int wanted) {
            this.name = name;
            this.sides = name.split("/");
            this.wanted = wanted;
        }

        /** Once all battles are fought, looks at what came of them, and asks for more if that is odd. @return whether there is no more to do */
        boolean decided() {
            if (!decided && fought.size() == wanted) {
                compare();
                decided = odd.isEmpty() || wanted >= MOST;
                wanted += decided ? 0 : LOOK;
            }
            return decided;
        }

        private void compare() {
            if (rehearsed == null) {
                rehearsed = meadow(sides);
            }
            odd.clear();
            for (int i = 0; i < WHAT.length; i++) {
                double[] game = spread(fought, i);
                double[] rules = spread(rehearsed, i);
                String said = "%s, %s: %.2f in %d battles in the game and %.2f without it, where they differ by %.2f".formatted(name, WHAT[i], game[0], fought.size(), rules[0], rules[1]);
                DynastyMod.LOG.info("LabTest {}", said);
                // Where the rules leave no doubt a battle may still go wrong once in a while.
                double dice = Math.max(rules[1], i == 0 ? 0.2 : 1.5) * Math.sqrt(1.0 / fought.size() + 1.0 / REHEARSALS);
                double margin = MARGIN * (i == 0 ? 1 : army(sides[i - 1]).people().size());
                if (Math.abs(game[0] - rules[0]) > margin + 2.5 * dice) {
                    odd.add(said);
                }
            }
        }
    }

    /** The mean of one number of every battle, and how far a battle is from it. */
    private static double[] spread(List<double[]> battles, int what) {
        double mean = battles.stream().mapToDouble(b -> b[what]).average().orElseThrow();
        return new double[] {mean, Math.sqrt(battles.stream().mapToDouble(b -> (b[what] - mean) * (b[what] - mean)).average().orElseThrow())};
    }

    /** The same battle without the game, often enough to know how it goes. */
    private static List<double[]> meadow(String[] sides) {
        List<List<Recruit>> hosts = Arrays.stream(sides).map(BattleGameTests::army).map(m -> m.people().men().entrySet().stream()
                .flatMap(e -> Collections.nCopies(e.getValue(), new Recruit(m.troop(e.getKey()).role(), e.getKey().tier())).stream()).toList()).toList();
        return IntStream.range(0, REHEARSALS).parallel().mapToObj(i -> {
            Meadow m = new Meadow(Combat.content(), hosts.get(0), hosts.get(1), new int[] {8, 8}, new double[] {0.5, 0.5}, i);
            return tally(m.fight(), m.fallen(0), m.fallen(1));
        }).toList();
    }

    private static double[] tally(int winner, int fallen, int slain) {
        return new double[] {winner == 0 ? 1 : 0, fallen, slain};
    }

    /** Each side plants a standard behind its line and carries one before it, and when the one who carries it falls, somebody else does. */
    @GameTest(maxTicks = PATIENCE)
    public void aStandardThatFallsIsPickedUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FieldBattle b = Battles.begin(level, -1, BlockPos.containing(field(level, 30)), 0, 1, army("ostrane:footman=16"), army("sarith:footman=16"));
        HumanoidNpc[] first = new HumanoidNpc[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(b.isReady() && bearers(b, 0).size() == 1 && bearers(b, 1).size() == 1, "nobody carries a standard"))
                .thenExecute(() -> {
                    first[0] = bearers(b, 0).getFirst();
                    helper.assertTrue(first[0].bears().equals("ostrane") && first[0].getOffhandItem().isEmpty(), "carries " + first[0].bears() + " and " + first[0].getOffhandItem());
                    AABB all = new AABB(b.field().middleX() - 70, -60, b.field().middleZ() - 90, b.field().middleX() + 70, 300, b.field().middleZ() + 90);
                    List<Baggage> planted = level.getEntitiesOfClass(Baggage.class, all, t -> t.kind() == Baggage.Kind.STANDARD);
                    helper.assertTrue(planted.stream().map(Baggage::colours).sorted().toList().equals(List.of("ostrane", "sarith")), "planted: " + planted);
                    first[0].kill(level);
                })
                .thenWaitUntil(() -> helper.assertTrue(bearers(b, 0).size() == 1 && bearers(b, 0).getFirst() != first[0], "nobody picks it up"))
                .thenExecute(() -> Battles.drop(b))
                .thenExecuteAfter(2, () -> helper.assertTrue(level.getEntitiesOfClass(Baggage.class, new AABB(first[0].blockPosition()).inflate(120, 200, 120)).isEmpty(), "something was left behind"))
                .thenSucceed();
    }

    /** A battle that somebody stages is between peoples, by the names they are known by, and waits until the horn sounds. */
    @GameTest(maxTicks = PATIENCE)
    public void aStagedBattleWaitsForTheHorn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = field(level, 46);
        MinecraftServer server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withPosition(at).withSuppressedOutput(), "dynasty battle 12 ostrane vaelmark");
        FieldBattle b = Battles.all().getLast();
        helper.assertTrue(b.muster(0).title().equals("Ostrane") && b.muster(1).title().equals("Vaelmark"), b.muster(0).title() + " against " + b.muster(1).title());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(b.isReady(), "they still come"))
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(b.stage() == FieldBattle.Stage.FORMING, "nobody sounded the horn, and yet they are " + b.stage());
                    b.soundIn(20);
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(b.stage() == FieldBattle.Stage.FIGHTING, "the horn has sounded, and they are " + b.stage());
                    Battles.drop(b);
                })
                .thenSucceed();
    }

    /** A speech before the fight does its side good, but only one of them, and everybody lowers their arms again. */
    @GameTest(maxTicks = PATIENCE)
    public void oneSpeechIsEnough(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FieldBattle b = Battles.begin(level, -1, BlockPos.containing(field(level, 34)), 0, 1, army("grael:footman=16"), army("druhmar:footman=16"));
        double[] before = {b.field().force(0).spirit(), b.field().force(1).spirit()};
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(b.isReady(), "they still come"))
                .thenExecute(() -> {
                    b.speech(0, true);
                    b.speech(0, true);
                    b.speech(1, false);
                    b.speech(1, true);
                    helper.assertTrue(Math.abs(b.field().force(0).spirit() / before[0] - 1.3) < 1e-6, "spirits rose from " + before[0] + " to " + b.field().force(0).spirit());
                    helper.assertTrue(b.field().force(1).spirit() == before[1], "a bad speech changed " + before[1] + " to " + b.field().force(1).spirit());
                    helper.assertTrue(cheering(b, 0) > 6 && cheering(b, 1) == 0, cheering(b, 0) + " and " + cheering(b, 1) + " cheer");
                })
                .thenExecuteAfter(90, () -> {
                    helper.assertTrue(cheering(b, 0) == 0, "they never stop");
                    Battles.drop(b);
                })
                .thenSucceed();
    }

    private static long cheering(FieldBattle b, int side) {
        return b.bodies().values().stream().filter(n -> n.service().side() == side && n.pastime().equals("cheer")).count();
    }

    private static List<HumanoidNpc> bearers(FieldBattle b, int side) {
        return b.bodies().values().stream().filter(n -> n.isAlive() && n.service() != null && n.service().side() == side && !n.bears().isEmpty()).toList();
    }

    /** Riders of all six peoples sit on horses in their colours, and once the horn has sounded some of them get up to a gallop. */
    @GameTest(maxTicks = PATIENCE, environment = "dynasty-gametest:horses")
    public void ridersCharge(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<FieldBattle> all = new ArrayList<>();
        String[] peoples = {"ostrane", "vaelmark", "sarith", "druhmar", "celestine", "grael"};
        for (int i = 0; i < peoples.length; i += 2) {
            all.add(Battles.begin(level, -1, BlockPos.containing(field(level, 32 + i)), 0, 1, army(peoples[i] + ":lancer=6"), army(peoples[i + 1] + ":lancer=6")));
        }
        Set<HumanoidNpc> fast = new HashSet<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(all.stream().allMatch(FieldBattle::isReady), "not everybody is there"))
                .thenExecute(() -> {
                    for (FieldBattle b : all) {
                        for (HumanoidNpc n : people(b)) {
                            helper.assertTrue(n.getVehicle() instanceof Warhorse h && h.rider() == n && !h.colours().isEmpty(), n.role().id() + " sits on " + n.getVehicle());
                        }
                        helper.assertTrue(b.sound(), "the horn is silent");
                    }
                })
                .thenWaitUntil(() -> {
                    all.forEach(b -> people(b).stream().filter(n -> n.getVehicle() instanceof Warhorse h && h.gait() > Gallop.CHARGE).forEach(fast::add));
                    helper.assertTrue(fast.size() >= 18, fast.size() + " of 36 have got up to a gallop");
                })
                .thenExecute(() -> all.forEach(Battles::drop))
                .thenSucceed();
    }

    /** What sets a horse apart reaches its legs and its body. */
    @GameTest(environment = "dynasty-gametest:horses")
    public void noTwoHorsesAreAlike(GameTestHelper helper) {
        Warhorse plain = Horses.create(helper.getLevel(), "courser");
        Warhorse bred = Horses.create(helper.getLevel(), "courser");
        bred.setBreed(new Breed(8, 5, 10, -10));
        helper.assertTrue(Math.abs(bred.steed().speed() / plain.steed().speed() - 1.08) < 1e-6, "it gallops at " + bred.steed().speed());
        helper.assertTrue(Math.abs(bred.getMaxHealth() / plain.getMaxHealth() - 1.1) < 1e-4 && bred.getHealth() == bred.getMaxHealth(), "it has " + bred.getHealth() + " health");
        helper.assertTrue(bred.steed().weight() < plain.steed().weight() && bred.steed().id().equals("courser"), "it weighs " + bred.steed().weight());
        helper.succeed();
    }

    /** Where one of Minecraft's horses stood there is a wild one of ours, and it is the same one after its chunk was saved. */
    @GameTest(environment = "dynasty-gametest:horses")
    public void wildHorsesTakeThePlaceOfOthers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        AbstractHorse stranger = helper.spawn(EntityTypes.HORSE, new BlockPos(1, 2, 1));
        Warhorse wild = Wildness.replace(level, stranger);
        helper.assertTrue(stranger.isRemoved() && wild.isWild() && wild.shouldBeSaved() && !wild.removeWhenFarAway(1e6), "it does not stay");
        wild.setCoat(5);
        wild.setBreed(new Breed(-4, 3, 12, -6));
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        wild.saveWithoutId(out);
        Warhorse back = Horses.wild(level, wild.steed().id());
        back.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
        helper.assertTrue(back.coat() == 5 && back.breed().equals(wild.breed()) && back.getHealth() == wild.getHealth(), "it came back as another: " + back.breed());
        helper.assertTrue(!Horses.create(level, "courser").shouldBeSaved(), "a soldier's horse is saved");
        wild.discard();
        helper.succeed();
    }

    /** A horse that is called halts where its rider sees it, and finds another place if something stands there. */
    @GameTest(maxTicks = PATIENCE, environment = "dynasty-gametest:horses")
    public void aCalledHorseHaltsInView(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<Warhorse, Player> called = new LinkedHashMap<>();
        List<BlockPos> middles = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            BlockPos middle = BlockPos.containing(field(level, 40 + i));
            middles.add(middle);
            awake(level, middle, true);
            for (int from = 0; from < 4; from++) {
                BlockPos at = middle.offset(from < 2 ? -18 : 18, 0, from % 2 == 0 ? -18 : 18);
                Player p = helper.makeMockPlayer(GameType.SURVIVAL);
                p.snapTo(Vec3.atBottomCenterOf(at), 0, 0);
                if (i > 0) {
                    // Something stands in the first place, and in the third case also in the second.
                    level.setBlockAndUpdate(at.offset(-1, 0, 3), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(at.offset(i - 1, 0, 3), Blocks.STONE.defaultBlockState());
                }
                // From behind, from both sides, and from ahead.
                Vec3 start = p.position().add(new Vec3(0, 0, -14).yRot((float) (Math.PI / 2 * from)));
                Warhorse h = Horses.create(level, "courser");
                h.snapTo(start.x, start.y, start.z, 0, 0);
                level.addFreshEntity(h);
                called.put(h, p);
            }
        }
        // Where they stood when they came to a halt; afterwards they look for grass.
        Map<Warhorse, Vec3> there = new HashMap<>();
        helper.startSequence()
                .thenExecuteAfter(5, () -> { })
                .thenWaitUntil(() -> {
                    if (helper.getTick() % 10 == 0) {
                        called.forEach((h, p) -> {
                            if (!there.containsKey(h) && Stable.come(h, p)) {
                                h.getNavigation().stop();
                                there.put(h, h.position().subtract(p.position()));
                            }
                        });
                    }
                    helper.assertTrue(there.size() == called.size(), "still on their way: " + called.entrySet().stream().filter(e -> !there.containsKey(e.getKey()))
                            .map(e -> e.getKey().position().subtract(e.getValue().position()) + (level.isPositionEntityTicking(e.getKey().blockPosition()) ? "" : " asleep") + " after " + e.getKey().tickCount).toList());
                })
                .thenExecute(() -> there.forEach((h, off) -> {
                    helper.assertTrue(off.z > 0.7 && off.length() < 6, "a horse stands " + off + " from its rider");
                    h.discard();
                }))
                .thenExecute(() -> middles.forEach(m -> awake(level, m, false)))
                .thenSucceed();
    }

    /** Once the college lends out its mages, some stand among the archers of a host, and what they throw flies over the field. */
    @GameTest(maxTicks = 4000, environment = "dynasty-gametest:alone")
    public void magesMarchWithTheHosts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 at = field(level, 30);
        Swordsman friend = new Swordsman(level, at.add(0, 0, 100), null, null, 93);
        Hero hero = Heroes.of(friend.player);
        hero.begin(new Creation("Aldric", "dynasty:ostrane", "squire", 0, Map.of(Attribute.MIGHT, 3, Attribute.WILL, 3)));
        hero.saga().flags().add("college_open");
        FieldBattle b = Battles.begin(level, -1, BlockPos.containing(at), 0, 1, army("ostrane:footman=20,bowman=27,marksman=12"), army("vaelmark:footman=34,bowman=6"));
        friend.leave();
        int[] mages = new int[1];
        Set<Integer> bolts = new HashSet<>();
        int[] passed = new int[1];
        helper.onEachTick(() -> {
            if (b.isReady() && b.stage() == FieldBattle.Stage.FORMING && passed[0]++ > 60) {
                b.sound();
            }
            b.bodies().values().stream().filter(n -> n.role().id().startsWith("lantern_")).findFirst()
                    .ifPresent(n -> level.getEntitiesOfClass(SpellBolt.class, n.getBoundingBox().inflate(60)).forEach(s -> bolts.add(s.getId())));
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(b.stage() == FieldBattle.Stage.FIGHTING, "the horn has not sounded"))
                .thenExecute(() -> {
                    mages[0] = (int) b.bodies().values().stream().filter(n -> n.role().id().startsWith("lantern_")).count();
                    helper.assertTrue(mages[0] > 0 && mages[0] < 20, "of 39 archers " + mages[0] + " are mages");
                })
                .thenWaitUntil(() -> helper.assertTrue(bolts.size() >= 6, "only " + bolts.size() + " spells by " + mages[0] + " mages, the battle is " + b.stage() + " with " + b.fallen(0) + " and " + b.fallen(1) + " fallen"))
                .thenExecute(() -> Battles.drop(b))
                .thenSucceed();
    }

    private static void awake(ServerLevel level, BlockPos at, boolean on) {
        ChunkPos c = ChunkPos.containing(at);
        for (int i = 0; i < 49; i++) {
            level.setChunkForced(c.x() + i % 7 - 3, c.z() + i / 7 - 3, on);
        }
    }

    private static Muster army(String spec) {
        String[] p = spec.split(":");
        Map<TroopKind, Integer> men = new EnumMap<>(TroopKind.class);
        for (String part : p[1].split(",")) {
            String[] kv = part.split("=");
            men.put(TroopKind.valueOf(kv[0].toUpperCase(Locale.ROOT)), Integer.parseInt(kv[1]));
        }
        return new Muster(p[0], p[0], p[0], 8, 0.5, new Roster(men), List.of());
    }

    private static void trace(FieldBattle b, int tick) {
        StringBuilder out = new StringBuilder("t" + tick + " " + b.stage());
        for (int side = 0; side < 2; side++) {
            out.append(" | ");
            for (var g : b.field().force(side).groups()) {
                double x = 0;
                double z = 0;
                int n = 0;
                for (Soldier s : g.members()) {
                    if (s.steady()) {
                        x += s.x();
                        z += s.z();
                        n++;
                    }
                }
                out.append("%s %d %s/%s (%.0f %.0f) ".formatted(g.name(), n, g.order(), g.formation(), x / Math.max(1, n) - b.field().middleX(), z / Math.max(1, n) - b.field().middleZ()));
            }
            out.append("fallen ").append(b.fallen(side)).append(" reserve ").append(b.field().force(side).reserve());
        }
        DynastyMod.LOG.info(out.toString());
    }

    /** A host of all arms. */
    static Muster army(String culture, int size) {
        return new Muster(culture, culture, culture, 8, 0.5, WarCommands.allArms(size), List.of());
    }

    /** A wide meadow far from every other test. */
    static Vec3 field(ServerLevel level, int n) {
        int cx = 600 + n * 40;
        int cz = 600;
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                level.getChunk(cx + x, cz + z);
            }
        }
        int x = cx * 16 + 8;
        int z = cz * 16 + 8;
        return new Vec3(x + 0.5, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5);
    }

    /** @param b a battle @return those of its people who are in the world */
    static List<HumanoidNpc> people(FieldBattle b) {
        return List.copyOf(b.bodies().values());
    }
}
