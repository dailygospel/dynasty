package dev.dynasty.mod.gametest;

import dev.dynasty.combat.Role;
import dev.dynasty.combat.battle.Captain;
import dev.dynasty.combat.battle.Force;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.entity.Baggage;
import dev.dynasty.mod.entity.Guise;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.war.Battles;
import dev.dynasty.mod.war.FieldBattle;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Looks at horses, riders and a battle through a real client. Takes the pictures for docs/verification/M6.md. */
public final class BattleTour implements FabricClientGameTest {
    private static final double GROUND = -60;
    private static final List<String> PEOPLES = List.of("ostrane", "vaelmark", "sarith", "druhmar", "celestine", "grael");

    private interface Scene {
        void play(ClientGameTestContext context, TestSingleplayerContext world);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("battle")) {
            Guide.finish(context);
            return;
        }
        context.getInput().resizeWindow(Guide.WIDTH, Guide.HEIGHT);
        context.runOnClient(m -> m.options.renderDistance().set(10));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.waitTicks(40);
            server(world, (s, p) -> {
                Guide.command(s, "time set 2500");
                Guide.command(s, "gamerule minecraft:advance_time false");
                Guide.command(s, "gamerule minecraft:spawn_mobs false");
                Guide.command(s, "weather clear");
                p.setGameMode(GameType.SPECTATOR);
            });
            Map<String, Scene> scenes = new LinkedHashMap<>();
            scenes.put("stable", BattleTour::stable);
            scenes.put("riders", BattleTour::riders);
            scenes.put("ride", BattleTour::ride);
            scenes.put("camp", BattleTour::camp);
            scenes.put("field", BattleTour::field);
            scenes.put("inside", BattleTour::inside);
            scenes.put("afar", BattleTour::afar);
            scenes.put("pace", BattleTour::pace);
            String wanted = System.getProperty("tour.scenes", "");
            for (var scene : scenes.entrySet()) {
                if (wanted.isEmpty() || Set.of(wanted.split(",")).contains(scene.getKey())) {
                    scene.getValue().play(context, world);
                }
            }
        }
        context.waitTicks(2);
        Guide.finish(context);
    }

    /** Horses in every coat, and in every people's colours. */
    private static void stable(ClientGameTestContext context, TestSingleplayerContext world) {
        server(world, (s, p) -> {
            for (int i = 0; i < 8; i++) {
                horse(s, "rouncey", i, "", (i - 3.5) * 2.4, 1000, 140);
            }
            for (int i = 0; i < 6; i++) {
                horse(s, i % 2 == 0 ? "courser" : "rouncey", i, PEOPLES.get(i), (i - 2.5) * 2.6, 1100, 150);
                horse(s, "destrier", 7 - i, PEOPLES.get(i), (i - 2.5) * 2.8, 1200, 150);
            }
            p.teleportTo(s.overworld(), 0, GROUND + 0.7, 992.5, Set.of(), 0, 6, true);
        });
        context.waitTicks(40);
        shoot(context, "coats");
        server(world, (s, p) -> p.teleportTo(s.overworld(), 0, GROUND + 0.7, 1093, Set.of(), 0, 6, true));
        context.waitTicks(40);
        shoot(context, "colours");
        server(world, (s, p) -> p.teleportTo(s.overworld(), 0, GROUND + 0.7, 1192.5, Set.of(), 0, 6, true));
        context.waitTicks(40);
        shoot(context, "destriers");
    }

    /** All twelve kinds of riders. */
    private static void riders(ClientGameTestContext context, TestSingleplayerContext world) {
        List<String> all = Combat.content().roles().values().stream().filter(r -> r.steed().isPresent()).map(Role::id).toList();
        server(world, (s, p) -> {
            for (int i = 0; i < all.size(); i++) {
                double x = (i % 4 - 1.5) * 3.2;
                double z = 1300 + i / 4 * 100;
                HumanoidNpc n = CombatTour.person(s, all.get(i), i, x, z, 155);
                Warhorse h = Warhorse.under(s.overworld(), n, null, all.get(i).split("_")[0]);
                h.setNoAi(true);
            }
        });
        for (int i = 0; i < all.size(); i += 4) {
            double z = 1300 + i / 4 * 100;
            server(world, (s, p) -> p.teleportTo(s.overworld(), 0, GROUND + 1.2, z - 7, Set.of(), 0, 5, true));
            context.waitTicks(40);
            shoot(context, "riders-" + (char) ('a' + i / 4));
        }
    }

    /** The player in the saddle, from a walk to a gallop, over a wall, and with a lance. */
    private static void ride(ClientGameTestContext context, TestSingleplayerContext world) {
        server(world, (s, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            Guise.wear(p, Guise.of("squire", 0));
            p.teleportTo(s.overworld(), 0.5, GROUND, 0.5, Set.of(), 0, 8, true);
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(DynastyItems.get("lance")));
            p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(DynastyItems.get("heater_shield")));
            Guide.command(s, "fill -4 -60 90 4 -60 90 minecraft:cobblestone_wall");
            Warhorse h = horse(s, "courser", 3, "ostrane", 0.5, 0.5, 0);
            p.startRiding(h, true, false);
            HumanoidNpc n = CombatTour.person(s, "cutthroat", 1, 1.4, 140, 180);
            n.setNoAi(true);
        });
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        context.waitTicks(20);
        shoot(context, "ride-stand");
        context.getInput().holdKey(o -> o.keyUp);
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        for (int i = 0; i < 12; i++) {
            context.waitTicks(4);
            shoot(context, "ride-front-" + (char) ('a' + i));
        }
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        for (int i = 0; i < 6; i++) {
            context.waitTicks(3);
            shoot(context, "ride-back-" + (char) ('a' + i));
        }
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
        for (int i = 0; i < 14; i++) {
            context.waitTicks(4);
            shoot(context, "ride-eyes-" + (char) ('a' + i));
        }
        context.getInput().releaseKey(o -> o.keyUp);
        context.waitTicks(30);
        shoot(context, "ride-halt");
        server(world, (s, p) -> {
            p.stopRiding();
            Guide.command(s, "kill @e[type=!player]");
        });
    }

    /** What six hosts put up, and those who carry their standards. */
    private static void camp(ClientGameTestContext context, TestSingleplayerContext world) {
        // Whoever is put into a sleeping chunk is saved and read again, and forgets what they carry.
        server(world, (s, p) -> p.teleportTo(s.overworld(), 2000, GROUND + 9, -20, Set.of(), 0, 18, true));
        context.waitTicks(40);
        server(world, (s, p) -> {
            for (int i = 0; i < 6; i++) {
                String culture = PEOPLES.get(i);
                double x = 2000 + (i - 2.5) * 11;
                Baggage.put(s.overworld(), Baggage.Kind.PAVILION, culture, new Vec3(x, GROUND, 14), 180);
                Baggage.put(s.overworld(), Baggage.Kind.TENT, culture, new Vec3(x - 2, GROUND, 6), 150);
                Baggage.put(s.overworld(), Baggage.Kind.STANDARD, culture, new Vec3(x + 3.6, GROUND, 9), 180);
                Baggage.put(s.overworld(), Baggage.Kind.RACK, culture, new Vec3(x + 1.6, GROUND, 6), 170);
                s.overworld().setBlockAndUpdate(BlockPos.containing(x + 2, GROUND, 3), Blocks.CAMPFIRE.defaultBlockState());
                Baggage.put(s.overworld(), Baggage.Kind.POT, culture, Vec3.atBottomCenterOf(BlockPos.containing(x + 2, GROUND, 3)), 0);
                HumanoidNpc n = CombatTour.person(s, List.of("footman", "vaelmark_bondi", "sarith_guardsman", "druhmar_clansman", "celestine_legionary", "grael_marcher").get(i), i, x - 2, 0, 170);
                n.bear(culture);
                HumanoidNpc r = CombatTour.person(s, List.of("ostrane_lancer", "vaelmark_outrider", "sarith_faris", "druhmar_stagward", "celestine_cataphract", "grael_lancer").get(i), i, x, 1, 170);
                r.bear(culture);
                Warhorse.under(s.overworld(), r, null, culture).setNoAi(true);
            }
        });
        context.waitTicks(60);
        shoot(context, "camp-all");
        for (int i = 0; i < 6; i += 2) {
            double x = 2000 + (i - 2.5) * 11;
            server(world, (s, p) -> p.teleportTo(s.overworld(), x + 1, GROUND + 1.2, -7, Set.of(), 0, 0, true));
            context.waitTicks(40);
            shoot(context, "camp-" + PEOPLES.get(i));
        }
    }

    /** A field battle: the lines, the clash, and what it looks like from inside. */
    private static void field(ClientGameTestContext context, TestSingleplayerContext world) {
        server(world, (s, p) -> {
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(s.overworld(), 5000.5, GROUND, 0.5, Set.of(), 0, 0, true);
        });
        context.waitTicks(60);
        server(world, (s, p) -> {
            Guide.command(s, "execute positioned 5000 -60 0 rotated 0 0 run dynasty battle 60 " + System.getProperty("tour.sides", "ostrane,vaelmark").replace(',', ' '));
            p.teleportTo(s.overworld(), 5024, GROUND + 9, 6, Set.of(), 50, 22, true);
        });
        context.waitTicks(60);
        shoot(context, "field-lines");
        server(world, (s, p) -> Guide.command(s, "dynasty horn"));
        for (int i = 0; i < 24; i++) {
            context.waitTicks(30);
            boolean near = i % 2 == 1;
            double round = Math.toRadians(200 + i * 14);
            server(world, (s, p) -> {
                Vec3 heart = heart(s, p);
                double far = near ? 5 : 17;
                double x = heart.x + Math.sin(round) * far;
                double z = heart.z - Math.cos(round) * far;
                p.teleportTo(s.overworld(), x, GROUND + (near ? 0.6 : 6), z, Set.of(), (float) Math.toDegrees(round), near ? 6 : 22, true);
            });
            context.waitTicks(10);
            shoot(context, "field-" + (char) ('a' + i));
        }
    }

    /** A battle as whoever fights in it sees it, and how the beaten leave when somebody stands in their way and watches. */
    private static void inside(ClientGameTestContext context, TestSingleplayerContext world) {
        double x = 7000.5;
        server(world, (s, p) -> {
            p.setGameMode(GameType.CREATIVE);
            Guise.wear(p, Guise.of("squire", 0));
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(DynastyItems.get("arming_sword")));
            p.teleportTo(s.overworld(), x, GROUND, 0.5, Set.of(), 0, 0, true);
        });
        context.waitTicks(60);
        server(world, (s, p) -> Guide.command(s, "execute positioned 7000 -60 0 rotated 0 0 run dynasty battle 30 ostrane vaelmark"));
        context.waitTicks(40);
        FieldBattle[] battle = new FieldBattle[1];
        server(world, (s, p) -> {
            battle[0] = Battles.all().getLast();
            battle[0].enter(p, 0, Set.of(Captain.FOOT));
            battle[0].sound();
        });
        context.waitTicks(160);
        for (int i = 0; i < 60 && battle[0].stage() != FieldBattle.Stage.OVER; i++) {
            server(world, (s, p) -> {
                Vec3 heart = heart(s, p);
                p.teleportTo(s.overworld(), heart.x, GROUND, heart.z - 6, Set.of(), 0, 4, true);
            });
            context.waitTicks(20);
            if (i % 4 == 0) {
                shoot(context, "inside-" + (char) ('a' + i / 4));
            }
            context.waitTicks(20);
        }
        server(world, (s, p) -> {
            Force beaten = battle[0].field().force(1 - battle[0].field().winner());
            p.teleportTo(s.overworld(), beaten.edgeX() + 6, GROUND, beaten.edgeZ() + beaten.faceZ() * 8, Set.of(), beaten.faceZ() > 0 ? 160 : 20, 0, true);
        });
        for (int i = 0; i < 8; i++) {
            context.waitTicks(40);
            shoot(context, "inside-leave-" + (char) ('a' + i));
        }
        int side = 1 - battle[0].field().winner();
        long left = world.getServer().computeOnServer(s -> battle[0].bodies().keySet().stream().filter(b -> b.side() == side && b.up()).count());
        System.out.printf("[tour] of the beaten side %d are left%n", left);
    }

    /** The same people a step before and a step behind the lines where they are drawn more simply, seen through a spyglass. */
    private static void afar(ClientGameTestContext context, TestSingleplayerContext world) {
        double z = 3000;
        server(world, (s, p) -> p.teleportTo(s.overworld(), 0.5, GROUND, z - 20, Set.of(), 0, 0, true));
        context.waitTicks(40);
        server(world, (s, p) -> {
            List<String> all = List.of("ostrane_knight", "footman", "vaelmark_bondi", "sarith_guardsman", "druhmar_clansman", "celestine_legionary", "grael_marcher", "commoner");
            for (int i = 0; i < all.size(); i++) {
                CombatTour.person(s, all.get(i), i, (i - 3.5) * 1.6, z, i % 2 == 0 ? 165 : 40).setNoAi(true);
            }
            Warhorse.under(s.overworld(), CombatTour.person(s, "ostrane_lancer", 1, 9, z, 120), null, "ostrane").setNoAi(true);
        });
        int fov = context.computeOnClient(m -> m.options.fov().get());
        for (double far : new double[] {17, 19, 35, 37, 60}) {
            context.runOnClient(m -> m.options.fov().set((int) Math.max(30, Math.toDegrees(2 * Math.atan(5 / far)))));
            server(world, (s, p) -> p.teleportTo(s.overworld(), 0.5, GROUND + 0.3, z - far, Set.of(), 0, 0, true));
            context.waitTicks(30);
            shoot(context, "afar-" + (int) far);
            context.runOnClient(m -> m.options.fov().set(fov));
            context.waitTicks(4);
            shoot(context, "afar-" + (int) far + "-plain");
        }
    }

    /**
     * What a battle costs the thread that draws: an empty field, the lines before the horn, and the fight. The stacks it is found
     * in every other millisecond go into {@code pace-*.txt}, for {@code tools/verify/pace.py}. {@code -Dtour.side=100} sets the size of a side.
     */
    private static void pace(ClientGameTestContext context, TestSingleplayerContext world) {
        AtomicInteger frames = new AtomicInteger();
        LevelRenderEvents.END_MAIN.register(c -> frames.incrementAndGet());
        Thread draws = context.computeOnClient(m -> Thread.currentThread());
        int side = Integer.getInteger("tour.side", 50);
        double x = 7000;
        server(world, (s, p) -> {
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(s.overworld(), x + 0.5, GROUND + 0.6, -6, Set.of(), 0, 4, true);
        });
        context.waitTicks(80);
        sample(context, draws, frames, "empty", 60);
        server(world, (s, p) -> Guide.command(s, "execute positioned " + x + " -60 0 rotated 0 0 run dynasty battle " + side + " ostrane vaelmark"));
        context.waitTicks(60);
        sample(context, draws, frames, "lines", 60);
        server(world, (s, p) -> Guide.command(s, "dynasty horn"));
        context.waitTicks(200);
        server(world, (s, p) -> {
            Vec3 heart = heart(s, p);
            p.teleportTo(s.overworld(), heart.x, GROUND + 0.6, heart.z - 6, Set.of(), 0, 4, true);
        });
        context.waitTicks(10);
        sample(context, draws, frames, "fight", 100);
        server(world, (s, p) -> Guide.command(s, "kill @e[type=!player]"));
        context.waitTicks(40);
    }

    private static void sample(ClientGameTestContext context, Thread draws, AtomicInteger frames, String name, int ticks) {
        shoot(context, "pace-" + name);
        Map<String, Integer> where = new TreeMap<>();
        AtomicBoolean on = new AtomicBoolean(true);
        Thread watch = Thread.ofPlatform().daemon().start(() -> {
            while (on.get()) {
                StringJoiner stack = new StringJoiner(";");
                for (StackTraceElement e : draws.getStackTrace()) {
                    stack.add(e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName());
                }
                where.merge(stack.toString(), 1, Integer::sum);
                LockSupport.parkNanos(1_000_000);
            }
        });
        frames.set(0);
        long from = System.nanoTime();
        context.waitTicks(ticks);
        double ms = (System.nanoTime() - from) / 1e6;
        int seen = frames.get();
        on.set(false);
        join(watch);
        System.out.printf("[tour] %s: %d pictures, %.1f ms each%n", name, seen, ms / seen);
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of("pace-" + name + ".txt")))) {
            out.println(ms / seen);
            where.forEach((k, n) -> out.println(n + " " + k));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void join(Thread t) {
        try {
            t.join();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Where the fight is thickest: who has the most enemies and friends within reach. */
    static Vec3 heart(MinecraftServer s, ServerPlayer p) {
        List<HumanoidNpc> all = s.overworld().getEntitiesOfClass(HumanoidNpc.class, p.getBoundingBox().inflate(120), LivingEntity::isAlive);
        Vec3 best = p.position();
        long most = -1;
        for (HumanoidNpc n : all) {
            long foes = all.stream().filter(o -> o.ranks() != n.ranks() && o.distanceToSqr(n) < 20).count();
            long busy = 40 * Math.min(4, foes) + all.stream().filter(o -> o.distanceToSqr(n) < 36).count();
            if (busy > most) {
                most = busy;
                best = n.position();
            }
        }
        return best;
    }

    private static Warhorse horse(MinecraftServer s, String kind, int coat, String colours, double x, double z, float yaw) {
        Warhorse h = Horses.create(s.overworld(), kind);
        h.setCoat(coat);
        h.setColours(colours);
        h.snapTo(x, GROUND, z, yaw, 0);
        h.yBodyRot = yaw;
        h.setYHeadRot(yaw);
        h.setPersistenceRequired();
        s.overworld().addFreshEntity(h);
        return h;
    }

    private interface Deed {
        void run(MinecraftServer server, ServerPlayer player);
    }

    private static void server(TestSingleplayerContext world, Deed deed) {
        world.getServer().runOnServer(s -> deed.run(s, s.getPlayerList().getPlayers().getFirst()));
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("m6-" + name).disableCounterPrefix());
    }
}
