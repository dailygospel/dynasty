package dev.dynasty.mod.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.dynasty.combat.Act;
import net.minecraft.world.phys.AABB;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.entity.DynastyArrow;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Direction;
import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.Guise;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Looks at a fight through a real client: every weapon in the player's hands, blocks, a bow being drawn, and bandits up
 * close. Takes the pictures for docs/verification/M3.md; {@link ContinentGameTests} and the combat tests do the judging.
 */
public final class CombatTour implements FabricClientGameTest {
    private static final double GROUND = -60;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Guide.wants("combat")) {
            Guide.finish(context);
            return;
        }
        context.getInput().resizeWindow(Guide.WIDTH, Guide.HEIGHT);
        context.runOnClient(m -> m.options.renderDistance().set(8));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.waitTicks(40);
            server(world, (s, p) -> {
                command(s, "time set 2500");
                command(s, "gamerule minecraft:advance_time false");
                command(s, "gamerule minecraft:spawn_mobs false");
                command(s, "weather clear");
                p.setGameMode(GameType.SURVIVAL);
            });
            Map<String, Scene> scenes = new LinkedHashMap<>();
            scenes.put("gallery", CombatTour::gallery);
            scenes.put("hands", CombatTour::hands);
            scenes.put("outside", CombatTour::thirdPerson);
            scenes.put("blows", CombatTour::blows);
            scenes.put("fight", CombatTour::fight);
            scenes.put("breath", CombatTour::breath);
            scenes.put("bow", CombatTour::bow);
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

    /** Every face of every role, side by side. */
    private static void gallery(ClientGameTestContext context, TestSingleplayerContext world) {
        int row = 0;
        for (String role : DynastyEntities.people().keySet()) {
            double z = 1000 + 40 * row++;
            server(world, (s, p) -> {
                p.setGameMode(GameType.SPECTATOR);
                p.teleportTo(s.overworld(), 0.5, GROUND + 0.35, z - 3.4, Set.of(), 0, 4, true);
                for (int i = 0; i < 6; i++) {
                    person(s, role, i % 3, (i - 2.5) * 1.35, z, i < 3 ? 180 : 20);
                }
            });
            context.waitTicks(25);
            shoot(context, "people-" + role);
        }
    }

    /** What the player sees of their own hands, moment by moment. */
    private static void hands(ClientGameTestContext context, TestSingleplayerContext world) {
        server(world, (s, p) -> {
            command(s, "kill @e[type=!player]");
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(s.overworld(), 0.5, GROUND, 0.5, Set.of(), 0, 6, true);
        });
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
        equip(context, world, "arming_sword", "round_shield");
        shoot(context, "fp-sword");
        moments(context, "fp-sword-swing", 6, 3, 2, 2, 3);
        block(context, "fp-shield-block");
        equip(context, world, "greatsword", null);
        shoot(context, "fp-greatsword");
        moments(context, "fp-greatsword-swing", 7, 3, 2, 2, 3);
        block(context, "fp-greatsword-block");
        equip(context, world, "bearded_axe", null);
        shoot(context, "fp-axe");
        equip(context, world, "hunting_bow", null);
        shoot(context, "fp-bow");
        context.getInput().holdKey(o -> o.keyAttack);
        context.waitTicks(14);
        shoot(context, "fp-bow-half");
        context.waitTicks(14);
        shoot(context, "fp-bow-full");
        context.getInput().releaseKey(o -> o.keyAttack);
        context.waitTicks(3);
        shoot(context, "fp-bow-loosed");
        context.waitTicks(20);
        context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        context.waitTicks(5);
        shoot(context, "inventory");
        context.setScreen(() -> null);
    }

    /** The player from outside. */
    private static void thirdPerson(ClientGameTestContext context, TestSingleplayerContext world) {
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        equip(context, world, "arming_sword", "heater_shield");
        shoot(context, "tp-sword");
        moments(context, "tp-sword-swing", 6, 3, 2, 2, 3);
        block(context, "tp-shield-block");
        equip(context, world, "greatsword", null);
        shoot(context, "tp-greatsword");
        moments(context, "tp-greatsword-swing", 7, 3, 2, 2, 3);
        equip(context, world, "hunting_bow", null);
        context.getInput().holdKey(o -> o.keyAttack);
        context.waitTicks(28);
        shoot(context, "tp-bow");
        context.getInput().releaseKey(o -> o.keyAttack);
        context.waitTicks(20);
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        equip(context, world, "arming_sword", "round_shield");
        context.getInput().holdKey(o -> o.keyUp);
        context.getInput().holdKey(o -> o.keySprint);
        context.waitTicks(12);
        shoot(context, "tp-run");
        context.getInput().releaseKey(o -> o.keySprint);
        context.getInput().releaseKey(o -> o.keyUp);
        context.waitTicks(10);
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
    }

    /** A bow, tick by tick: through the archer's eyes, from the front, and an archer of the realm from the side; and the way arrows fly. */
    private static void bow(ClientGameTestContext context, TestSingleplayerContext world) {
        server(world, (s, p) -> {
            command(s, "kill @e[type=!player]");
            p.teleportTo(s.overworld(), 800.5, GROUND, 0.5, Set.of(), 0, 4, true);
        });
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
        equip(context, world, "hunting_bow", null);
        draw(context, "bow-own");
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        draw(context, "bow-front");
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
        equip(context, world, "arming_sword", null);
        server(world, (s, p) -> {
            HumanoidNpc n = person(s, "archer", 1, 800.5, 3.4, 90);
            n.setNoAi(false);
            n.setAggressive(true);
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(s.overworld(), 800.2, GROUND, 0.7, Set.of(), 0, 8, true);
        });
        context.waitTicks(20);
        shoot(context, "bow-side-00");
        server(world, (s, p) -> archer(s).press(Direction.NONE));
        for (int i = 1; i <= 26; i++) {
            context.waitTicks(1);
            if (i % 3 == 1) {
                shoot(context, "bow-side-%02d".formatted(i));
            }
        }
        server(world, (s, p) -> archer(s).release());
        for (int i = 27; i <= 36; i++) {
            context.waitTicks(1);
            shoot(context, "bow-side-%02d".formatted(i));
        }
        server(world, (s, p) -> {
            command(s, "kill @e[type=!player]");
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(s.overworld(), 800.5, GROUND, 40.5, Set.of(), 0, -12, true);
        });
        equip(context, world, "hunting_bow", null);
        context.getInput().holdKey(o -> o.keyAttack);
        context.waitTicks(26);
        context.getInput().releaseKey(o -> o.keyAttack);
        for (int i = 0; i < 45; i++) {
            context.waitTicks(1);
            int t = i;
            String here = context.computeOnClient(m -> m.level.getEntitiesOfClass(DynastyArrow.class, m.player.getBoundingBox().inflate(150)).stream()
                    .map(a -> "%.2f %.2f pitch %.1f yaw %.1f".formatted(a.getY(), a.getZ(), a.getXRot(), a.getYRot())).findFirst().orElse("none"));
            String[] there = {""};
            server(world, (s, p) -> there[0] = p.level().getEntitiesOfClass(DynastyArrow.class, p.getBoundingBox().inflate(150)).stream()
                    .map(a -> "%.2f %.2f pitch %.1f".formatted(a.getY(), a.getZ(), a.getXRot())).findFirst().orElse("none"));
            DynastyMod.LOG.info("[tour] arrow {} seen {} | true {}", t, here, there[0]);
            if (i < 6) {
                shoot(context, "bow-flight-" + i);
            }
        }
    }

    private static Fighter archer(MinecraftServer s) {
        return Combat.of(s.overworld().getEntitiesOfClass(HumanoidNpc.class, new AABB(790, GROUND - 2, -10, 810, GROUND + 5, 10)).getFirst()).fighter();
    }

    private static void draw(ClientGameTestContext context, String name) {
        shoot(context, name + "-00");
        context.getInput().holdKey(o -> o.keyAttack);
        for (int i = 1; i <= 26; i++) {
            context.waitTicks(1);
            if (i % 3 == 1) {
                shoot(context, name + "-%02d".formatted(i));
            }
        }
        context.getInput().releaseKey(o -> o.keyAttack);
        for (int i = 27; i <= 36; i++) {
            context.waitTicks(1);
            shoot(context, name + "-%02d".formatted(i));
        }
        context.waitTicks(20);
    }

    /** Blades that meet somebody, tick by tick: through the fighter's own eyes and from outside. */
    private static void blows(ClientGameTestContext context, TestSingleplayerContext world) {
        blow(context, world, "flesh", "cutthroat", "arming_sword", false, false);
        blow(context, world, "mail", "guard", "greatsword", false, false);
        blow(context, world, "slam", "cutthroat", "greatsword", true, false);
        blow(context, world, "flesh-seen", "cutthroat", "arming_sword", false, true);
        blow(context, world, "slam-seen", "brute", "greatsword", true, true);
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
    }

    private static void blow(ClientGameTestContext context, TestSingleplayerContext world, String name, String role, String weapon, boolean heavy, boolean seen) {
        equip(context, world, weapon, null);
        server(world, (s, p) -> {
            command(s, "kill @e[type=!player]");
            Guise.wear(p, Guise.of(seen ? "squire" : "huntsman", 0));
            p.teleportTo(s.overworld(), 400.5, GROUND, 0.5, Set.of(), 0, 8, true);
            HumanoidNpc n = person(s, role, 1, 400.5, 2.4, 180);
            n.setHealth(heavy ? 1 : n.getMaxHealth());
        });
        context.runOnClient(m -> m.options.setCameraType(seen ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
        context.waitTicks(25);
        if (heavy) {
            context.getInput().holdKey(o -> o.keyAttack);
            context.waitTicks(14);
            context.getInput().releaseKey(o -> o.keyAttack);
        } else {
            context.getInput().pressKey(o -> o.keyAttack);
            context.waitTicks(4);
        }
        for (int i = 0; i < 12; i++) {
            shoot(context, "blow-" + name + "-" + (char) ('a' + i));
            context.waitTicks(1);
        }
        context.waitTicks(20);
        shoot(context, "blow-" + name + "-z");
    }

    /** A cutthroat, close up, while the player stands and blocks; then an archer and a brute. */
    private static void fight(ClientGameTestContext context, TestSingleplayerContext world) {
        equip(context, world, "arming_sword", "round_shield");
        server(world, (s, p) -> {
            p.teleportTo(s.overworld(), 200.5, GROUND, 0.5, Set.of(), 0, 4, true);
            HumanoidNpc n = person(s, "cutthroat", 0, 200.5, 5, 180);
            n.setNoAi(false);
            HumanoidNpc b = person(s, "brute", 1, 203, 6, 180);
            b.setNoAi(false);
        });
        context.getInput().holdKey(o -> o.keyUse);
        for (int i = 0; i < 12; i++) {
            for (int t = 0; t < 9; t++) {
                face(context);
                context.waitTicks(1);
            }
            shoot(context, "fight-" + (char) ('a' + i));
        }
        context.getInput().releaseKey(o -> o.keyUse);
        server(world, (s, p) -> command(s, "kill @e[type=!player]"));
        context.waitTicks(16);
        shoot(context, "fight-death");
    }

    /** What a dash and a run cost, on this screen and on the server, and that nobody runs without breath. */
    private static void breath(ClientGameTestContext context, TestSingleplayerContext world) {
        equip(context, world, "arming_sword", "round_shield");
        server(world, (s, p) -> p.teleportTo(s.overworld(), 600.5, GROUND, 0.5, Set.of(), 0, 4, true));
        context.waitTicks(100);
        context.getInput().pressKey(InputConstants.KEY_LALT);
        context.waitTicks(12);
        shoot(context, "breath-dash");
        double left = left(context, world);
        expect(left > 65 && left < 80, "a dash left " + left);
        context.waitTicks(60);
        context.getInput().holdKey(o -> o.keyUp);
        context.getInput().holdKey(o -> o.keySprint);
        context.waitTicks(100);
        shoot(context, "breath-run");
        left = left(context, world);
        expect(left > 60 && left < 80, "five seconds of running left " + left);
        context.waitFor(m -> OwnFight.fighter().isExhausted(), 400);
        context.waitTicks(3);
        shoot(context, "breath-spent");
        expect(!context.computeOnClient(m -> m.player.isSprinting()), "nobody runs without breath");
        context.waitFor(m -> m.player.isSprinting(), 120);
        context.getInput().releaseKey(o -> o.keySprint);
        context.getInput().releaseKey(o -> o.keyUp);
        context.waitTicks(100);
    }

    /** What the player has left, if screen and server agree. */
    private static double left(ClientGameTestContext context, TestSingleplayerContext world) {
        double here = context.computeOnClient(m -> OwnFight.fighter().stamina());
        double[] there = new double[1];
        server(world, (s, p) -> there[0] = Combat.of(p).fighter().stamina());
        expect(Math.abs(here - there[0]) < 6, "the screen says " + here + ", the server " + there[0]);
        return there[0];
    }

    private static void expect(boolean holds, String otherwise) {
        if (!holds) {
            throw new AssertionError(otherwise);
        }
    }

    // ---- helpers

    /** Keeps the eyes on the nearest living enemy, as a player would. */
    private static void face(ClientGameTestContext context) {
        context.runOnClient(m -> m.level.getEntitiesOfClass(HumanoidNpc.class, m.player.getBoundingBox().inflate(16)).stream()
                .filter(LivingEntity::isAlive).min(Comparator.comparingDouble(m.player::distanceToSqr)).ifPresent(n -> {
                    m.player.lookAt(EntityAnchorArgument.Anchor.EYES, n.getEyePosition().subtract(0, 0.35, 0));
                }));
    }

    private static void moments(ClientGameTestContext context, String name, int... waits) {
        context.getInput().pressKey(o -> o.keyAttack);
        for (int i = 0; i < waits.length; i++) {
            context.waitTicks(waits[i]);
            shoot(context, name + "-" + (i + 1));
        }
        context.waitTicks(30);
    }

    private static void block(ClientGameTestContext context, String name) {
        context.getInput().holdKey(o -> o.keyUse);
        context.waitTicks(10);
        if (context.computeOnClient(m -> OwnFight.fighter().act()) != Act.GUARD) {
            throw new AssertionError("The guard did not come up");
        }
        shoot(context, name);
        context.getInput().releaseKey(o -> o.keyUse);
        context.waitTicks(10);
    }

    private static void equip(ClientGameTestContext context, TestSingleplayerContext world, String weapon, String shield) {
        server(world, (s, p) -> {
            p.getInventory().setSelectedSlot(0);
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(DynastyItems.get(weapon)));
            p.setItemSlot(EquipmentSlot.OFFHAND, shield == null ? ItemStack.EMPTY : new ItemStack(DynastyItems.get(shield)));
            p.getInventory().setItem(1, new ItemStack(DynastyItems.get("greatsword")));
            p.getInventory().setItem(2, new ItemStack(DynastyItems.get("bearded_axe")));
            p.getInventory().setItem(3, new ItemStack(DynastyItems.get("hunting_bow")));
            p.getInventory().setItem(4, new ItemStack(DynastyItems.ARROW, 16));
            p.getInventory().setItem(5, new ItemStack(DynastyItems.get("falchion")));
            p.getInventory().setItem(6, new ItemStack(DynastyItems.get("heater_shield")));
            p.getInventory().setItem(7, new ItemStack(DynastyItems.get("round_shield")));
        });
        context.waitTicks(20);
    }

    static HumanoidNpc person(MinecraftServer server, String role, int look, double x, double z, float yaw) {
        HumanoidNpc n = DynastyEntities.person(role).create(server.overworld(), EntitySpawnReason.COMMAND);
        n.setLook(look);
        n.snapTo(x, GROUND, z, yaw, 0);
        n.setYHeadRot(yaw);
        n.yBodyRot = yaw;
        n.setNoAi(true);
        n.setPersistenceRequired();
        server.overworld().addFreshEntity(n);
        return n;
    }

    private interface Scene {
        void play(ClientGameTestContext context, TestSingleplayerContext world);
    }

    private interface Deed {
        void run(MinecraftServer server, ServerPlayer player);
    }

    private static void server(TestSingleplayerContext world, Deed deed) {
        world.getServer().runOnServer(s -> deed.run(s, s.getPlayerList().getPlayers().getFirst()));
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void shoot(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("m3-" + name).disableCounterPrefix());
    }
}
