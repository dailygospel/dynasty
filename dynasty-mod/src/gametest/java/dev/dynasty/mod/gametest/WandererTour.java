package dev.dynasty.mod.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Gear;
import dev.dynasty.combat.Grade;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.band.Bands;
import dev.dynasty.mod.band.Raid;
import dev.dynasty.mod.band.Rifts;
import dev.dynasty.mod.block.DynastyBlocks;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.saga.Law;
import dev.dynasty.mod.worldgen.CellarGameTests;
import dev.dynasty.mod.worldgen.Cellars;
import dev.dynasty.rpg.Saga;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.client.campaign.Atlas;
import dev.dynasty.mod.client.campaign.NewCampaignScreen;
import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.client.holding.HoldingScreen;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.saga.Lore;
import dev.dynasty.mod.client.saga.Tales;
import dev.dynasty.mod.client.screen.Book;
import dev.dynasty.mod.client.screen.CounterScreen;
import dev.dynasty.mod.client.screen.CreationScreen;
import dev.dynasty.mod.client.screen.DefeatScreen;
import dev.dynasty.mod.client.screen.DynastyTitleScreen;
import dev.dynasty.mod.client.screen.LoadScreen;
import dev.dynasty.mod.client.screen.PauseMenu;
import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.client.ui.TextField;
import dev.dynasty.mod.combat.ArmourItem;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.crime.Cell;
import dev.dynasty.mod.crime.Stores;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Keepsake;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.holding.Grounds;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.mod.people.Footing;
import dev.dynasty.mod.people.Ways;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Trails;
import dev.dynasty.mod.people.Retinue;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Answers;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.work.Hired;
import dev.dynasty.mod.work.Worksites;
import dev.dynasty.mod.stage.Marks;
import dev.dynasty.mod.vault.Crown;
import dev.dynasty.mod.vault.DelveDirector;
import dev.dynasty.mod.vault.VaultDirector;
import dev.dynasty.mod.war.Battles;
import dev.dynasty.mod.war.FieldBattle;
import dev.dynasty.mod.war.Hosts;
import dev.dynasty.rpg.company.Company;
import dev.dynasty.rpg.company.Mount;
import dev.dynasty.rpg.story.Quest;
import dev.dynasty.rpg.story.QuestLog;
import dev.dynasty.rpg.story.Scenes;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.strategy.holding.Box;
import dev.dynasty.strategy.holding.Building;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.worldgen.SettlementType;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.Spot;
import dev.dynasty.terrain.Sundered;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Plays the first three stories from the main menu to Maud's thanks with a real client: makes a character, learns from Hob,
 * takes the grain back, holds a village, talks, reads, fights with steel and spells, goes down into the vault and comes back. Takes the pictures for docs/verification/M4.md.
 */
public final class WandererTour implements FabricClientGameTest {
    /** Plays without taking pictures: for playing it over and over, {@code -Dtour.fast=true}. */
    private static final boolean FAST = Boolean.getBoolean("tour.fast");
    /** What the crown is asked for: a castle or a town. Not every crown has a town to spare; seed 1 has. */
    private static final SettlementType SEAT = SettlementType.valueOf(System.getProperty("tour.seat", "castle").toUpperCase(java.util.Locale.ROOT));
    private static final int LOAD_TICKS = 6000;
    /** A saved world to go on in, {@code -Dtour.world=/path/to/saves/World}, with the chapters that are still to be played; without it a new one is made. */
    private static final String WORLD = System.getProperty("tour.world", "");
    /** Whether any picture is to be taken at all, and a small window would only spoil it. */
    private static final boolean BLIND = FAST && System.getProperty("tour.pictures", "").isEmpty();

    private ClientGameTestContext context;
    private final Set<BlockPos> robbed = new java.util.HashSet<>();

    @Override
    public void runTest(ClientGameTestContext c) {
        if (!Guide.wants("wanderer")) {
            Guide.finish(c);
            return;
        }
        context = c;
        context.getInput().resizeWindow(BLIND ? 640 : Guide.WIDTH, BLIND ? 360 : Guide.HEIGHT);
        context.runOnClient(m -> {
            m.options.renderDistance().set(BLIND ? 5 : 10);
            m.gui.setScreen(new DynastyTitleScreen());
        });
        context.waitTicks(20);
        shoot("title");
        if (WORLD.isEmpty()) {
            create();
        } else {
            context.runOnClient(m -> OlderTour.copy(java.nio.file.Path.of(WORLD), m.getLevelSource().getBaseDir().resolve("Older")));
            OlderTour.open(context);
            context.waitTicks(100);
            Stream.of(System.getProperty("tour.deeds", "").split(",")).filter(d -> !d.isBlank()).forEach(this::deed);
        }
        if (System.getProperty("dynasty.chapters", "").equals("drill")) {
            drill();
        } else {
            play();
        }
        context.runOnClient(m -> m.disconnectFromWorld(Component.empty()));
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
        Guide.finish(context);
    }

    private void play() {
        chapter("guide", this::guide);
        chapter("ride", this::ride);
        chapter("arrival", this::arrival);
        chapter("road", this::road);
        chapter("village", this::village);
        chapter("book", this::book);
        chapter("belongings", this::belongings);
        chapter("magic", this::magic);
        chapter("town", this::town);
        chapter("neighbours", this::neighbours);
        chapter("smith", this::smith);
        chapter("camp", this::camp);
        chapter("stones", this::stones);
        chapter("vault", this::vault);
        chapter("bell", this::bell);
        chapter("home", this::home);
        chapter("company", this::company);
        chapter("banner", this::banner);
        chapter("next", this::next);
        chapter("work", this::work);
        chapter("jobs", this::jobs);
        chapter("friends", this::friends);
        chapter("parade", this::parade);
        // Before there is a holding: nobody is a thief in a village of their own.
        chapter("meal", this::meal);
        chapter("theft", this::theft);
        chapter("burglary", this::burglary);
        chapter("lodging", this::lodging);
        chapter("plunder", this::plunder);
        chapter("service", this::service);
        chapter("oath", this::oath);
        chapter("muster", this::muster);
        chapter("war", this::war);
        chapter("rule", this::rule);
        chapter("throne", this::throne);
        chapter("arcane", this::arcane);
        chapter("herd", this::herd);
        chapter("trails", this::trails);
        chapter("crown", this::crown);
        chapter("stories", this::stories);
        if (System.getProperty("dynasty.chapters", "").contains("reel")) {
            reel();
        }
        if (System.getProperty("dynasty.chapters", "").contains("style")) {
            style();
        }
        if (List.of(System.getProperty("dynasty.chapters", "").split(",")).contains("stride")) {
            stride();
        }
        if (List.of(System.getProperty("dynasty.chapters", "").split(",")).contains("follow")) {
            follow();
        }
    }

    /** How a companion and somebody under escort come along a real road, up hill and down dale, as the player's own game shows them. */
    private void follow() {
        deed("join brannoc");
        Guide.onServer(context, (server, player) -> Heroes.of(player).saga().accept(new Contract("tour-escort", Contract.Kind.ESCORT, 0, 1, "", 0, "Wilmot", 10, 1, 9999)));
        AtomicReference<List<Vec3>> road = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            var points = campaign().sim().map().roads().stream().max(Comparator.comparingInt(r -> r.points().size())).orElseThrow().points();
            road.set(points.stream().map(q -> new Vec3(q.x() + 0.5, 0, q.z() + 0.5)).toList());
        });
        context.waitFor(m -> road.get() != null, 100);
        List<Vec3> all = road.get();
        // Out of the gates first.
        int from = 0;
        for (double d = 0; d < 260; from++) {
            d += all.get(from).distanceTo(all.get(from + 1));
        }
        Vec3 start = all.get(from);
        List<Vec3> way = all.subList(from + 1, all.size());
        Guide.onServer(context, (server, player) -> {
            BlockPos g = Footing.ground(player.level(), Mth.floor(start.x), Mth.floor(start.z));
            player.teleportTo(server.overworld(), start.x, g.getY(), start.z, Set.of(), 0, 5, true);
        });
        context.waitTicks(200);
        context.runOnClient(m -> {
            m.options.autoJump().set(true);
            m.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        });
        int[] next = {0};
        travel("foot", way, next, 500);
        context.getInput().pressKey(InputConstants.KEY_H);
        context.waitFor(m -> !m.level.getEntitiesOfClass(Warhorse.class, m.player.getBoundingBox().inflate(5), h -> h.rider() == null).isEmpty(), 600);
        Guide.onServer(context, (server, player) -> player.startRiding(player.level().getEntitiesOfClass(Warhorse.class, player.getBoundingBox().inflate(16), h -> h.owner() == player).getFirst()));
        context.waitTicks(60);
        travel("horse", way, next, 600);
        context.runOnClient(m -> m.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    private void travel(String how, List<Vec3> way, int[] next, int ticks) {
        Map<Integer, Vec3> last = new java.util.HashMap<>();
        Map<Integer, double[]> seen = new java.util.TreeMap<>();
        double[] own = {0};
        Vec3[] was = {null};
        context.getInput().holdKey(o -> o.keyUp);
        for (int i = 0; i < ticks; i++) {
            // While a picture is taken the server runs ahead, and everybody seems to leap after it.
            boolean count = i > 40 && i % 100 > 10;
            context.runOnClient(m -> {
                Entity body = m.player.getVehicle() == null ? m.player : m.player.getVehicle();
                while (next[0] < way.size() - 1 && way.get(next[0]).subtract(body.position()).multiply(1, 0, 1).length() < 4) {
                    next[0]++;
                }
                Vec3 to = way.get(next[0]).subtract(body.position());
                float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
                float turned = HumanoidNpc.turn(body.getYRot(), yaw, body == m.player ? 12 : 3);
                body.setYRot(turned);
                m.player.setYRot(turned);
                if (was[0] != null) {
                    own[0] += body.position().subtract(was[0]).horizontalDistance();
                }
                was[0] = body.position();
                for (Entity e : m.level.entitiesForRendering()) {
                    if (e instanceof HumanoidNpc n && n.hasCustomName() && List.of("Brannoc", "Wilmot").stream().anyMatch(k -> n.getCustomName().getString().contains(k))) {
                        Vec3 at = n.position();
                        double[] t = seen.computeIfAbsent(n.getId(), k -> new double[5]);
                        if (last.containsKey(n.getId()) && count) {
                            double v = at.subtract(last.get(n.getId())).horizontalDistance();
                            double d = at.distanceTo(m.player.position());
                            t[0] = Math.max(t[0], v);
                            t[1] += v > 1.2 ? 1 : 0;
                            t[2] += v < 0.02 && d > 6 ? 1 : 0;
                            t[3] = Math.max(t[3], d);
                            t[4]++;
                        }
                        last.put(n.getId(), at);
                    }
                }
            });
            context.waitTick();
            if (i % 100 == 99) {
                shoot("follow-" + how + "-" + i / 100);
            }
        }
        context.getInput().releaseKey(o -> o.keyUp);
        System.out.printf("[tour] follow on %s: the player made %.0f blocks%n", how, own[0]);
        seen.forEach((id, t) -> System.out.printf("[tour] follow on %s: %d fastest step %.2f, jumps %.0f, halts %.0f, farthest %.1f, seen for %.0f ticks%n", how, id, t[0], t[1], t[2], t[3], t[4]));
        if (seen.values().stream().anyMatch(t -> t[1] > 0)) {
            throw new AssertionError("Somebody jumped about on the road");
        }
    }

    /** How somebody carries sword, shield and head while they stand, guard, walk and run, seen by others and through their own eyes. */
    private void stride() {
        Vec3 stand = clearing(5);
        Guide.onServer(context, (server, player) -> turn(player, stand, stand.add(0, 1.6, -4)));
        context.waitTicks(20);
        shoot("stride-own");
        context.getInput().holdKey(o -> o.keyUse);
        context.waitTicks(12);
        shoot("stride-own-guard");
        for (var view : List.of(net.minecraft.client.CameraType.THIRD_PERSON_FRONT, net.minecraft.client.CameraType.THIRD_PERSON_BACK)) {
            String from = view == net.minecraft.client.CameraType.THIRD_PERSON_FRONT ? "front" : "back";
            context.runOnClient(m -> m.options.setCameraType(view));
            context.waitTicks(6);
            shoot("stride-" + from + "-guard");
            context.getInput().releaseKey(o -> o.keyUse);
            context.waitTicks(20);
            shoot("stride-" + from + "-stand");
            for (boolean fast : new boolean[] {false, true}) {
                Guide.onServer(context, (server, player) -> turn(player, stand, stand.add(0, 1.6, -4)));
                context.waitTicks(5);
                context.getInput().holdKey(o -> o.keyUp);
                if (fast) {
                    context.getInput().holdKey(o -> o.keySprint);
                }
                context.waitTicks(8);
                for (int i = 0; i < 5; i++) {
                    context.waitTicks(3);
                    shoot("stride-" + from + (fast ? "-run-" : "-walk-") + i);
                }
                context.getInput().releaseKey(o -> o.keyUp);
                context.getInput().releaseKey(o -> o.keySprint);
                context.waitTicks(10);
            }
            context.getInput().holdKey(o -> o.keyUse);
            context.waitTicks(12);
        }
        context.getInput().releaseKey(o -> o.keyUse);
        context.runOnClient(m -> m.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        Guide.onServer(context, (server, player) -> {
            stage(player, "guard", 3, stand.add(-1, 0, -4), 0).setNoAi(true);
            stage(player, "footman", 4, stand.add(1, 0, -4), 0).setNoAi(true);
        });
        unseen(() -> {
            for (int i = 0; i < 2; i++) {
                Vec3 who = stand.add(i * 2 - 1, 1.1, -4);
                watch(who.add(1.7, 0.2, 0.6), who);
                context.waitTicks(i == 0 ? 30 : 4);
                shoot("stride-shield-side-" + i);
                watch(who.add(0.9, 0.9, -1.4), who);
                context.waitTicks(4);
                shoot("stride-shield-behind-" + i);
            }
        });
        risen(stand);
    }

    /** Whoever gets up again after a defeat has the sword in hand at once, and it cuts. */
    private void risen(Vec3 stand) {
        // A weapon drawn late in one life has to be there from the start of the next.
        context.getInput().pressKey(o -> o.keyHotbarSlots[4]);
        context.waitTicks(10);
        context.getInput().pressKey(o -> o.keyHotbarSlots[0]);
        context.waitTicks(20);
        Guide.onServer(context, (server, player) -> {
            turn(player, stand, stand.add(0, 1.6, -4));
            Guide.command(server, "gamerule minecraft:keep_inventory true");
            player.kill(player.level());
        });
        context.waitFor(m -> m.gui.screen() instanceof DefeatScreen, 200);
        context.waitTicks(30);
        Guide.press(context, "dynasty.defeat.rise");
        context.waitFor(m -> m.gui.screen() == null && m.player != null && m.player.isAlive(), 200);
        context.waitTicks(15);
        shoot("stride-risen");
        context.getInput().pressKey(o -> o.keyAttack);
        context.waitTicks(4);
        if (context.computeOnClient(m -> OwnFight.fighter().act()) != dev.dynasty.combat.Act.STRIKE) {
            throw new AssertionError("A blow after getting up again does not land");
        }
        shoot("stride-risen-strike");
        context.waitTicks(60);
        shoot("stride-risen-later");
    }

    /** One of everything the style rules in docs/ASSET_GUIDELINES.md are about, always from the same places, to compare before and after. */
    private void style() {
        Vec3 stand = clearing(5);
        shoot("style-hand");
        Guide.onServer(context, (server, player) -> {
            List<String> who = List.of("commoner", "smith", "guard", "footman", "cutthroat", "priest");
            for (int i = 0; i < who.size(); i++) {
                stage(player, who.get(i), 3 + i, stand.add((i - 2.5) * 1.25, 0, -4), 0).setNoAi(true);
            }
        });
        unseen(() -> {
            watch(stand.add(0, 1.75, 0.2), stand.add(0, 1.0, -4));
            context.waitTicks(30);
            shoot("style-people");
            watch(stand.add(-0.6, 1.7, -2.3), stand.add(-0.6, 1.45, -4));
            context.waitTicks(4);
            shoot("style-close");
        });
        Guide.onServer(context, (server, player) -> turn(player, stand, stand.add(0, 1.3, -4)));
        context.waitTicks(20);
        shoot("style-play");
        context.runOnClient(m -> OwnFight.cast(Known.sheet().orElseThrow().wheel().indexOf("firebolt"), Magic.casting("firebolt")));
        for (int i = 0; i < 9; i++) {
            context.waitTicks(3);
            shoot("style-fire-" + i);
        }
        for (String spell : List.of("frost_lance", "mend")) {
            context.waitTicks(60);
            context.runOnClient(m -> OwnFight.cast(Known.sheet().orElseThrow().wheel().indexOf(spell), Magic.casting(spell)));
            for (int i = 0; i < 5; i++) {
                context.waitTicks(4);
                shoot("style-" + spell + "-" + i);
            }
        }
        context.waitTicks(30);
        for (String id : List.of("falchion", "greatsword", "bearded_axe", "spear", "hunting_bow", "heater_shield", "bell_maul", "crosier")) {
            deed("give dynasty:" + id + " 1");
        }
        for (String id : List.of("greatsword", "bearded_axe", "spear", "hunting_bow", "bell_maul")) {
            Guide.onServer(context, (server, player) -> player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("dynasty:" + id)))));
            context.waitTicks(12);
            shoot("style-held-" + id);
            context.runOnClient(m -> m.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            context.waitTicks(6);
            shoot("style-worn-" + id);
            context.runOnClient(m -> m.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        }
        for (String id : List.of("mail_helmet", "leather_armour", "plate_armour", "plate_helmet", "tonic", "stew", "steel_billet")) {
            deed("give dynasty:" + id + " 1");
        }
        context.runOnClient(m -> m.gui.setScreen(new InventoryScreen(m.player)));
        context.waitTicks(10);
        shoot("style-inventory");
        context.runOnClient(m -> m.gui.setScreen(new Book(Book.Page.JOURNAL)));
        context.waitTicks(10);
        shoot("style-book");
        close();
    }

    private void chapter(String name, Runnable play) {
        String only = System.getProperty("dynasty.chapters", "");
        if (!only.isEmpty() && !List.of(only.split(",")).contains(name)) {
            if (!WORLD.isEmpty()) {
                return;
            }
            // What a skipped chapter would have changed.
            switch (name) {
                case "arrival" -> List.of("set met_maud", "start arrival", "finish arrival").forEach(this::deed);
                case "road" -> List.of("start road", "finish road").forEach(this::deed);
                case "village" -> List.of("start bell", "give dynasty:seal_half 1", "event take:journal", "event tell:maud").forEach(this::deed);
                case "town" -> List.of("event tell:corvane", "teach firebolt", "teach frost_lance", "teach mend").forEach(this::deed);
                case "camp" -> List.of("give dynasty:seal_half 1", "event take:seal").forEach(this::deed);
                case "stones" -> List.of("event tell:whole", "event wake:stone_1", "event wake:stone_2", "event wake:stone_3").forEach(this::deed);
                case "vault" -> List.of("event open:vault", "event find:odo").forEach(this::deed);
                case "bell" -> List.of("event slay:prelate", "give dynasty:crown_shard 1", "set shard_kept", "event choose:shard").forEach(this::deed);
                case "home" -> List.of("finish bell", "set met_maud").forEach(this::deed);
                // In front of the camera the wanderer fights alone.
                case "company" -> (only.contains("reel") || only.contains("style") ? List.<String>of() : List.of("join isolde", "start iron")).forEach(this::deed);
                case "banner" -> deed("finish iron");
                case "friends" -> (only.contains("style") ? List.<String>of() : List.of("join brannoc", "join esmeray", "join evander")).forEach(this::deed);
                case "service" -> {
                    go(campaignMark("captain"), 3);
                    Guide.onServer(context, (server, player) -> {
                        Campaign c = CampaignManager.campaign();
                        var holder = c.sim().state().clans().get(c.settlement(c.homeland().castle()).owner());
                        var standing = Heroes.of(player).saga().standing();
                        standing.enlist(holder.kingdom().value(), c.day());
                        standing.serve(25);
                        standing.regard(holder.head().value(), 25);
                    });
                    context.waitTicks(5);
                }
                case "muster" -> List.of("coin 30000", "renown 200", "influence 60").forEach(this::deed);
                default -> { }
            }
            return;
        }
        try {
            play.run();
        } catch (AssertionError e) {
            context.takeScreenshot(TestScreenshotOptions.of("trouble-" + name).disableCounterPrefix());
            throw e;
        }
    }

    // ---- chapters

    private void create() {
        Guide.press(context, "dynasty.menu.new_campaign");
        context.waitFor(m -> m.gui.screen() instanceof NewCampaignScreen);
        context.runOnClient(m -> {
            List<TextField> fields = Guide.widgets(m.gui.screen(), TextField.class);
            fields.get(0).setValue("The Wanderer");
            fields.get(1).setValue(System.getProperty("tour.seed", "3"));
        });
        context.waitTicks(60);
        shoot("campaign");
        long from = System.nanoTime();
        Guide.press(context, "dynasty.new_campaign.begin");
        context.waitFor(m -> m.gui.screen() instanceof CreationScreen, LOAD_TICKS);
        System.out.printf("[tour] in the world after %.1f s%n", (System.nanoTime() - from) / 1e9);
        context.runOnClient(m -> Guide.widgets(m.gui.screen(), TextField.class).getFirst().setValue("Aldric"));
        context.waitTicks(10);
        shoot("creation");
        Guide.create(context);
        shoot("creation-looks");
        for (int i = 0; i < Integer.getInteger("tour.surprises", 1); i++) {
            Guide.press(context, "dynasty.creation.surprise");
            shoot("creation-surprise" + i);
        }
        Guide.press(context, "dynasty.creation.begin");
        context.waitFor(m -> m.gui.screen() == null, 200);
        context.waitTicks(30);
        shoot("begin");
        context.waitTicks(150);
        shoot("arrival");
        if (context.computeOnClient(m -> Known.isUnmade())) {
            throw new AssertionError("The server did not accept the character");
        }
        Guide.onServer(context, (server, player) -> {
            Guide.command(server, "time set 3500");
            Guide.command(server, "gamerule minecraft:advance_time false");
            Guide.command(server, "weather clear");
        });
    }

    /** A wanderer who knows nothing yet is told where to go, and can look up everything else. */
    private void guide() {
        pointed("dynasty.lead.maud");
        shoot("guide-start");
        List<String> spills = new java.util.ArrayList<>();
        for (Lore l : Lore.values()) {
            context.runOnClient(m -> {
                Lore.latest(l);
                m.gui.setScreen(new Book(Book.Page.GUIDE));
            });
            context.waitTicks(4);
            shoot("guide-" + l.name().toLowerCase(java.util.Locale.ROOT));
            // Every explanation has to fit on its page.
            context.runOnClient(m -> {
                int room = Math.min(246, m.getWindow().getGuiScaledHeight() - 12) - 14 - 30 - 34;
                int needs = Skin.lines(l.text(), Lettering.BODY, Math.min(450, m.getWindow().getGuiScaledWidth() - 16) - 122 - 36).size() * Lettering.BODY.line();
                if (needs > room) {
                    spills.add(l + " needs " + needs + " pixels and has " + room);
                }
            });
        }
        if (!spills.isEmpty()) {
            throw new AssertionError("Entries of the guide do not fit: " + spills);
        }
        context.setScreen(() -> null);
        Guide.onServer(context, (server, player) -> {
            player.getInventory().add(new ItemStack(Items.IRON_SWORD));
            player.setHealth(player.getMaxHealth() / 2);
        });
        context.waitTicks(5);
        context.runOnClient(m -> {
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            if (Screen.getTooltipFromItem(m, sword).stream().noneMatch(c -> c.equals(Component.translatable("dynasty.item.homespun").withStyle(net.minecraft.ChatFormatting.GOLD)))) {
                throw new AssertionError("A crafted sword does not say what it is");
            }
        });
        for (int i = 0; i < 5; i++) {
            context.waitTicks(150);
            shoot("guide-tip-" + i);
        }
        Guide.onServer(context, (server, player) -> player.getInventory().clearOrCountMatchingItems(i -> i.is(Items.IRON_SWORD), false, 64, player.inventoryMenu.getCraftSlots()));
        KeyMapping reload = KeyMapping.get("iris.keybind.reload");
        System.out.println("[tour] key that reloads shaders: " + (reload == null ? "no Iris" : reload.saveString()));
        if (reload != null && !reload.isUnbound()) {
            throw new AssertionError("Casting a spell reloads the shaders");
        }
        heal();
    }

    /** Everybody has a horse from the start. It waits beside them, comes when it is called, and is quicker than their feet and slower than what one can buy. */
    private void ride() {
        require("everybody sets out with a horse", h -> h.saga().horse().filter(Mount::isHumble).isPresent());
        require("nobody is told that they have a horse to be content with", h -> h.value("horse") == 0);
        context.getInput().pressKey(InputConstants.KEY_H);
        context.waitFor(m -> !m.level.getEntitiesOfClass(Warhorse.class, m.player.getBoundingBox().inflate(5)).isEmpty(), 400);
        context.waitTicks(40);
        shoot("ride-waits");
        Guide.onServer(context, (server, player) -> {
            Warhorse mine = player.level().getEntitiesOfClass(Warhorse.class, player.getBoundingBox().inflate(16), h -> h.owner() == player).getFirst();
            if (!mine.steed().id().equals(Mount.FIRST) || !player.startRiding(mine)) {
                throw new AssertionError("This is not the horse they set out with, or it will not have them");
            }
        });
        context.waitTicks(10);
        context.getInput().holdKey(o -> o.keyUp);
        double best = 0;
        for (int i = 0; i < 12; i++) {
            context.waitTicks(10);
            double now = context.computeOnClient(m -> m.player.getVehicle() instanceof Warhorse h ? h.gait() : 0.0);
            best = Math.max(best, now);
            if (i == 6) {
                shoot("ride");
            }
        }
        context.getInput().releaseKey(o -> o.keyUp);
        System.out.printf("[tour] the first horse makes %.2f blocks per second%n", best * 20);
        if (context.computeOnClient(m -> OwnFight.fighter().stamina() < OwnFight.fighter().most())) {
            throw new AssertionError("Riding takes the rider's breath");
        }
        context.waitTicks(30);
        Guide.onServer(context, (server, player) -> player.stopRiding());
        context.waitTicks(10);
    }

    /** Wild horses roam the steppe and nobody else's do. One is fed until it trusts, ridden until it gives in, and the old one waits in a stable. */
    /** Where there is no road, but people go all the same. */
    private void trails() {
        for (Trails.Kind kind : new Trails.Kind[] {Trails.Kind.SHORTCUT, Trails.Kind.HIDEOUT}) {
            AtomicReference<List<Vec2[]>> found = new AtomicReference<>();
            for (int i = 0; i < 60 && found.get() == null; i++) {
                Guide.onServer(context, (server, player) -> found.set(Ways.open(kind, 3)));
                context.waitTicks(20);
            }
            if (found.get() == null || found.get().isEmpty()) {
                throw new AssertionError("Nobody has worn a way of the kind " + kind + ": " + found.get());
            }
            int n = 0;
            for (Vec2[] way : found.get()) {
                String name = "m10-trail-" + kind.name().toLowerCase(java.util.Locale.ROOT) + "-" + ++n;
                Guide.onServer(context, (server, player) -> player.setGameMode(GameType.SPECTATOR));
                go(new Vec3(way[0].x, 160, way[0].y), 0);
                context.waitTicks(160);
                for (int high : new int[] {2, 16}) {
                    Guide.onServer(context, (server, player) -> {
                        BlockPos from = Footing.ground(server.overworld(), (int) Math.floor(way[0].x), (int) Math.floor(way[0].y));
                        BlockPos to = Footing.ground(server.overworld(), (int) Math.floor(way[1].x), (int) Math.floor(way[1].y));
                        turn(player, Vec3.atBottomCenterOf(from).add(0, high, 0), Vec3.atBottomCenterOf(to));
                    });
                    context.waitTicks(40);
                    shoot(name + (high > 9 ? "-above" : ""));
                }
                lit(name, way[0]);
                Guide.onServer(context, (server, player) -> player.setGameMode(GameType.SURVIVAL));
            }
        }
    }

    /** Whether a trail under the open sky is as bright as the meadow beside it, once light has had time to come in. */
    private void lit(String name, Vec2 at) {
        int dark = -1;
        int first = -1;
        int ticks = 0;
        for (; ticks < 1200 && dark != 0; ticks += 40) {
            dark = context.computeOnClient(m -> {
                int n = 0;
                for (int dx = -14; dx <= 14; dx++) {
                    for (int dz = -14; dz <= 14; dz++) {
                        int x = (int) Math.floor(at.x) + dx;
                        int z = (int) Math.floor(at.y) + dz;
                        BlockPos b = new BlockPos(x, m.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
                        n += m.level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.DIRT_PATH) && m.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, b) < 14 ? 1 : 0;
                    }
                }
                return n;
            });
            first = first < 0 ? dark : first;
            context.waitTicks(40);
        }
        System.out.printf("[tour] %s: %d dark blocks at first, %d after %d ticks%n", name, first, dark, ticks);
        if (dark > 0) {
            shoot(name + "-dark");
            throw new AssertionError(name + " stays dark in " + dark + " places");
        }
    }

    private void herd() {
        AtomicReference<Vec3> herd = new AtomicReference<>();
        // Herds are where they are, so one looks in a few places.
        for (int i = 0; i < 4 && herd.get() == null; i++) {
            AtomicReference<Vec3> steppe = new AtomicReference<>();
            int on = 48 + 224 * i;
            Guide.onServer(context, (server, player) -> {
                var found = server.overworld().findClosestBiome3d(b -> b.is(DynastyMod.id("steppe")), player.blockPosition().offset(on, 0, on), 6400, 64, 64);
                BlockPos at = found.getFirst();
                server.overworld().getChunk(at);
                steppe.set(Vec3.atBottomCenterOf(Footing.ground(server.overworld(), at.getX(), at.getZ())));
            });
            context.waitFor(m -> steppe.get() != null, 2400);
            go(steppe.get(), 0);
            context.waitTicks(200);
            Guide.onServer(context, (server, player) -> {
                AABB far = player.getBoundingBox().inflate(160);
                // Camels belong to the arid land next door.
                List<AbstractHorse> strange = player.level().getEntitiesOfClass(AbstractHorse.class, far, h -> h.getType() != net.minecraft.world.entity.EntityTypes.CAMEL);
                if (!strange.isEmpty()) {
                    throw new AssertionError("Horses that are not ours are at large: " + strange);
                }
                List<Warhorse> wild = player.level().getEntitiesOfClass(Warhorse.class, far, Warhorse::isWild);
                System.out.printf("[tour] %d wild horses and %d other animals within 160 blocks of %s%n", wild.size(),
                        player.level().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, far).size(), player.blockPosition().toShortString());
                wild.stream().min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(near -> {
                    herd.set(near.position());
                    player.setGameMode(GameType.SPECTATOR);
                });
            });
            context.waitTicks(4);
        }
        if (herd.get() == null) {
            throw new AssertionError("No wild horses on the steppe");
        }
        Guide.onServer(context, (server, player) -> {
            BlockPos g = Footing.ground(server.overworld(), (int) herd.get().x, (int) herd.get().z + 9);
            turn(player, Vec3.atBottomCenterOf(g).add(0, 4, 4), herd.get().add(0, 1, 0));
        });
        context.waitTicks(60);
        shoot("herd");
        Guide.onServer(context, (server, player) -> {
            // Without the tall grass, and without others that want an apple.
            BlockPos g = Footing.ground(server.overworld(), player.getBlockX(), player.getBlockZ());
            BlockPos.betweenClosed(g.offset(-7, -2, -7), g.offset(7, 4, 7)).forEach(b -> {
                if (server.overworld().getBlockState(b).canBeReplaced()) {
                    server.overworld().removeBlock(b, false);
                }
            });
            player.teleportTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5);
            player.level().getEntitiesOfClass(Warhorse.class, player.getBoundingBox().inflate(14), Warhorse::isWild).forEach(Warhorse::discard);
            player.setGameMode(GameType.SURVIVAL);
            Heroes.of(player).saga().horse(new Mount("destrier", 2, "Bramble"));
            player.getInventory().setItem(8, new ItemStack(Items.APPLE, 6));
            Warhorse h = Horses.wild(player.level(), "courser");
            Vec3 at = player.position().add(0, 0, -3);
            h.snapTo(at.x, at.y, at.z, 90, 0);
            h.finalizeSpawn(player.level(), player.level().getCurrentDifficultyAt(h.blockPosition()), EntitySpawnReason.EVENT, null);
            h.addTag("tour");
            player.level().addFreshEntity(h);
        });
        context.waitTicks(20);
        context.getInput().pressKey(o -> o.keyHotbarSlots[8]);
        context.waitTicks(10);
        for (int i = 0; i < 6; i++) {
            face();
            context.getInput().pressKey(o -> o.keyUse);
            context.waitTicks(24);
            if (i == 2) {
                shoot("herd-feeding");
            }
        }
        if (standing(h -> h.player().getItemInHand(InteractionHand.MAIN_HAND).getCount()) > 0) {
            throw new AssertionError("It did not eat what it was given");
        }
        // It trusts them entirely by now, so it gives in at the first try.
        face();
        context.getInput().pressKey(o -> o.keyUse);
        context.waitFor(m -> m.player.getVehicle() instanceof Warhorse h && h.isWild(), 40);
        context.waitTicks(30);
        shoot("herd-bucking");
        context.waitFor(m -> m.player.getVehicle() instanceof Warhorse h && !h.isWild(), 200);
        require("the horse is theirs, and the old one is in the stables", h -> h.saga().horse().filter(m -> m.kind().equals("courser")).isPresent()
                && h.saga().stabled().stream().anyMatch(m -> m.name().equals("Bramble")));
        context.waitTicks(20);
        shoot("herd-tamed");
        Guide.onServer(context, (server, player) -> player.stopRiding());
        go(townsman("innkeeper"), 2);
        context.waitTicks(40);
        talk(n -> n.role().id().equals("innkeeper"));
        say("looking for a horse");
        say("Show me");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        pick("Bramble");
        shoot("herd-stable");
        Guide.press(context, "dynasty.counter.do.ride");
        context.waitTicks(20);
        require("they changed horses", h -> h.saga().horse().filter(m -> m.name().equals("Bramble")).isPresent() && h.saga().stabled().size() == 1);
        close();
    }

    /** Looks at the horse that is to be tamed. */
    private void face() {
        Guide.onServer(context, (server, player) -> {
            Warhorse h = player.level().getEntitiesOfClass(Warhorse.class, player.getBoundingBox().inflate(16), x -> x.entityTags().contains("tour")).getFirst();
            Vec3 off = h.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(2);
            turn(player, h.position().subtract(off), h.position().add(0, 1.1, 0));
        });
        context.waitTicks(4);
    }

    /** With every story told, there is still something to do next. */
    private void next() {
        // Work from the board would come first. Whether what was taken in the inn has been done by the way depends on the world.
        Guide.onServer(context, (server, player) -> List.copyOf(Heroes.of(player).saga().contracts()).forEach(Heroes.of(player).saga()::close));
        context.waitTicks(200);
        pointed("dynasty.lead.");
        shoot("next");
        context.runOnClient(m -> m.gui.setScreen(new Book(Book.Page.JOURNAL)));
        context.waitTicks(8);
        shoot("next-journal");
        context.setScreen(() -> null);
    }

    /** Without a story the tracker names something to do and the compass points to it. */
    private void pointed(String lead) {
        context.waitFor(m -> Tales.followed() != null && Tales.followed().id().equals(Tales.NEXT), 100);
        context.waitFor(m -> Known.world().marks().stream().anyMatch(k -> k.kind().equals("quest") && k.label().key().startsWith(lead)), 100);
    }

    /** Mud to the Knees: a lesson, three thieves, six sacks of grain and a better blade. */
    private void arrival() {
        go(campaignMark("maud"), 6);
        context.waitTicks(60);
        shoot("village");
        talk(n -> n.role().id().equals("reeve"));
        shoot("talk-maud");
        say("What was stolen");
        say("I'll get it back");
        say("I'll find him");
        context.waitTicks(30);
        shoot("arrival-begins");
        go(campaignMark("hob"), 5);
        context.waitTicks(40);
        shoot("hob");
        talk(n -> n.role().id().equals("hob"));
        context.waitTicks(40);
        shoot("talk-hob");
        say("What do you want to see");
        say("Let's go, then");
        context.waitTicks(10);
        lesson();
        shoot("hob-content");
        talk(n -> n.role().id().equals("hob"));
        context.waitTicks(40);
        shoot("talk-hob-coat");
        say("Where do I find");
        say("One at a time");
        require("Hob's coat is on", h -> h.player().getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmourItem);
        go(campaignMark("thieves"), 26);
        context.waitTicks(80);
        ground();
        shoot("thieves-camp");
        go(campaignMark("thieves"), 9);
        ground();
        film("thieves-fight", 5, 12);
        fell("thief");
        context.waitTicks(20);
        require("the thieves are gone", h -> h.value("quest:arrival") == 5);
        look(Keepsake.class, k -> k.topic().equals("grain"));
        shoot("grain");
        use();
        say("Load the grain");
        context.waitTicks(20);
        go(campaignMark("maud"), 5);
        talk(n -> n.role().id().equals("reeve"));
        context.waitTicks(40);
        shoot("talk-maud-grain");
        say("They won't trouble you");
        say("I will");
        go(campaignMark("smith"), 4);
        talk(n -> n.role().id().equals("smith"));
        say("Can you better");
        say("Have a look");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(6);
        pick("Arming Sword");
        context.waitTicks(4);
        shoot("first-forge");
        Guide.press(context, "dynasty.counter.do.forge");
        context.waitTicks(16);
        close();
        context.waitTicks(20);
        shoot("arrival-done");
        require("the first story is over", h -> h.value("done:arrival") == 1);
        pointed("dynasty.lead.road");
    }

    /** Shows Hob what he wants to see, with the keys a player has. */
    private void lesson() {
        KeyMapping dash = KeyMapping.get("key.dynasty.dodge");
        for (int i = 0; i < 60 && standing(h -> (int) h.value("quest:arrival")) == 2; i++) {
            heal();
            aim();
            if (i % 3 == 0) {
                // Nobody dashes before their feet are on the ground.
                context.waitTicks(6);
                context.getInput().pressKey(o -> dash);
                context.waitTicks(14);
            } else if (i % 3 == 1) {
                context.getInput().holdKeyFor(o -> o.keyUse, 40);
            } else {
                Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(20), n -> n.role().id().equals("hob")).forEach(n ->
                        turn(player, n.position().add(n.getLookAngle().multiply(1, 0, 1).normalize().scale(1.7)), n)));
                context.waitTicks(2);
                context.getInput().pressKey(o -> o.keyAttack);
                context.waitTicks(16);
            }
            if (i < 9) {
                shoot("lesson-" + i);
            }
        }
        require("Hob has seen everything he wanted to see", h -> h.value("quest:arrival") == 3);
        context.waitTicks(20);
    }

    /** Puts the player onto the ground where they are, looking the way they look. */
    private void ground() {
        Guide.onServer(context, (server, player) -> {
            BlockPos p = Footing.ground(player.level(), player.getBlockX(), player.getBlockZ());
            player.teleportTo(player.level(), p.getX() + 0.5, p.getY(), p.getZ() + 0.5, Set.of(), 180, 5, true);
        });
        context.waitTicks(4);
    }

    /** A Name Worth Knowing: a letter, two jobs, and a village that does not want to pay twice. */
    private void road() {
        go(campaignMark("maud"), 5);
        talk(n -> n.role().id().equals("reeve"));
        context.waitTicks(40);
        shoot("talk-maud-road");
        say("Would you put in a word");
        say("Thank you, Maud");
        go(campaignMark("innkeeper"), 3);
        talk(n -> n.role().id().equals("innkeeper"));
        context.waitTicks(40);
        shoot("talk-innkeeper-letter");
        say("Any advice");
        say("Good advice");
        deed("event work:done");
        deed("event work:done");
        talk(n -> n.role().id().equals("innkeeper"));
        context.waitTicks(40);
        shoot("talk-rider");
        // Bad news sells no fewer horses.
        say("First, something else");
        say("I'm looking for a horse");
        say("Show me");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(10);
        shoot("horses-during-the-raid");
        close();
        talk(n -> n.role().id().equals("innkeeper"));
        context.waitTicks(40);
        shoot("talk-rider-again");
        say("What was that about");
        context.waitTicks(40);
        shoot("talk-hamo");
        say("I'll go to");
        say("I never heard it");
        go(campaignMark("neighbour"), 5);
        talk(n -> n.role().id().equals("reeve"));
        context.waitTicks(40);
        shoot("talk-reeve-plea");
        say("How will he come");
        say("Blow the horn");
        say("Stand by me. And");
        context.waitTicks(30);
        shoot("raid-horn");
        Guide.onServer(context, (server, player) -> {
            Vec3 to = glade(player, 5);
            player.teleportTo(server.overworld(), to.x, to.y, to.z, Set.of(), 0, 0, true);
        });
        waves("raid", HumanoidNpc::isOutlaw);
        context.waitTicks(20);
        shoot("raid-won");
        require("the village is held", h -> h.value("quest:road") == 5);
        go(campaignMark("neighbour"), 5);
        talk(n -> n.role().id().equals("reeve"));
        context.waitTicks(40);
        shoot("talk-reeve-held");
        say("I'll take it gladly");
        say("Neither do I");
        context.waitTicks(20);
        shoot("road-done");
        require("the second story is over", h -> h.value("done:road") == 1);
        pointed("dynasty.lead.bell");
    }

    /** Stands on one spot against three waves and strikes down whoever gets there. */
    private void waves(String name, Predicate<HumanoidNpc> foe) {
        for (int wave = 1; wave <= 3; wave++) {
            int now = wave;
            context.waitTicks(2);
            for (int i = 0; i < 60 && standing(h -> Raid.wave()) < now; i++) {
                rest(10);
            }
            require("wave " + now + " has come", h -> Raid.wave() == now);
            shoot(name + "-wave-" + now);
            // Whoever waits on the green is found there, wherever the outlaws come from.
            boolean met = false;
            for (int i = 0; i < 120 && !met; i++) {
                rest(10);
                met = standing(h -> Raid.foremost().map(o -> o.distanceTo(h.player().position()) < 9).orElse(true) ? 1 : 0) == 1;
            }
            require("wave " + now + " finds its way to the green", h -> Raid.foremost().map(o -> o.distanceTo(h.player().position()) < 14).orElse(true));
            for (int i = 0; i < 5; i++) {
                Guide.onServer(context, (server, player) -> Raid.foremost().ifPresent(o -> turn(player, player.position(), o.add(0, 1.3, 0))));
                rest(12);
                shoot(name + "-fight-" + now + "-" + i);
            }
            for (int i = 0; i < 40 && standing(h -> Raid.foremost().isPresent() ? 1 : 0) == 1; i++) {
                Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(110), n -> foe.test(n) && n.isAlive())
                        .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), 12)));
                rest(8);
            }
        }
    }

    /** The whole seal goes to Corvane first, and then to the three stones that keep it from turning. */
    private void stones() {
        view("step", 0, "seal", 5);
        context.waitTicks(60);
        use();
        context.waitTicks(10);
        shoot("seal-will-not-turn");
        require("the seal does not turn before the stones burn", h -> h.value("quest:bell") == 5);
        go(campaignMark("corvane"), 4);
        context.waitTicks(40);
        talk(n -> n.role().id().equals("magister"));
        context.waitTicks(40);
        shoot("talk-corvane-whole");
        say("Twice?");
        say("Is anything guarding");
        say("I'll light your stones");
        for (int n = 1; n <= 3; n++) {
            int number = n;
            go(campaignMark("stone_" + n), 20);
            context.waitTicks(60);
            ground();
            shoot("stone-" + n);
            go(campaignMark("stone_" + n), 7);
            ground();
            film("stone-watch-" + n, 4, 12);
            fell("drowned_sentinel", "drowned_acolyte");
            context.waitTicks(20);
            Guide.onServer(context, (server, player) -> {
                Vec3 at = Marks.where(campaign(), "stone_" + number);
                BlockPos bowl = BlockPos.betweenClosedStream(BlockPos.containing(at).offset(0, -8, 0), BlockPos.containing(at).offset(0, 8, 0))
                        .filter(q -> player.level().getBlockState(q).is(DynastyBlocks.LEY_SCONCE)).map(BlockPos::immutable).findFirst().orElseThrow(() -> new AssertionError("no bowl at " + at));
                turn(player, Vec3.atBottomCenterOf(bowl).add(0, -1, 2), Vec3.atCenterOf(bowl));
            });
            context.waitTicks(10);
            shoot("stone-cold-" + n);
            use();
            context.waitTicks(4);
            shoot("stone-wakes-" + n);
            require("watch-stone " + n + " burns", h -> h.value("quest:bell") > 6 || h.saga().quests().entries().get("bell").progress(number - 1) == 1);
            context.waitTicks(30);
            shoot("stone-burns-" + n);
        }
        require("all three stones burn", h -> h.value("quest:bell") == 7);
    }

    private void village() {
        go(campaignMark("maud"), 6);
        context.waitTicks(60);
        talk(n -> n.role().id().equals("reeve"));
        shoot("talk-maud-bell");
        say("What has happened");
        say("Has anyone gone");
        say("I'll find him");
        say("I'll look for it");
        context.waitFor(m -> m.gui.screen() == null, 100);
        context.waitTicks(25);
        shoot("quest-begins");
        go(campaignMark("chapel"), 2.2);
        look(Keepsake.class, k -> true);
        shoot("chapel");
        use();
        say("Turn the page");
        shoot("journal-text");
        say("Turn the page");
        say("Lift the flagstone");
        say("Take the journal");
        context.waitTicks(40);
        shoot("chapel-after");
        go(campaignMark("maud"), 3);
        talk(n -> n.role().id().equals("reeve"));
        say("Who could tell us");
        say("I'll speak to him");
    }

    private void book() {
        for (String page : List.of("character", "spells", "company", "journal", "map")) {
            context.runOnClient(m -> m.gui.setScreen(new Book(
                    Book.Page.valueOf(page.toUpperCase(java.util.Locale.ROOT)))));
            context.waitTicks(page.equals("map") ? 60 : 8);
            shoot("book-" + page);
        }
        Map<String, Function<Minecraft, Screen>> others = new LinkedHashMap<>();
        others.put("pause", m -> new PauseMenu());
        others.put("load", m -> new LoadScreen(null));
        others.put("inventory", m -> new InventoryScreen(m.player));
        others.put("options", m -> new OptionsScreen(new PauseMenu(), m.options));
        others.put("defeat", m -> new DefeatScreen(false));
        others.forEach((name, screen) -> {
            context.runOnClient(m -> m.gui.setScreen(screen.apply(m)));
            context.waitTicks(30);
            shoot("screen-" + name);
        });
        context.setScreen(() -> null);
    }

    /** What is put away is found again, and only what is one's own is listed. */
    private void belongings() {
        AtomicReference<Vec3> wild = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            Campaign c = campaign();
            Vec3 from = player.position();
            for (int i = 0; wild.get() == null; i++) {
                Vec3 at = from.add(Math.cos(i) * (150 + 5 * i), 0, Math.sin(i) * (150 + 5 * i));
                boolean lonely = c.land().plans().stream().noneMatch(p -> Math.hypot(p.info().site().x() - at.x, p.info().site().z() - at.z) < p.reach() + 40)
                        && c.sim().map().pointsOfInterest().stream().noneMatch(p -> Math.hypot(p.x() - at.x, p.z() - at.z) < 80);
                BlockPos ground = lonely ? Footing.ground(server.overworld(), (int) at.x, (int) at.z) : null;
                if (lonely && server.overworld().getFluidState(ground).isEmpty() && server.overworld().getFluidState(ground.below()).isEmpty()) {
                    wild.set(Vec3.atBottomCenterOf(ground));
                }
            }
        });
        context.waitFor(m -> wild.get() != null, 400);
        go(wild.get(), 3);
        BlockPos chest = BlockPos.containing(wild.get());
        Guide.onServer(context, (server, player) -> {
            server.overworld().setBlockAndUpdate(chest, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            // As if it had been filled before anybody kept track.
            ((net.minecraft.world.Container) server.overworld().getBlockEntity(chest)).setItem(5, new ItemStack(Items.COAL, 30));
            Hero h = Heroes.of(player);
            h.saga().horse(new Mount("rouncey", 1, "Bramble"));
            h.saga().load("wine", 4);
            h.saga().load("cloth", 7);
        });
        context.waitTicks(5);
        store(chest, new ItemStack(Items.IRON_INGOT, 12), dev.dynasty.mod.saga.Forge.storied("meridian"));
        require("a chest far from everybody is the player's own", h -> h.saga().chronicle().stashes().size() == 1 && h.saga().chronicle().stashes().getFirst().count() == 43
                && !h.saga().chronicle().stashes().getFirst().within());

        // Two chests side by side are one, whichever half is clicked.
        BlockPos half = chest.offset(0, 0, -4);
        Guide.onServer(context, (server, player) -> {
            var state = net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.SOUTH);
            server.overworld().setBlockAndUpdate(half, state.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT));
            server.overworld().setBlockAndUpdate(half.east(), state.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
        });
        context.waitTicks(5);
        AtomicReference<Integer> slots = new AtomicReference<>();
        for (BlockPos at : List.of(half, half.east())) {
            Guide.onServer(context, (server, player) -> {
                player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5);
                player.openMenu(server.overworld().getBlockState(at).getMenuProvider(server.overworld(), at));
            });
            context.waitTicks(5);
            Guide.onServer(context, (server, player) -> {
                slots.set(player.containerMenu.slots.size());
                player.containerMenu.slots.get(at.equals(half) ? 2 : 50).set(new ItemStack(Items.APPLE, 7));
            });
            context.waitTicks(3);
            Guide.onServer(context, (server, player) -> player.closeContainer());
            context.waitTicks(5);
        }
        Guide.onServer(context, (server, player) -> System.out.println("[tour] large chest: " + slots.get() + " slots, " + Heroes.of(player).saga().chronicle().stashes()));
        require("a large chest is one stash with everything in it", h -> slots.get() == 90 && h.saga().chronicle().stashes().size() == 2
                && h.saga().chronicle().stashes().getFirst().count() == 14);
        Guide.onServer(context, (server, player) -> {
            server.overworld().destroyBlock(half, false);
            server.overworld().destroyBlock(half.east(), false);
        });

        // Under a roof nobody comes, under a tree the horse does.
        var tree = net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        for (var above : List.of(net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState(), tree)) {
            Guide.onServer(context, (server, player) -> {
                BlockPos head = player.blockPosition().above();
                BlockPos.betweenClosed(head.offset(-2, 3, -2), head.offset(2, 3, 2)).forEach(p -> server.overworld().setBlockAndUpdate(p, above));
                // Whatever grows there already must not decide it.
                for (int y = head.getY() + 4; y < head.getY() + 40; y++) {
                    server.overworld().setBlockAndUpdate(head.atY(y), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
            });
            // The light takes a moment.
            context.waitTicks(20);
            require(above + " overhead", h -> !h.player().level().canSeeSky(h.player().blockPosition().above())
                    && Footing.outside(h.player().level(), h.player().blockPosition().above()) == (above == tree));
        }
        // The horse comes from afar, and until it is there the compass knows where it is.
        context.runOnClient(m -> Known.wish(Wish.Kind.WHISTLE, "", 0));
        // A server that has fallen behind needs a while.
        context.waitFor(m -> Known.world().marks().stream().anyMatch(k -> k.kind().equals("horse")), 400);
        Guide.onServer(context, (server, player) -> server.overworld().getEntitiesOfClass(dev.dynasty.mod.mount.Warhorse.class, player.getBoundingBox().inflate(40)).stream()
                .min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(e -> turn(player, player.position(), e)));
        context.waitTicks(3);
        shoot("belongings-horse");
        context.waitTicks(40);

        // In a village somebody else's things stay theirs.
        go(campaignMark("maud"), 4);
        AtomicReference<BlockPos> barrel = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            BlockPos at = player.blockPosition().offset(1, 0, 1);
            server.overworld().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
            ((net.minecraft.world.Container) server.overworld().getBlockEntity(at)).setItem(9, new ItemStack(Items.EMERALD, 3));
            barrel.set(at);
        });
        context.waitTicks(5);
        store(barrel.get());
        require("looking into a barrel makes nothing the player's", h -> h.saga().chronicle().stashes().size() == 1);
        store(barrel.get(), new ItemStack(Items.BREAD, 5));
        require("only the bread is the player's", h -> h.saga().chronicle().stashes().size() == 2 && h.saga().chronicle().stashes().getFirst().things().size() == 1
                && h.saga().chronicle().stashes().getFirst().within());

        context.runOnClient(m -> m.gui.setScreen(new Book(Book.Page.BELONGINGS)));
        context.waitTicks(10);
        shoot("belongings");
        String far = chest.getX() + "," + chest.getY() + "," + chest.getZ();
        context.runOnClient(m -> {
            int right = Guide.widgets(m.gui.screen(), Area.class).stream().mapToInt(a -> a.getX() + a.getWidth()).max().orElse(0);
            int edge = (m.getWindow().getGuiScaledWidth() + Math.min(450, m.getWindow().getGuiScaledWidth() - 16)) / 2;
            if (right > edge) {
                throw new AssertionError("The tabs of the book end " + (right - edge) + " pixels beside it");
            }
            Known.wish(Wish.Kind.SEEK, far, 0);
        });
        context.waitFor(m -> Known.saga().chronicle().sought().isPresent(), 100);
        context.waitTicks(5);
        shoot("belongings-sought");
        // The world stands still while the book is open.
        context.setScreen(() -> null);
        context.waitFor(m -> Known.world().marks().stream().anyMatch(k -> k.kind().equals("stash")), 100);
        shoot("belongings-compass");
        context.runOnClient(m -> m.gui.setScreen(new Book(Book.Page.MAP)));
        context.waitTicks(60);
        shoot("belongings-map");
        context.runOnClient(m -> m.gui.setScreen(new Book(Book.Page.JOURNAL)));
        context.waitTicks(5);
        context.runOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).stream().filter(a -> a.getMessage().equals(Component.translatable("dynasty.road"))).findFirst().orElseThrow().onPress(null));
        context.waitTicks(10);
        shoot("belongings-road");

        // More than fit, and more in one than fits.
        context.setScreen(() -> null);
        Guide.onServer(context, (server, player) -> {
            var c = Heroes.of(player).saga().chronicle();
            List<dev.dynasty.rpg.chronicle.Stash.Thing> lots = java.util.stream.Stream.of("bread", "iron_ingot", "coal", "oak_log", "stone", "arrow", "apple", "string", "bone", "leather", "paper", "book", "torch", "flint")
                    .map(i -> new dev.dynasty.rpg.chronicle.Stash.Thing("minecraft:" + i, 0, "", 64)).toList();
            for (int i = 0; i < 6; i++) {
                c.keep(new dev.dynasty.rpg.chronicle.Stash(10000 + 300 * i, 70, 9000, "Lyonville", i % 2 == 0, lots.subList(0, 2 + 2 * i)));
            }
        });
        context.waitTicks(20);
        context.runOnClient(m -> m.gui.setScreen(new Book(Book.Page.BELONGINGS)));
        context.waitTicks(10);
        context.runOnClient(m -> m.gui.screen().mouseScrolled(0, 0, 0, -1));
        context.waitTicks(5);
        shoot("belongings-many");
        close();

        // Whoever stands before it needs no compass, and a chest that is gone is forgotten.
        go(Vec3.atBottomCenterOf(chest), 1.5);
        require("the compass let go", h -> h.saga().chronicle().sought().isEmpty() && h.saga().chronicle().stash(far).isPresent());
        Guide.onServer(context, (server, player) -> server.overworld().destroyBlock(chest, false));
        context.waitTicks(30);
        require("a broken chest is forgotten", h -> h.saga().chronicle().stash(far).isEmpty());
        heal();
    }

    /** Opens a chest the way a click does, puts something in and closes it. */
    private void store(BlockPos at, ItemStack... things) {
        Guide.onServer(context, (server, player) -> {
            player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5);
            player.openMenu((net.minecraft.world.MenuProvider) server.overworld().getBlockEntity(at));
        });
        context.waitTicks(5);
        Guide.onServer(context, (server, player) -> {
            var slots = player.containerMenu.slots;
            for (int i = 0; i < things.length; i++) {
                slots.get(i).set(things[i]);
            }
        });
        context.waitTicks(3);
        Guide.onServer(context, (server, player) -> player.closeContainer());
        context.waitTicks(5);
    }

    private void magic() {
        deed("teach firebolt");
        deed("teach frost_lance");
        deed("teach mend");
        go(campaignMark("chapel").add(0, 0, 60), 0);
        Guide.onServer(context, (server, player) -> {
            BlockPos at = Footing.ground(player.level(), player.getBlockX(), player.getBlockZ() - 10);
            Bands.spawn(player.level(), at, 2, 3, Purpose.NONE);
        });
        context.waitTicks(15);
        cast(0, "spell-0");
        aim();
        context.waitTicks(20);
        cast(1, "spell-1");
        clear();
        Guide.onServer(context, (server, player) -> player.setHealth(30));
        cast(2, "spell-2");
        context.runOnClient(m -> m.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        Guide.onServer(context, (server, player) -> player.setHealth(30));
        cast(2, "spell-3");
        cast(1, "spell-4");
        context.runOnClient(m -> m.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        // The game overlooks the first move of the mouse after a page was closed.
        context.getInput().moveCursor(1, 0);
        context.waitTicks(2);
        context.getInput().holdKey(InputConstants.KEY_R);
        context.waitTicks(9);
        context.getInput().moveCursor(45, -45);
        context.waitTicks(4);
        shoot("wheel");
        double before = standing(h -> (int) h.saga().mana());
        context.getInput().releaseKey(InputConstants.KEY_R);
        context.waitTicks(20);
        require("letting go of the wheel picks a spell", h -> h.sheet().ready().equals("frost_lance"));
        require("picking a spell casts nothing", h -> h.saga().mana() >= before);
        shoot("wheel-picked");
        for (int press = 0; press < 2; press++) {
            Guide.onServer(context, (server, player) -> Heroes.of(player).saga().mana(1000));
            context.waitTicks(5);
            int full = standing(h -> (int) h.saga().mana());
            // As long as an unhurried finger rests on a key.
            context.getInput().holdKeyFor(InputConstants.KEY_R, 4);
            context.waitTicks(16);
            require("a press casts the picked spell", h -> h.saga().mana() < full);
            require("a cast spell stays picked", h -> h.sheet().ready().equals("frost_lance"));
            context.waitTicks(30);
        }
        clear();
    }

    /** Casts a spell from its slot and films it, from the first gesture to what it leaves behind. */
    private void cast(int slot, String name) {
        aim();
        String spell = context.computeOnClient(m -> Known.sheet().orElseThrow().wheel().get(slot));
        context.runOnClient(m -> OwnFight.cast(slot, Magic.casting(spell)));
        for (int i = 0; i < 10; i++) {
            context.waitTicks(3);
            shoot(name + "-" + i);
        }
        context.waitTicks(20);
        heal();
    }

    /** Turns to the nearest enemy. */
    private void aim() {
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(30), n -> n.isAggressive() && n.isEnemy(player)).stream()
                .min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(e -> turn(player, player.position(), e)));
        context.waitTicks(2);
    }

    private void heal() {
        Guide.onServer(context, (server, player) -> {
            player.setHealth(player.getMaxHealth());
            Heroes.of(player).saga().mana(Heroes.of(player).sheet().maxMana());
        });
    }

    /** Whoever plays one of some parts nearby falls, whether they have noticed the player or not. */
    private void fell(String... roles) {
        for (int i = 0; i < 12; i++) {
            Guide.onServer(context, (server, player) -> {
                player.setHealth(player.getMaxHealth());
                player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.isAlive() && List.of(roles).contains(n.role().id()))
                        .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), 60));
            });
            context.waitTicks(12);
        }
    }

    /** Whoever still threatens the player falls. */
    private void clear() {
        for (int i = 0; i < 12; i++) {
            Guide.onServer(context, (server, player) -> {
                player.setHealth(player.getMaxHealth());
                for (HumanoidNpc n : player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(26), n -> n.isAggressive() && n.isAlive() && n.isEnemy(player))) {
                    if (!n.isShielded()) {
                        n.hurtServer(player.level(), player.damageSources().playerAttack(player), 60);
                    }
                }
            });
            context.waitTicks(12);
        }
    }

    private void town() {
        deed("coin 3000");
        go(campaignMark("corvane"), 4);
        context.waitTicks(40);
        talk(n -> n.role().id().equals("magister"));
        context.waitTicks(40);
        shoot("talk-corvane");
        say("That you'll tell me");
        say("How do I get in");
        say("Where do I find him");
        say("Thank you, Magister");
        context.waitTicks(30);
        shoot("spell-learnt");
        talk(n -> n.role().id().equals("magister"));
        say("Can you teach me anything else");
        say("Let me see");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(6);
        shoot("tomes");
        close();
        talk(n -> n.role().id().equals("merchant"));
        say("Let's trade");
        say("Let me see");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(6);
        shoot("market");
        close();
        Guide.onServer(context, (server, player) -> {
            Vec3 c = player.position();
            player.teleportTo(player.level(), c.x, Footing.ground(player.level(), (int) c.x + 8, (int) c.z + 8).getY() + 9, c.z, Set.of(), 45, 25, true);
        });
        context.waitTicks(4);
        shoot("town");
        context.waitTicks(100);
        Guide.onServer(context, (server, player) -> System.out.printf("[tour] town: %.1f ms a tick, %d people about%n", server.getAverageTickTimeNanos() / 1e6,
                player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(120)).size()));
        context.waitTicks(60);
        heal();
    }

    private void camp() {
        deed("coin 4000");
        go(campaignMark("rook"), 9);
        context.waitTicks(80);
        shoot("camp");
        talk(n -> n.role().id().equals("rook"));
        context.waitTicks(30);
        shoot("talk-rook");
        say("You have half a seal");
        say("I'll buy it");
        say("Bitterly");
        context.waitTicks(20);
        shoot("seal-whole");
    }

    private void vault() {
        view("step", 0, "seal", 5);
        // Whoever lost half of the seal on the way is not shut out for good.
        deed("take dynasty:seal_half 1");
        context.waitTicks(80);
        require("one half of the seal is lost before the door opens", h -> h.value("item:seal_half") == 1 && h.value("quest:bell") == 7);
        shoot("vault-door");
        use();
        for (int i = 0; i < 6; i++) {
            context.waitTicks(14);
            shoot("seal-" + i);
        }
        context.waitTicks(80);
        require("the vault opens for whoever lost half of the seal", h -> h.value("quest:bell") > 7);
        view("step", 0, "seal", 5);
        Guide.onServer(context, (server, player) -> {
            Vec3 in = spot("seal", 4).subtract(spot("step", 0)).multiply(1, 0, 1).normalize();
            Vec3 at = spot("step", 0).add(in.scale(8));
            turn(player, at, at.add(in.scale(10)).add(0, -7, 0));
        });
        context.waitTicks(20);
        shoot("vault-stair");
        view("foe/ante/drowned_sentinel", 0, "foe/hall/drowned_acolyte", 0);
        film("vault-ante", 3, 10);
        clear();
        view("rune/hall", 5, "rune/hall", 0);
        film("vault-hall", 3, 10);
        clear();
        view("sconce/corridor", 3, "trap/0", 2);
        film("vault-runes", 4, 12);
        view("foe/script/drowned_sentinel", 1, "tome", 0);
        film("vault-script", 3, 10);
        clear();
        view("odo", 0, "sconce/hall", 0);
        talk(n -> n.role().id().equals("odo"));
        context.waitTicks(60);
        shoot("talk-odo");
        say("Who rings");
        say("How do I stop him");
        say("Can you walk");
        say("Go home, Odo");
        view("foe/cistern/drowned_sentinel", 1, "foe/cistern/drowned_sentinel", 0);
        film("vault-cistern", 3, 10);
        clear();
        open("cache/treasury", 1.8);
        shoot("vault-treasury");
    }

    private void bell() {
        view("gate/enter", 2, "foe/warden/warden", 0);
        context.waitTicks(40);
        shoot("warden-waits");
        fight("warden", "foe/warden/warden");
        view("gate/shrine", 1, "shrine", 0);
        context.waitTicks(20);
        shoot("shrine");
        view("return", 0, "foe/bell/prelate", 0);
        context.waitTicks(40);
        shoot("bell-hall");
        near("foe/bell/prelate", 6);
        context.waitFor(m -> m.gui.screen() instanceof TalkScreen, 100);
        context.waitTicks(50);
        shoot("talk-prelate");
        close();
        fight("prelate", "foe/bell/prelate");
        context.waitTicks(140);
        near("foe/bell/prelate", 4);
        look(Keepsake.class, k -> k.topic().equals("shard"));
        shoot("shard");
        use();
        context.waitTicks(40);
        shoot("talk-shard");
        say("Take the shard");
        say("[Go]");
        context.waitTicks(30);
        view("foe/bell/prelate", 0, "return", 0);
        context.waitTicks(20);
        shoot("way-home");
    }

    private void home() {
        go(campaignMark("maud"), 6);
        talk(n -> n.role().id().equals("reeve"));
        context.waitTicks(50);
        shoot("talk-home");
        say("There was a man down there");
        context.waitTicks(40);
        shoot("home-thanks");
        close();
        context.waitTicks(30);
        shoot("quest-done");
        context.waitTicks(60);
    }

    private void company() {
        deed("coin 9000");
        deed("renown 30");
        // She only comes in once somebody is near the inn, and Corvane may live at the other end of the town.
        go(seat("town/inn"), 3);
        context.waitTicks(40);
        talk(n -> n.role().id().equals("isolde"));
        context.waitTicks(40);
        shoot("talk-isolde");
        say("You look like you can use");
        say("Come with me");
        say("A fair share");
        say("Welcome, Isolde");
        context.waitTicks(20);
        shoot("isolde-joins");
        talk(n -> n.role().id().equals("innkeeper"));
        say("Is there work");
        say("I'll have a look");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(6);
        shoot("board");
        Guide.press(context, "dynasty.counter.do.accept");
        context.waitTicks(16);
        shoot("board-taken");
        close();
        go(campaignMark("captain"), 3);
        context.waitTicks(60);
        shoot("castle");
        talk(n -> n.role().id().equals("captain"));
        context.waitTicks(40);
        shoot("talk-captain");
        say("I'm hiring");
        say("Let me see them");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        for (int i = 0; i < 3; i++) {
            context.waitTicks(8);
            shoot("hire-" + i);
            Guide.press(context, "dynasty.counter.do.hire");
        }
        close();
        context.waitTicks(40);
        look(HumanoidNpc.class, n -> n.role().id().equals("isolde"));
        shoot("company");
        talk(n -> n.role().id().equals("isolde"));
        say("Who opened the gate");
        say("Then let's go and see him");
        say("We'll find out");
        // The book stops the game, but what is asked for in it has to happen at once all the same.
        context.setScreen(() -> new Book(Book.Page.COMPANY));
        for (Company.Order o : List.of(Company.Order.HOLD, Company.Order.FOLLOW)) {
            Guide.press(context, "dynasty.order." + o.name().toLowerCase(java.util.Locale.ROOT));
            context.waitFor(m -> Known.saga().company().order() == o && m.gui.screen() instanceof Book, 60);
        }
        close();
    }

    private void banner() {
        go(campaignMark("vane"), 9);
        context.waitTicks(80);
        shoot("den");
        talk(n -> n.role().id().equals("vane"));
        context.waitTicks(40);
        shoot("talk-vane");
        say("She has a question");
        say("[Draw]");
        film("vane-fight", 6, 14);
        clear();
        context.waitTicks(40);
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40)).forEach(n ->
                System.out.printf("[tour] %s at %s, health %.0f, %s%n", n.role().id(), n.blockPosition().toShortString(), n.getHealth(), n.isAggressive() ? "fighting" : "calm")));
        talk(n -> n.role().id().equals("vane"));
        context.waitTicks(40);
        shoot("vane-beaten");
        say("Isolde. It's your choice");
        say("She heard you");
        context.waitTicks(40);
        talk(n -> n.role().id().equals("isolde"));
        context.waitTicks(40);
        shoot("isolde-after");
        say("You let him live");
        say("Gladly");
        context.waitTicks(40);
        context.getInput().pressKey(InputConstants.KEY_J);
        context.waitTicks(10);
        shoot("journal-late");
        close();
    }

    // ---- companions and the court

    /** Asks the other three companions along, and sees each of their stories to its end. */
    private void friends() {
        go(campaignMark("maud"), 5);
        meet("brannoc", "I need somebody who can swing that axe", "For people who can't pay for help", "Welcome, Brannoc");
        go(seat("town/guild_hall"), 3);
        meet("esmeray", "How|four thousand|I lost count", "I could use somebody who sees far", "Both. I go places", "Welcome, Esmeray");
        go(seat("town/church"), 0);
        meet("evander", "What do I owe you|Why aren't you", "I could use a healer", "It isn't", "Welcome, Evander");
        for (String who : List.of("brannoc", "esmeray", "evander")) {
            // What a few weeks on the road together would have earned.
            deed("approve " + who + " 20");
        }
        context.setScreen(() -> new Book(Book.Page.COMPANY));
        context.waitTicks(8);
        shoot("m5-book-company");
        over();
        names();
        unpaid();
        blank();
        context.setScreen(() -> new Book(Book.Page.COMPANY));
        context.waitTicks(8);
        shoot("m5-book-company-late");
        over();
        for (String quest : List.of("names", "unpaid", "blank")) {
            require("done:" + quest, hero -> hero.value("done:" + quest) == 1);
        }
    }

    /** A full company of all six peoples in the busiest place there is: how it looks, and what it costs. */
    /** From a shirt to a harness: buys armour, has it bettered, and looks at all of it. */
    private void smith() {
        deed("coin 90000");
        go(townsman("smith"), 2);
        context.waitTicks(40);
        talk(n -> n.role().id().equals("smith"));
        say("I need armour");
        say("Let me see");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(6);
        shoot("gear-shop-wanderer");
        pick("Leather Armour");
        Guide.press(context, "dynasty.counter.do.buy");
        context.waitTicks(10);
        pick("Steel Billet");
        for (int i = 0; i < 2; i++) {
            Guide.press(context, "dynasty.counter.do.buy");
            context.waitTicks(10);
        }
        close();
        // Hob's old coat was on until now, and new armour does not push anything off by itself.
        Guide.onServer(context, (server, player) -> {
            var bags = player.getInventory();
            int slot = bags.findSlotMatchingItem(new ItemStack(DynastyItems.get("leather_armour")));
            if (slot >= 0) {
                ItemStack coat = player.getItemBySlot(EquipmentSlot.CHEST);
                player.setItemSlot(EquipmentSlot.CHEST, bags.getItem(slot));
                bags.setItem(slot, coat);
            }
        });
        require("the armour is on", h -> h.player().getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmourItem);
        deed("give dynasty:mail_helmet 1");
        deed("give dynasty:imperial_steel 1");
        talk(n -> n.role().id().equals("smith"));
        say("Can you better");
        say("Have a look");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        pick("Leather Armour");
        context.waitTicks(6);
        shoot("gear-forge");
        // Chests on the way may have held some, too.
        int steel = standing(h -> (int) h.value("item:steel_billet"));
        Guide.press(context, "dynasty.counter.do.forge");
        context.waitTicks(16);
        shoot("gear-forged");
        require("it is fine now, and the steel is gone", h -> Make.of(h.player().getItemBySlot(EquipmentSlot.CHEST)) == Grade.FINE && h.value("item:steel_billet") == steel - 2);
        close();
        // A wanderer is turned away for more than that, whatever they have in their bags.
        Guide.onServer(context, (server, player) -> player.getInventory().setItem(20, new ItemStack(DynastyItems.IMPERIAL_STEEL, 9)));
        talk(n -> n.role().id().equals("smith"));
        say("Can you better");
        say("Have a look");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        pick("Fine Leather Armour");
        context.waitTicks(6);
        shoot("gear-forge-refused");
        context.runOnClient(m -> Known.wish(Wish.Kind.FORGE, "slot:38", 1));
        context.waitTicks(10);
        require("the smith keeps to the rules", h -> Make.of(h.player().getItemBySlot(EquipmentSlot.CHEST)) == Grade.FINE);
        close();
        deed("award grey_banner");
        context.waitTicks(30);
        shoot("gear-storied");
        Guide.onServer(context, (server, player) -> {
            Vec3 to = glade(player, 5);
            player.teleportTo(server.overworld(), to.x, to.y, to.z, Set.of(), 180, 8, true);
        });
        context.waitTicks(120);
        context.runOnClient(m -> m.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        for (String kind : Gear.KINDS) {
            for (Grade g : new Grade[] {Grade.PLAIN, Grade.SUPERB}) {
                Guide.onServer(context, (server, player) -> {
                    player.setItemSlot(EquipmentSlot.CHEST, Make.set(new ItemStack(DynastyItems.get(kind + "_armour")), g));
                    player.setItemSlot(EquipmentSlot.HEAD, Make.set(new ItemStack(DynastyItems.get(kind + "_helmet")), g));
                    player.setItemSlot(EquipmentSlot.MAINHAND, Make.set(new ItemStack(DynastyItems.get("arming_sword")), g));
                    player.setItemSlot(EquipmentSlot.OFFHAND, Make.set(new ItemStack(DynastyItems.get("round_shield")), g));
                });
                context.waitTicks(20);
                shoot("gear-worn-" + kind + "-" + g.key());
            }
        }
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
        context.waitTicks(20);
        shoot("gear-first-person");
        context.getInput().pressKey(o -> o.keyInventory);
        context.waitTicks(10);
        shoot("gear-inventory");
        close();
    }

    private void parade() {
        Guide.onServer(context, (server, player) -> {
            Hero h = Heroes.of(player);
            // Two of each people: whoever holds the line, and whoever stands behind it.
            Campaign.rules().troops().values().stream().filter(t -> t.tier() == 2)
                    .forEach(t -> h.saga().company().hire(t, t.title(), h.saga().company().people().size(), 0, h.sheet(), 12));
        });
        go(campaignMark("corvane"), 4);
        Guide.onServer(context, (server, player) -> {
            Vec3 to = glade(player, 5);
            player.teleportTo(server.overworld(), to.x, to.y, to.z, Set.of(), 0, 8, true);
        });
        context.waitTicks(260);
        shoot("m5-company-town");
        // They stand behind the player; from a little way ahead they can be seen.
        Guide.onServer(context, (server, player) -> {
            Heroes.of(player).saga().company().order(Company.Order.HOLD);
            player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(120), n -> n.purpose() instanceof Retinue.Comrade).forEach(n ->
                    System.out.printf("[tour] %s stands at %s from the player, %s%n", n.role().id(), n.position().subtract(player.position()), n.getNavigation().isDone() ? "still" : "walking"));
            long below = player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(120), n -> n.purpose() instanceof Retinue.Comrade
                    && n.distanceTo(player) < 12 && Math.abs(n.getY() - player.getY()) < 3).size();
            if (below < 14) {
                throw new AssertionError("Only " + below + " of sixteen found their way down to the player");
            }
            Vec3 mid = player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(14), n -> n.purpose() instanceof Retinue.Comrade).stream()
                    .map(Entity::position).reduce(Vec3.ZERO, Vec3::add);
            long n = player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(14), h -> h.purpose() instanceof Retinue.Comrade).size();
            turn(player, player.position().add(0, 0, 3), mid.scale(1.0 / n).add(0, 1.2, 0));
        });
        context.waitTicks(30);
        shoot("m5-company-ranks");
        Guide.onServer(context, (server, player) -> System.out.printf("[tour] town with a company: %.1f ms a tick, %d people about%n", server.getAverageTickTimeNanos() / 1e6,
                player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(120)).size()));
        context.waitTicks(5);
        context.setScreen(() -> new Book(Book.Page.COMPANY));
        context.waitTicks(8);
        shoot("m5-book-company-full");
        close();
        // Whoever is told to hold stays where they are for good, and so does everybody who joins later.
        Guide.onServer(context, (server, player) -> Heroes.of(player).saga().company().order(Company.Order.FOLLOW));
    }

    /** Speaks to one of the companions and gives answers one after another; {@code a|b} takes whichever is offered. */
    private void meet(String who, String... words) {
        talk(n -> n.role().id().equals(who));
        context.waitTicks(40);
        shoot("m5-talk-" + who);
        for (String w : words) {
            say(w);
        }
        over();
        context.waitTicks(10);
    }

    private void names() {
        meet("evander", "That year with no names", "Who would still have", "I know a man", "Come on");
        meet("magister", "roll of the vault", "Thank you");
        go(campaignMark("chapel"), 2.2);
        look(Keepsake.class, k -> k.topic().equals("roll"));
        shoot("m5-roll");
        use();
        say("Read them aloud");
        context.waitTicks(60);
        shoot("m5-roll-text");
        say("Stop at sixty-one");
        say("[Go]");
        meet("evander", "There was one name", "Sixty-two");
    }

    private void unpaid() {
        meet("brannoc", "About those forty men", "Then let's ask him", "stand on your foot");
        go(campaignMark("captain"), 3);
        meet("captain", "Forty woodsmen", "Where is this Cael", "Then I'll ask him");
        go(campaignMark("cael"), 3);
        talk(n -> n.role().id().equals("commoner") && n.getCustomName() != null && n.getCustomName().getString().equals("Cael"));
        context.waitTicks(40);
        shoot("m5-talk-cael");
        say("Forty men waited");
        say("What do you want to do");
        say("Twenty crowns");
        say("By daylight");
        meet("brannoc", "robbed", "wait for the bear");
    }

    private void blank() {
        meet("esmeray", "Tell me about the missing corner", "Then let's fill it in", "do what I can");
        for (String mark : List.of("keep", "vault", "vane")) {
            go(campaignMark(mark), 6);
            rest(120);
        }
        // Outlaws live by the last of them: a conversation waits until everybody is back in town.
        go(campaignMark("captain"), 3);
        rest(60);
        meet("esmeray", "Give it to the guild", "more than they had");
    }

    /** A sword for hire earns a lord's trust: hired, and errands done until somebody would speak for them. */
    private void service() {
        deed("coin 20000");
        go(campaignMark("captain"), 3);
        lord();
        context.waitTicks(40);
        shoot("m5-lord");
        say("I'd like to earn your good opinion");
        context.waitTicks(40);
        shoot("m5-lord-court");
        say("Fifty crowns");
        say("My lord");
        if (standing(h -> h.sheet().renown() >= 50 ? 1 : 0) == 0) {
            System.out.println("[tour] not yet known well enough to be hired; gets by on 50 more renown");
            deed("renown 50");
        }
        say("pay for swords");
        context.waitTicks(40);
        shoot("m5-hire");
        say("I'll carry them");
        context.waitTicks(20);
        shoot("m5-hired");
        say("I'll begin with the roads");
        context.waitTicks(30);
        shoot("m5-hired-banner");
        for (int i = 0; i < 12 && standing(h -> h.value("merit") >= 20 && h.saga().standing().influence() > 0 ? 1 : 0) == 0; i++) {
            errand(i);
        }
        System.out.printf("[tour] served %d days, merit %d%n", standing(h -> (int) h.saga().standing().served(h.campaign().day())), standing(h -> (int) h.value("merit")));
    }

    /** Swears an oath, receives a village and goes home to it. */
    private void oath() {
        boolean served = standing(h -> h.campaign().sim().state().kingdomOf(h.campaign().settlement(h.campaign().homeland().castle())).value() == h.saga().standing().crown() ? 1 : 0) == 1;
        if (!served) {
            // The castle has fallen to another crown meanwhile, which owes nothing for that service. A good name counts everywhere.
            System.out.println("[tour] the castle has changed hands; gets by on 200 more renown");
            deed("renown 200");
        }
        go(campaignMark("captain"), 3);
        lord();
        say("I would swear fealty");
        context.waitTicks(60);
        shoot("m5-oath");
        say(served ? "I have served" : "everybody here knows");
        context.waitTicks(80);
        shoot("m5-kneel");
        say("[Kneel]");
        for (int i = 0; i < 14; i++) {
            context.waitTicks(8);
            shoot("m5-oath-" + i);
        }
        context.waitTicks(40);
        shoot("m5-risen");
        say("I will.");
        context.waitTicks(40);
        shoot("m5-vassal");
        require("fief", h -> h.value("sworn") == 1 && h.saga().standing().clan() >= 0);
        context.waitTicks(80);
        context.setScreen(() -> new Book(Book.Page.REALM));
        context.waitTicks(8);
        shoot("m5-book-realm");
        over();
        land();
    }

    /** The names of the horses for sale on the open counter; treats for them lie there as well, but do not run out. */
    private List<String> horses() {
        return context.computeOnClient(m -> ((CounterScreen) m.gui.screen()).rows().stream().filter(r -> r.stock() > 0 && r.buy() > 0).map(r -> r.title().show().getString()).toList());
    }

    /** Buys a horse and visits the camp in which the crown it serves gathers its host. */
    private void muster() {
        deed("coin 30000");
        deed("renown 200");
        deed("influence 60");
        go(townsman("innkeeper"), 2);
        context.waitTicks(40);
        talk(n -> n.role().id().equals("innkeeper"));
        say("looking for a horse");
        say("Show me");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(10);
        shoot("m6-stable");
        int stalls = horses().size();
        if (stalls < 3 || stalls > 5) {
            throw new AssertionError(stalls + " horses for sale");
        }
        // The dearest: they are sorted.
        String wanted = horses().getLast();
        pick(wanted);
        shoot("m6-stable-dearest");
        Guide.press(context, "dynasty.counter.do.buy");
        context.waitTicks(20);
        require("the horse one chose is theirs", h -> h.saga().horse().filter(m -> m.name().equals(wanted)).isPresent());
        if (horses().size() != stalls - 1) {
            throw new AssertionError("The horse is still for sale");
        }
        shoot("m6-stable-after");
        close();
        for (int i = 0; i < 14 && ours() < 0; i++) {
            night();
        }
        require("a host is raised", h -> host(h) != null);
        System.out.printf("[tour] a host is raised on day %d%n", standing(h -> (int) h.campaign().day()));
        context.setScreen(() -> new Book(Book.Page.MAP));
        context.waitTicks(60);
        shoot("m6-map");
        close();
        if (ours() == Host.Stage.GATHERING.ordinal()) {
            for (int i = 0; i < 30 && standing(h -> host(h).troops().size()) < 40; i++) {
                hour();
            }
            visit(14);
            shoot("m6-host-camp");
            context.setScreen(() -> new Book(Book.Page.MAP));
            context.waitTicks(30);
            context.runOnClient(m -> {
                for (int i = 0; i < 2; i++) {
                    Atlas.zoom(m.getWindow().getGuiScaledWidth() / 2.0, m.getWindow().getGuiScaledHeight() / 2.0, 1);
                }
            });
            double gui = context.computeOnClient(m -> (double) m.getWindow().getGuiScale());
            context.getInput().setCursorPos(Guide.WIDTH / 2.0 + 13 * gui, Guide.HEIGHT / 2.0 + 12 * gui);
            context.waitTicks(10);
            shoot("m6-map-host");
            close();
            visit(9);
            talk(n -> "dynasty.title.marshal".equals(n.purpose().title()));
            context.waitTicks(40);
            shoot("m6-host-marshal");
            say("What is this about");
            context.waitTicks(40);
            say("It usually is");
            over();
            context.getInput().pressKey(InputConstants.KEY_H);
            context.waitTicks(120);
            shoot("m6-whistle");
        }
    }

    /** Rides with the host that gathered: along the road and into the line. */
    private void war() {
        boolean seen = false;
        for (int i = 0; i < 700 && ours() != Host.Stage.FACING.ordinal(); i++) {
            // A war may end before anybody has met; then there will be another.
            hour();
            if (!seen && marches()) {
                seen = true;
                visit(-26);
                Guide.onServer(context, (server, player) -> Guide.command(server, "gamerule minecraft:advance_time true"));
                for (int k = 0; k < 5; k++) {
                    context.waitTicks(30);
                    shoot("m6-host-road-" + k);
                }
                Guide.onServer(context, (server, player) -> Guide.command(server, "gamerule minecraft:advance_time false"));
            }
        }
        require("two hosts face each other", h -> host(h) != null && host(h).stage() == Host.Stage.FACING);
        field();
    }

    /** Asks for a castle, puts up one smithy with builders and one house by hand, and leaves the rest to a governor. */
    private void rule() {
        List.of("coin 900000", "renown 400", "influence 400", "relation 60").forEach(this::deed);
        // In a saved world the crown may have given one already.
        boolean seated = standing(h -> (int) h.campaign().sim().state().holdings(house(h)).stream().filter(x -> x.type() == SEAT).count()) > 0;
        if (!seated && !ask()) {
            return;
        }
        SettlementId seat = new SettlementId(standing(h -> h.campaign().sim().state().holdings(house(h)).stream()
                .filter(s -> s.type() == SEAT).findFirst().orElseThrow().id().value()));
        Guide.onServer(context, (server, player) -> {
            var site = CampaignManager.campaign().plan(seat).info().site();
            BlockPos g = Footing.ground(player.level(), site.x(), site.z());
            turn(player, Vec3.atBottomCenterOf(g), Vec3.atBottomCenterOf(g).add(0, 1.6, -5));
        });
        context.waitTicks(100);
        talk(n -> "dynasty.role.steward".equals(n.purpose().title()));
        context.waitTicks(50);
        shoot("m7-steward");
        if (offered("start with the books")) {
            say("start with the books");
            say("Show me.");
            books();
        } else {
            over();
            ledger();
        }
        shoot("m7-overview");
        for (String page : List.of("build", "houses", "orders", "governor", "stores")) {
            leaf(page);
            shoot("m7-" + page);
        }
        leaf("orders");
        pick(Component.translatable("dynasty.policy.festivals").getString());
        pick(Component.translatable("dynasty.tax.light").getString());
        context.waitTicks(20);
        shoot("m7-orders-given");
        close();
        Box smithy = raise(seat);
        List<String> wrong = new ArrayList<>();
        part(wrong, () -> forge(smithy));
        // Hands work better in daylight.
        for (int i = 0; i < 24 && standing(h -> (int) (h.player().level().getOverworldClockTime() % 24000)) > 6000; i++) {
            hour();
        }
        part(wrong, () -> entered(seat));
        part(wrong, () -> broken(seat, smithy));
        part(wrong, () -> governed(seat));
        part(wrong, () -> asked(seat));
        if (!wrong.isEmpty()) {
            throw new AssertionError(String.join("; ", wrong));
        }
    }

    /** @return whether the crown has given anything */
    private boolean ask() {
        go(campaignMark("captain"), 3);
        lord();
        say("favour to ask of the crown");
        context.waitTicks(40);
        shoot("m7-ask");
        String none = SEAT == SettlementType.TOWN ? "Is there no town" : "Is there no castle";
        if (offered(none)) {
            // Wars have their own mind: not every crown has one to spare, and then somebody says so.
            say(none);
            context.waitTicks(60);
            shoot("m7-none");
            say("I'll ask again");
            over();
            System.out.println("[tour] nothing to rule: the crown has none to give");
            return false;
        }
        say(SEAT == SettlementType.TOWN ? "A town, with its walls" : "A castle.");
        context.waitTicks(60);
        shoot("m7-seated");
        over();
        return true;
    }

    /** Marries, asks for walls if there are none yet, puts on a crown behind them, makes a law and hears what the lords make of it. */
    private void throne() {
        List.of("coin 900000", "renown 500", "influence 900", "relation 60").forEach(this::deed);
        Guide.onServer(context, (server, player) -> {
            Hero h = Heroes.of(player);
            h.campaign().sim().state().clans().values().forEach(c -> h.saga().standing().regard(c.head().value(), 90));
        });
        go(campaignMark("captain"), 3);
        lord();
        if (offered("marriage between our houses")) {
            say("marriage between our houses");
            context.waitTicks(60);
            shoot("m9-match");
            say("our houses are friends");
            context.waitTicks(60);
            shoot("m9-vows");
            say("[Take the hand]");
            film("m9-wedding");
            over();
            lord();
        } else {
            System.out.println("[tour] nobody to marry at the castle");
            // Then they know who else has somebody.
            say("How stands the realm");
            say("looking for a match");
            context.waitTicks(60);
            shoot("m9-matches");
            say("something else");
            over();
            deed("cue wedding");
            film("m9-wedding");
            lord();
        }
        if (standing(h -> h.saga().standing().isSeated() ? 1 : 0) == 0) {
            say("favour to ask of the crown");
            context.waitTicks(40);
            if (offered(SEAT == SettlementType.TOWN ? "Is there no town" : "Is there no castle")) {
                over();
                System.out.println("[tour] no walls to wear a crown behind: the old one has none to give");
                return;
            }
            say(SEAT == SettlementType.TOWN ? "A town, with its walls" : "A castle.");
            context.waitTicks(40);
        }
        over();
        SettlementId seat = new SettlementId(standing(h -> h.campaign().sim().state().holdings(house(h)).stream().filter(s -> s.type() != SettlementType.VILLAGE).findFirst().orElseThrow().id().value()));
        Guide.onServer(context, (server, player) -> {
            var site = CampaignManager.campaign().plan(seat).info().site();
            BlockPos g = Footing.ground(player.level(), site.x(), site.z());
            turn(player, Vec3.atBottomCenterOf(g), Vec3.atBottomCenterOf(g).add(0, 1.6, -5));
        });
        context.waitTicks(100);
        deed("set met_steward");
        talk(n -> "dynasty.role.steward".equals(n.purpose().title()));
        say("no crown but my own");
        context.waitTicks(80);
        shoot("m9-treason");
        say("let them come");
        context.waitTicks(80);
        shoot("m9-cushion");
        say("[Put on the crown]");
        film("m9-crown");
        shoot("m9-majesty");
        say("To the walls");
        over();
        require("crown", h -> h.value("crowned") == 1);
        context.waitTicks(60);
        shoot("m9-news");
        context.setScreen(() -> new Book(Book.Page.REALM));
        context.waitTicks(8);
        shoot("m9-laws");
        pick(Component.translatable("dynasty.law.free_towns").getString());
        context.waitTicks(20);
        shoot("m9-law-made");
        pick(Component.translatable("dynasty.throne.lords").getString());
        context.waitTicks(4);
        shoot("m9-lords");
        context.setScreen(() -> new Book(Book.Page.CROWNS));
        context.waitTicks(8);
        shoot("m9-crowns");
        over();
        go(campaignMark("captain"), 3);
        lord();
        for (String about : List.of("How do you find my rule?", "better under my crown")) {
            if (offered(about)) {
                say(about);
                context.waitTicks(100);
                shoot("m9-stance");
            }
        }
        over();
    }

    /** Has a mage tower put up behind walls of one's own, holds rituals in it and sees what the land makes of them. */
    private void arcane() {
        List.of("coin 900000", "renown 900", "influence 900").forEach(this::deed);
        Guide.onServer(context, (server, player) -> {
            Hero h = Heroes.of(player);
            if (h.value("crowned") == 0) {
                Answers.enthrone(h);
            }
        });
        context.waitTicks(20);
        SettlementId seat = new SettlementId(standing(h -> h.campaign().sim().state().kingdoms().get(h.campaign().sim().state().clans().get(house(h)).kingdom()).capital().value()));
        Guide.onServer(context, (server, player) -> {
            var site = CampaignManager.campaign().plan(seat).info().site();
            BlockPos g = Footing.ground(player.level(), site.x(), site.z());
            turn(player, Vec3.atBottomCenterOf(g), Vec3.atBottomCenterOf(g).add(0, 1.6, -5));
        });
        context.waitTicks(100);
        context.setScreen(() -> new Book(Book.Page.REALM));
        context.waitTicks(8);
        pick(Component.translatable("dynasty.throne.magic").getString());
        shoot("m9-magic-bare");
        over();
        stock(seat, "mage_tower");
        AtomicReference<Box> plot = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            Campaign c = CampaignManager.campaign();
            Box b = Grounds.room(c, seat, "mage_tower", "town/mage_tower", 0).orElseThrow();
            var own = c.sim().state().clans().get(house(Heroes.of(player)));
            c.sim().apply(new dev.dynasty.strategy.sim.StrategicCommand.FillChest(own.id(), 500_000));
            var sent = c.sim().apply(new dev.dynasty.strategy.sim.HoldingCommand.Raise(seat, "mage_tower", "town/mage_tower", b, 0, 4));
            if (!sent.accepted()) {
                throw new AssertionError("No builders for the tower: " + sent);
            }
            plot.set(b);
        });
        context.waitFor(m -> plot.get() != null, 400);
        Box b = plot.get();
        for (int i = 0; i < 300 && standing(h -> built(h, seat).getLast().stands() ? 1 : 0) == 0; i++) {
            hour();
        }
        require("the tower stands", h -> built(h, seat).getLast().stands());
        context.waitTicks(300);
        while (standing(h -> (int) (h.player().level().getOverworldClockTime() % 24000)) / 1000 != 4) {
            hour();
        }
        afoot();
        go(middle(b, b.y0() + 1), 0);
        talk(n -> n.role().id().equals("magister") && b.has(n.getBlockX(), n.getBlockY(), n.getBlockZ()));
        context.waitTicks(60);
        shoot("m9-magister");
        over();
        context.runOnClient(m -> m.gui.hud.toggle());
        behold(b, 40, 0);
        shoot("m9-tower");
        Guide.onServer(context, (server, player) -> {
            Campaign c = CampaignManager.campaign();
            c.sim().apply(new dev.dynasty.strategy.sim.StrategicCommand.ShiftAether(house(Heroes.of(player)), 100));
        });
        deed("influence 300");
        context.waitTicks(40);
        context.setScreen(() -> new Book(Book.Page.REALM));
        context.waitTicks(8);
        pick(Component.translatable("dynasty.throne.magic").getString());
        shoot("m9-magic");
        pick(Component.translatable("dynasty.rite.ward").getString());
        context.waitTicks(20);
        shoot("m9-magic-begun");
        over();
        film("m9-invoke");
        behold(b, 48, 12);
        shoot("m9-beacon-day");
        while (standing(h -> (int) (h.player().level().getOverworldClockTime() % 24000)) / 1000 != 16) {
            hour();
        }
        context.waitTicks(60);
        for (int i = 0; i < 4; i++) {
            context.waitTicks(13);
            shoot("m9-beacon-night-" + i);
        }
        behold(b, 90, 14);
        context.waitTicks(40);
        shoot("m9-beacon-far");
        for (int i = 0; i < 48 && standing(h -> h.campaign().sim().state().rituals().stream().anyMatch(r -> r.works(h.campaign().day())) ? 1 : 0) == 0; i++) {
            hour();
        }
        context.waitTicks(20);
        context.runOnClient(m -> m.gui.hud.toggle());
        shoot("m9-ward-held");
        context.setScreen(() -> new Book(Book.Page.MAP));
        context.waitTicks(100);
        pick(Component.translatable("dynasty.map.ley").getString());
        context.waitTicks(4);
        shoot("m9-ley");
        over();
    }

    /** A moment that is over soon, as whoever lives through it sees it. */
    private void film(String name) {
        for (int i = 0; i < 18; i++) {
            context.waitTicks(8);
            shoot(name + "-" + (i < 10 ? "0" : "") + i);
        }
        context.waitTicks(40);
    }

    /** One of several things that can go wrong without spoiling the others. */
    private void part(List<String> wrong, Runnable play) {
        try {
            play.run();
        } catch (AssertionError e) {
            wrong.add(e.getMessage());
            shoot("m7-trouble-" + wrong.size());
            context.runOnClient(m -> m.gui.setScreen(null));
            context.waitTicks(10);
        }
    }

    private static dev.dynasty.strategy.id.ClanId house(Hero h) {
        return new dev.dynasty.strategy.id.ClanId(h.saga().standing().clan());
    }

    private static List<Building> built(Hero h, SettlementId at) {
        Estate e = h.campaign().sim().state().estates().get(at);
        return e == null ? List.of() : e.buildings();
    }

    /** Waits for the books of a holding. */
    private void books() {
        context.waitFor(m -> m.gui.screen() instanceof HoldingScreen, 100);
        context.waitTicks(10);
    }

    private void leaf(String page) {
        pick(Component.translatable("dynasty.holding.page." + page).getString());
        context.waitTicks(4);
    }

    /** Somewhere in the air from which most of a building can be seen, from its door to its roof. */
    private void behold(Box b, double away, double lift) {
        AtomicReference<Boolean> done = new AtomicReference<>();
        Vec3 at = middle(b, (b.y0() + b.y1()) / 2);
        Vec3 aim = at.add(0, lift, 0);
        double wall = (b.x1() - b.x0() + 1) / 2.0 + 1;
        Guide.onServer(context, (server, player) -> {
            Vec3 best = null;
            int most = 0;
            for (int up = -4; up < 14; up += 6) {
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12;
                    Vec3 out = new Vec3(Math.sin(a), 0, Math.cos(a));
                    Vec3 eye = at.add(out.scale(away)).add(0, up, 0);
                    if (!player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(eye.subtract(0, 1.62, 0)).inflate(0.5))) {
                        continue;
                    }
                    int seen = 0;
                    for (int y = b.y0() + 2; y <= b.y1(); y += 3) {
                        Vec3 face = new Vec3(at.x, y, at.z).add(out.scale(wall));
                        seen += player.level().clip(new ClipContext(eye, face, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS ? 1 : 0;
                    }
                    if (seen > most) {
                        most = seen;
                        best = eye;
                    }
                }
            }
            if (best != null) {
                player.getAbilities().flying = player.getAbilities().mayfly = true;
                player.onUpdateAbilities();
                turn(player, best.subtract(0, 1.62, 0), aim);
            }
            done.set(best != null);
        });
        context.waitFor(m -> done.get() != null, 100);
        if (!done.get()) {
            throw new AssertionError("Nobody can see " + b);
        }
        context.waitTicks(60);
    }

    /** Somewhere with a clear view of a place on the ground. */
    private void overlook(Vec3 at, double away) {
        AtomicReference<Boolean> done = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            for (int up = 2; up < 14; up += 3) {
                for (int i = 0; i < 24; i++) {
                    double a = i * Math.PI / 12;
                    Vec3 eye = at.add(Math.sin(a) * away, up + 1.62, Math.cos(a) * away);
                    var box = player.getDimensions(player.getPose()).makeBoundingBox(eye.subtract(0, 1.62, 0));
                    if (player.level().noCollision(player, box.inflate(0.5)) && player.level().clip(new ClipContext(eye, at.add(0, 0.2, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
                        player.getAbilities().flying = player.getAbilities().mayfly = true;
                        player.onUpdateAbilities();
                        turn(player, eye.subtract(0, 1.62, 0), at);
                        done.set(true);
                        return;
                    }
                }
            }
            done.set(false);
        });
        context.waitFor(m -> done.get() != null, 100);
        if (!done.get()) {
            throw new AssertionError("Nothing overlooks " + at);
        }
        context.waitTicks(40);
    }

    private void afoot() {
        Guide.onServer(context, (server, player) -> {
            player.getAbilities().flying = player.getAbilities().mayfly = false;
            player.onUpdateAbilities();
        });
        context.waitTicks(20);
    }

    private static Vec3 middle(Box b, int y) {
        return new Vec3((b.x0() + b.x1() + 1) / 2.0, y, (b.z0() + b.z1() + 1) / 2.0);
    }

    private void ledger() {
        context.getInput().pressKey(InputConstants.KEY_K);
        books();
    }

    /** Lays in what a building takes: after a war there may be nothing left, neither here nor at the market. */
    private void stock(SettlementId seat, String building) {
        Guide.onServer(context, (server, player) -> {
            var sim = campaign().sim();
            sim.stewardship().rules().buildings().get(building).goods().forEach((good, units) ->
                    sim.apply(new dev.dynasty.strategy.sim.HoldingCommand.Store(seat, DynastyId.parse("dynasty:" + good), units * 2)));
        });
        context.waitTicks(10);
    }

    /** Has builders put up a smithy, and looks in while they work. */
    private Box raise(SettlementId seat) {
        AtomicReference<Box> plot = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> plot.set(Grounds.room(CampaignManager.campaign(), seat, "smithy", SEAT == SettlementType.TOWN ? "town/smithy" : "village/smithy", 0).orElse(null)));
        context.waitFor(m -> plot.get() != null, 400);
        Box b = plot.get();
        AtomicReference<Integer> floor = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> floor.set(Footing.ground(player.level(), (int) middle(b, 0).x, (int) middle(b, 0).z).getY()));
        context.waitFor(m -> floor.get() != null, 100);
        stock(seat, "smithy");
        // The blueprint has its front towards whoever looks north.
        Guide.onServer(context, (server, player) -> turn(player, player.position(), player.position().add(0, 1.6, -5)));
        context.waitTicks(10);
        ledger();
        leaf("build");
        pick(Component.translatable("dynasty.building.smithy").getString());
        context.waitTicks(6);
        shoot("m7-build-smithy");
        Guide.press(context, "dynasty.holding.choose");
        context.waitTicks(4);
        Vec3 aim = new Vec3(b.x0() + (b.x1() - b.x0() + 1) / 2 + 0.5, floor.get(), b.z0() + (b.z1() - b.z0() + 1) / 2 + 0.5);
        overlook(aim, 17);
        context.waitTicks(60);
        shoot("m7-ghost");
        Vec3 off = aim.add(9, 0, 5);
        Guide.onServer(context, (server, player) -> turn(player, player.position(), off));
        context.waitTicks(60);
        shoot("m7-ghost-other");
        Guide.onServer(context, (server, player) -> turn(player, player.position(), aim));
        context.waitTicks(60);
        context.getInput().pressKey(o -> o.keyUse);
        context.waitTicks(30);
        shoot("m7-begun");
        require("builders have been sent", h -> built(h, seat).size() == 1);
        for (int i = 0; i < 120 && standing(h -> built(h, seat).getFirst().stands() ? 1 : 0) == 0; i++) {
            hour();
            if (i % 9 == 8) {
                context.waitTicks(100);
                shoot("m7-crew-" + i / 9);
            }
        }
        context.waitTicks(200);
        shoot("m7-finished");
        for (int i = 0; i < 24 && standing(h -> (int) (h.player().level().getOverworldClockTime() % 24000)) > 6000; i++) {
            hour();
        }
        context.waitTicks(60);
        shoot("m7-finished-day");
        require("the smithy stands", h -> built(h, seat).getFirst().stands());
        afoot();
        return b;
    }

    /** The anvil of one's own smithy. */
    private void forge(Box b) {
        AtomicReference<BlockPos> anvil = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            BlockPos a = BlockPos.betweenClosedStream(b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1()).filter(p -> player.level().getBlockState(p).is(net.minecraft.tags.BlockTags.ANVIL)).map(BlockPos::immutable).findFirst().orElseThrow();
            Vec3 to = Vec3.atCenterOf(a);
            for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                Vec3 from = Vec3.atBottomCenterOf(a.relative(side, 2));
                if (player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(from).deflate(0.05))) {
                    turn(player, from, to);
                    break;
                }
            }
            anvil.set(a);
        });
        context.waitFor(m -> anvil.get() != null, 100);
        context.waitTicks(40);
        shoot("m7-smithy-inside");
        use();
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(10);
        shoot("m7-forge-own");
        close();
    }

    /** Puts up a shed with a trough by hand, and enters it as a well. */
    private void entered(SettlementId seat) {
        AtomicReference<Box> at = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            Box p = Grounds.room(CampaignManager.campaign(), seat, "stable", "castle/stable", 0).orElseThrow();
            int y = Footing.ground(player.level(), p.x0() + 3, p.z0() + 3).getY() - 1;
            Box b = new Box(p.x0(), y, p.z0(), p.x0() + 6, y + 4, p.z0() + 5);
            Grounds.hut(player.level(), b);
            // Water under a roof, open to one side.
            for (int x = b.x0() + 1; x < b.x1(); x++) {
                for (int h = y + 1; h < y + 4; h++) {
                    player.level().setBlockAndUpdate(new BlockPos(x, h, b.z1()), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
                player.level().setBlockAndUpdate(new BlockPos(x, y + 1, b.z0() + 2), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
            }
            at.set(b);
        });
        context.waitFor(m -> at.get() != null, 200);
        Box b = at.get();
        ledger();
        leaf("build");
        pick(Component.translatable("dynasty.building.well").getString());
        Guide.press(context, "dynasty.holding.enter");
        context.waitTicks(4);
        int before = standing(h -> built(h, seat).size());
        for (Vec3 corner : List.of(new Vec3(b.x0() + 0.5, b.y1() + 1, b.z0() + 0.5), new Vec3(b.x1() + 0.5, b.y1() + 1, b.z1() + 0.5))) {
            Vec3 high = middle(b, b.y1() + 7);
            Guide.onServer(context, (server, player) -> {
                player.getAbilities().flying = player.getAbilities().mayfly = true;
                player.onUpdateAbilities();
                turn(player, high, corner);
            });
            context.waitTicks(20);
            shoot("m7-mark-" + (corner.x > high.x ? "second" : "corner"));
            context.getInput().pressKey(o -> o.keyUse);
            context.waitTicks(10);
        }
        context.waitTicks(20);
        shoot("m7-entered");
        require("the well has been entered", h -> built(h, seat).size() == before + 1);
        ledger();
        leaf("houses");
        shoot("m7-houses-two");
        close();
        afoot();
    }

    private void broken(SettlementId seat, Box smithy) {
        Guide.onServer(context, (server, player) -> {
            // The smithy of a town has two.
            BlockPos.betweenClosedStream(smithy.x0(), smithy.y0(), smithy.z0(), smithy.x1(), smithy.y1(), smithy.z1())
                    .filter(p -> player.level().getBlockState(p).is(net.minecraft.tags.BlockTags.ANVIL)).map(BlockPos::immutable).toList()
                    .forEach(p -> player.level().destroyBlock(p, false));
        });
        context.waitTicks(300);
        shoot("m7-broken");
        require("without its anvil the smithy no longer counts", h -> built(h, seat).getFirst().state() == Building.State.BROKEN);
        ledger();
        leaf("houses");
        pick(Component.translatable("dynasty.building.smithy").getString());
        shoot("m7-houses-broken");
        close();
    }

    private void governed(SettlementId seat) {
        ledger();
        leaf("governor");
        pick("Isolde");
        context.waitTicks(4);
        Guide.press(context, "dynasty.holding.appoint");
        context.waitTicks(30);
        shoot("m7-appointed");
        close();
        require("somebody governs", h -> h.campaign().sim().state().estates().get(seat).governor().isPresent());
    }

    /** Waits until the place wants something. */
    private void asked(SettlementId seat) {
        for (int i = 0; i < 40 && standing(h -> h.campaign().sim().state().estates().get(seat).matter().isPresent() ? 1 : 0) == 0; i++) {
            night();
        }
        context.waitTicks(40);
        shoot("m7-matter-told");
        ledger();
        shoot("m7-matter");
        context.runOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).stream().filter(a -> a.active && a.getWidth() > 200).findFirst().orElseThrow().onPress(null));
        context.waitTicks(30);
        leaf("state");
        shoot("m7-matter-settled");
        close();
        shoot("m7-end");
    }

    /** Takes command of the line and fights until one side runs. */
    private void field() {
        Guide.onServer(context, (server, player) -> {
            Battle b = battle(Heroes.of(player));
            int side = b.attacker() == host(Heroes.of(player)).id() ? -1 : 1;
            BlockPos g = Footing.ground(player.level(), (int) (b.x() + side * b.faceX() * 52), (int) (b.z() + side * b.faceZ() * 52));
            turn(player, Vec3.atBottomCenterOf(g), new Vec3(b.x(), g.getY() + 1, b.z()));
        });
        context.waitTicks(160);
        shoot("m6-lines");
        talk(n -> "dynasty.title.marshal".equals(n.purpose().title()) && n.purpose().lord() != null && n.service() != null && n.service().battle().side(n.level().getServer().getPlayerList().getPlayers().getFirst()) == n.service().side());
        context.waitTicks(40);
        shoot("m6-marshal");
        if (offered("I'm here to fight")) {
            say("I'm here to fight");
        }
        say("How are your people");
        context.waitTicks(30);
        shoot("m6-spirits");
        say("Let me say something");
        context.waitTicks(30);
        shoot("m6-speech");
        say("Give me some of yours");
        context.waitTicks(20);
        shoot("m6-wings");
        say("All of it");
        say("Why wait");
        say("Go!");
        // Beside the line, with an eye on everybody.
        Guide.onServer(context, (server, player) -> {
            Battle b = battle(Heroes.of(player));
            int side = b.attacker() == host(Heroes.of(player)).id() ? -1 : 1;
            BlockPos g = Footing.ground(player.level(), (int) (b.x() + side * b.faceX() * 46 - b.faceZ() * 24), (int) (b.z() + side * b.faceZ() * 46 + b.faceX() * 24));
            turn(player, Vec3.atBottomCenterOf(g), new Vec3(b.x() + side * b.faceX() * 24, g.getY() + 1, b.z() + side * b.faceZ() * 24));
        });
        context.waitTicks(20);
        shoot("m6-command");
        // The game overlooks the first move of the mouse after a page was closed.
        context.getInput().moveCursor(1, 0);
        context.waitTicks(2);
        context.getInput().holdKey(InputConstants.KEY_G);
        context.waitTicks(9);
        context.getInput().moveCursor(60, -44);
        context.waitTicks(4);
        shoot("m6-orders");
        context.getInput().moveCursor(-60, -30);
        context.waitTicks(3);
        context.getInput().releaseKey(InputConstants.KEY_G);
        for (int i = 0; i < 150 && context.computeOnClient(m -> !Known.battle().stage().equals("over") && !Known.battle().stage().isEmpty()); i++) {
            heal();
            boolean behind = i % 2 == 1;
            Guide.onServer(context, (server, player) -> {
                Vec3 heart = BattleTour.heart(server, player);
                double a = Math.toRadians(70 + 25 * (System.nanoTime() / 1_000_000_000L % 14));
                Vec3 at = heart.add(Math.sin(a) * 7, 0, Math.cos(a) * 7);
                turn(player, Vec3.atBottomCenterOf(Footing.ground(player.level(), (int) at.x, (int) at.z)), heart.add(0, 1, 0));
            });
            context.runOnClient(m -> m.options.setCameraType(behind ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
            context.waitTicks(16);
            if (i % 3 == 0) {
                shoot("m6-battle-" + (i < 30 ? "0" : "") + i / 3);
            }
            context.waitTicks(24);
        }
        context.runOnClient(m -> m.options.setCameraType(CameraType.FIRST_PERSON));
        System.out.printf("[tour] the battle is over: %s%n", (Object) context.computeOnClient(m -> Known.battle().toString()));
        for (int i = 0; i < 9; i++) {
            context.waitTicks(60);
            shoot("m6-aftermath-" + i);
        }
        Guide.onServer(context, (server, player) -> {
            if (!player.isAlive()) {
                throw new AssertionError("Fell after the battle, by " + player.getLastDamageSource());
            }
        });
        context.waitTicks(4);
    }

    /** A battle staged on the spot, by somebody who has never been in one: every lesson, and every order they are taught. */
    private void drill() {
        go(campaignMark("chapel").add(0, 0, Integer.getInteger("tour.away", 90)), 0);
        context.waitTicks(60);
        Guide.onServer(context, (server, player) -> {
            player.setXRot(0);
            Guide.command(server, "execute as @a at @s run dynasty battle " + Integer.getInteger("tour.size", 50) + " ostrane vaelmark");
        });
        context.waitFor(m -> Known.battle().stage().equals("forming"), 200);
        context.waitTicks(80);
        shoot("m6-drill-bar");
        context.waitTicks(190);
        shoot("m6-drill-wheel");
        // The game overlooks the first move of the mouse after a page was closed.
        context.getInput().moveCursor(1, 0);
        order(0, 67, -22, null);
        context.waitTicks(80);
        shoot("m6-drill-ground");
        tilt(9);
        order(0, -41, -57, null);
        context.waitTicks(4);
        shoot("m6-drill-mark");
        context.waitTicks(80);
        shoot("m6-drill-whom");
        order(1, 67, 22, "m6-drill-some");
        context.waitTicks(90);
        shoot("m6-drill-arms");
        context.waitTicks(210);
        tilt(0);
        order(0, 0, 70, "m6-drill-horn");
        context.waitFor(m -> Known.battle().stage().equals("fighting"), 100);
        context.waitTicks(80);
        shoot("m6-drill-send");
        order(-1, 0, -70, null);
        // Whoever holds the camera stands still among enemies.
        Guide.onServer(context, (server, player) -> player.getAbilities().invulnerable = true);
        for (int i = 0; i < 40 && context.computeOnClient(m -> Known.battle().stage().equals("fighting")); i++) {
            heal();
            Guide.onServer(context, (server, player) -> {
                Vec3 heart = BattleTour.heart(server, player);
                double a = Math.toRadians(70 + 25 * (server.getTickCount() / 20 % 14));
                Vec3 at = heart.add(Math.sin(a) * 11, 0, Math.cos(a) * 11);
                turn(player, Vec3.atBottomCenterOf(Footing.ground(player.level(), (int) at.x, (int) at.z)), heart.add(0, 1, 0));
            });
            context.waitTicks(20);
            shoot("m6-drill-fight-" + (char) ('a' + i / 26) + (char) ('a' + i % 26));
            context.waitTicks(80);
        }
        context.waitTicks(130);
        shoot("m6-drill-end");
        // Whoever has won gathers in the middle of the field, from wherever the fight has taken them.
        context.waitTicks(400);
        Guide.onServer(context, (server, player) -> {
            FieldBattle b = Battles.all().getLast();
            int side = b.field().winner();
            System.out.printf("[tour] the battle is %s, and side %d has won; %d and %d fell%n", b.stage(), side, b.fallen(0), b.fallen(1));
            b.bodies().forEach((s, npc) -> {
                if (s.up() && s.side() == side && s.group() != null) {
                    double left = Math.hypot(s.group().placeX(s) - s.x(), s.group().placeZ(s) - s.z());
                    if (left > 5) {
                        System.out.printf("[tour] a %s of %s is %.0f blocks from their place at %s%n", npc.role().id(), s.group().name(), left, npc.blockPosition().toShortString());
                    }
                }
            });
            Vec3 at = new Vec3(b.field().middleX(), 0, b.field().middleZ());
            BlockPos g = Footing.ground(player.level(), (int) at.x + 14, (int) at.z + 14);
            turn(player, Vec3.atBottomCenterOf(g), new Vec3(at.x, g.getY() + 1, at.z));
        });
        context.waitTicks(40);
        shoot("m6-drill-after");
    }

    private void tilt(float down) {
        Guide.onServer(context, (server, player) -> player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), player.getYRot(), down, true));
        context.waitTicks(10);
    }

    /**
     * Gives an order as a player does: holds the key, turns the wheel to whoever is meant, points and lets go.
     *
     * @param turn groups to go on in the list
     */
    private void order(int turn, double x, double y, String picture) {
        context.getInput().holdKey(InputConstants.KEY_G);
        context.waitTicks(8);
        if (turn != 0) {
            context.getInput().scroll(-turn);
            context.waitTicks(2);
        }
        context.getInput().moveCursor(x, y);
        context.waitTicks(6);
        if (picture != null) {
            shoot(picture);
        }
        context.getInput().releaseKey(InputConstants.KEY_G);
        context.waitTicks(4);
    }

    private int told = -1;

    private void hour() {
        Guide.onServer(context, (server, player) -> Guide.command(server, "time add 1000"));
        context.waitTicks(4);
        int now = ours();
        if (now != told) {
            told = now;
            System.out.printf("[tour] day %d: the host is %s%n", standing(h -> (int) h.campaign().day()), now < 0 ? "gone" : Host.Stage.values()[now]);
        }
    }

    /** What the host of one's own crown does; -1 if there is none. */
    private int ours() {
        return standing(h -> host(h) == null ? -1 : host(h).stage().ordinal());
    }

    private boolean marches() {
        return ours() == Host.Stage.MARCHING.ordinal() && standing(h -> h.campaign().isNight() ? 0 : 1) == 1;
    }

    private static Host host(Hero h) {
        return h.campaign().sim().state().hosts().values().stream().filter(o -> o.crown().value() == h.saga().standing().crown()).findFirst().orElse(null);
    }

    private static Battle battle(Hero h) {
        return h.campaign().sim().state().battles().values().stream().filter(b -> b.attacker() == host(h).id() || b.defender() == host(h).id()).findFirst().orElseThrow();
    }

    /** Goes to the host, some blocks before it, and looks at whoever leads it. */
    private void visit(double before) {
        Guide.onServer(context, (server, player) -> {
            double[] at = Hosts.where(campaign(), host(Heroes.of(player)));
            boolean beside = before < 0;
            double x = at[0] + (beside ? at[2] * 14 + at[3] * 9 : at[2] * before);
            double z = at[1] + (beside ? at[3] * 14 - at[2] * 9 : at[3] * before);
            BlockPos g = Footing.ground(player.level(), (int) x, (int) z);
            turn(player, Vec3.atBottomCenterOf(g), new Vec3(at[0], g.getY() + 1, at[1]));
        });
        context.waitTicks(110);
    }

    /** Rides to the village just received and settles its taxes. */
    private void land() {
        for (int i = 0; i < 8; i++) {
            night();
        }
        AtomicReference<Boolean> held = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            Campaign c = CampaignManager.campaign();
            var house = new dev.dynasty.strategy.id.ClanId(Heroes.of(player).saga().standing().clan());
            var land = c.sim().state().holdings(house);
            held.set(!land.isEmpty());
            if (held.get()) {
                Vec3 at = Footing.on(player.level(), Townsfolk.paymaster(c, land.getFirst().id()).at());
                player.teleportTo(server.overworld(), at.x, at.y, at.z, Set.of(), 180, 5, true);
                System.out.printf("[tour] holds %s, chest %d pence%n", land.getFirst().name(), c.sim().state().clans().get(house).treasury());
            }
        });
        context.waitFor(m -> held.get() != null, 100);
        if (!held.get()) {
            throw new AssertionError("A vassal without land");
        }
        context.waitTicks(100);
        talk(n -> n.role().id().equals("reeve"));
        context.waitTicks(50);
        shoot("m5-fief");
        if (offered("go over the books")) {
            say("go over the books");
        }
        say("Let's talk about the taxes|About the village");
        context.waitTicks(30);
        shoot("m5-fief-taxes");
        over();
    }

    /** Does what the lord of the castle asks for and comes back for the pay. */
    private void errand(int round) {
        go(campaignMark("captain"), 3);
        lord();
        String id = "";
        if (offered("Is there anything you need done")) {
            say("Is there anything you need done");
            context.waitTicks(30);
            if (round == 0) {
                shoot("m5-errand");
            }
            if (offered("I'll see to it")) {
                say("I'll see to it");
                id = "taken";
            }
        }
        over();
        if (!id.isEmpty()) {
            AtomicReference<Contract> work = new AtomicReference<>();
            Guide.onServer(context, (server, player) -> work.set(Heroes.of(player).saga().contracts().stream().filter(w -> w.patron() >= 0).findFirst().orElseThrow()));
            context.waitFor(m -> work.get() != null, 100);
            Contract w = work.get();
            if (w.kind() == Contract.Kind.DELIVER) {
                Guide.onServer(context, (server, player) -> Heroes.of(player).saga().load(DynastyId.parse(w.good()).path(), w.units()));
            } else {
                hunt(w);
            }
            go(campaignMark("captain"), 3);
            lord();
            context.waitTicks(40);
            if (round == 0) {
                shoot("m5-errand-done");
            }
            over();
            System.out.printf("[tour] errand %s: %s, renown %d%n", w.id(), w.kind(), w.renown());
        }
        for (int i = 0; i < 5; i++) {
            night();
        }
    }

    /** Clears out a hideout until the work is done. */
    private void hunt(Contract w) {
        Guide.onServer(context, (server, player) -> {
            var p = campaign().sim().map().pointsOfInterest().get(w.to());
            Vec3 at = Vec3.atBottomCenterOf(Footing.guess(p.x(), p.z()));
            player.teleportTo(server.overworld(), at.x, at.y + 0.1, at.z + 9, Set.of(), 180, 5, true);
        });
        context.waitTicks(100);
        clear();
        for (int i = 0; i < 40; i++) {
            // Those who never saw the player come have to be looked for.
            Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.isAlive() && n.isEnemy(player))
                    .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), 200)));
            context.waitTicks(10);
            if (standing(h -> h.saga().contracts().stream().filter(c -> c.id().equals(w.id())).allMatch(Contract::isReady) ? 1 : 0) == 1) {
                return;
            }
        }
        AtomicReference<String> about = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            var p = campaign().sim().map().pointsOfInterest().get(w.to());
            about.set("band " + campaign().sim().state().outlaws().get(w.to()) + " at " + p.x() + " " + p.z() + ", player at " + player.position() + ", tick " + server.getTickCount() + ", people "
                    + player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(160), n -> n.isEnemy(player)).stream()
                            .map(n -> n.role().id() + " " + n.position() + (n.isAlive() ? "" : " dead")).toList());
        });
        context.waitFor(m -> about.get() != null, 200);
        throw new AssertionError("The outlaws of " + w.id() + " are not to be found: " + about.get());
    }

    /** Speaks to the lord of the castle, not to one who rides by; if they are on the road themselves, they are waited for. */
    private void lord() {
        for (int i = 0; i < 20; i++) {
            AtomicReference<String> home = new AtomicReference<>();
            Guide.onServer(context, (server, player) -> {
                Campaign c = CampaignManager.campaign();
                var holder = c.sim().state().lords().get(c.sim().state().clans().get(c.settlement(c.homeland().castle()).owner()).head());
                var party = c.sim().state().parties().get(holder.id());
                boolean here = (party == null || !party.marching()) && !player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(130),
                        n -> isLord(n, Townsfolk.styled(c, holder))).isEmpty();
                home.set(here ? Townsfolk.styled(c, holder) : "");
            });
            context.waitFor(m -> home.get() != null, 100);
            if (!home.get().isEmpty()) {
                talk(n -> isLord(n, home.get()));
                return;
            }
            night();
            context.waitTicks(60);
        }
        throw new AssertionError("The lord never comes home");
    }

    private static boolean isLord(HumanoidNpc n, String name) {
        return n.role().id().equals("lord") && n.getCustomName() != null && n.getCustomName().getString().equals(name);
    }

    /** Sleeps until morning, and then some, so that the day's business is done. */
    private void night() {
        deed("rest");
        Guide.onServer(context, (server, player) -> Guide.command(server, "time add 3300"));
        context.waitTicks(50);
    }

    /** Whether an answer can be given, once the other has finished speaking. */
    private boolean offered(String words) {
        for (int i = 0; i < 12; i++) {
            if (context.computeOnClient(m -> m.gui.screen() instanceof TalkScreen
                    && Guide.widgets(m.gui.screen(), Area.class).stream().anyMatch(a -> a.getMessage().getString().contains(words)))) {
                return true;
            }
            context.getInput().pressKey(InputConstants.KEY_SPACE);
            context.waitTicks(4);
        }
        return false;
    }

    private int standing(java.util.function.ToIntFunction<Hero> what) {
        AtomicReference<Integer> out = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> out.set(what.applyAsInt(Heroes.of(player))));
        context.waitFor(m -> out.get() != null, 100);
        return out.get();
    }

    private void require(String what, Predicate<Hero> test) {
        if (standing(h -> test.test(h) ? 1 : 0) == 0) {
            throw new AssertionError("Not so: " + what);
        }
    }

    /** Leaves whatever is open; a conversation that ran its course has closed by itself. */
    private void over() {
        context.waitTicks(6);
        if (context.computeOnClient(m -> m.gui.screen() != null)) {
            close();
        }
    }

    /** Asks people in the street how life is, again and again, and never hears the same thing twice. */
    private void neighbours() {
        go(campaignMark("corvane"), 4);
        context.waitTicks(40);
        List<String> heard = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            talk(n -> n.role().id().equals("commoner") && n.getCustomName() != null);
            say("How's life");
            context.waitTicks(30);
            if (i < 3) {
                shoot("neighbours-" + i);
            }
            heard.add(context.computeOnClient(m -> m.gui.screen() instanceof TalkScreen t ? t.words() : "nothing"));
            close();
            context.waitTicks(10);
        }
        heard.forEach(h -> System.out.println("[tour] heard: " + h));
        Guide.onServer(context, (server, player) -> System.out.println("[tour] people: " + player.level().getEntitiesOfClass(HumanoidNpc.class,
                player.getBoundingBox().inflate(130)).stream().map(n -> n.getName().getString()).toList()));
        if (Set.copyOf(heard).size() < heard.size()) {
            throw new AssertionError("The same thing twice: " + heard);
        }
    }

    /** Buys a pie and a loaf at the inn, eats, is refused seconds, heals faster, comes back to a saved world still fed, and is hungry again in the end. */
    private void meal() {
        deed("coin 3000");
        go(townsman("innkeeper"), 2);
        context.waitTicks(40);
        talk(n -> n.role().id().equals("innkeeper"));
        say("Something to eat");
        say("Let me see");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        for (String food : List.of("item.minecraft.bread", "item.dynasty.game_pie")) {
            pick(Component.translatable(food).getString());
            context.waitTicks(6);
            shoot("inn-" + food.substring(food.lastIndexOf('.') + 1));
            Guide.press(context, "dynasty.counter.do.buy");
            context.waitTicks(10);
        }
        close();
        // Alone, or a healer in the company would do what is measured here.
        List<String> friends = new CopyOnWriteArrayList<>();
        Guide.onServer(context, (server, player) -> {
            var company = Heroes.of(player).saga().company();
            company.people().stream().filter(f -> f.isCompanion()).forEach(f -> friends.add(f.kind()));
            List.copyOf(company.people()).forEach(f -> company.leave(f.id()));
            player.setHealth(player.getMaxHealth());
        });
        go(campaignMark("chapel").add(0, 0, 60), 0);
        int plain = standing(h -> Math.round(h.player().getMaxHealth() * 5));
        double slow = healed();
        take("minecraft:bread");
        eat();
        require("bread is a meal", h -> h.mending() == 1.5 && Math.round(h.player().getMaxHealth() * 5) == plain);
        shoot("fed-bread");
        take("dynasty:game_pie");
        eat();
        require("a pie does more", h -> h.mending() == 2 && Math.round(h.player().getMaxHealth() * 5) == plain + 15 && held(h, "dynasty:game_pie") == 0);
        context.waitFor(m -> Math.round(OwnFight.fighter().most()) == 110, 60);
        context.waitFor(m -> OwnFight.fighter().stamina() > 109, 200);
        shoot("fed-pie");
        double fast = healed();
        if (Math.abs(fast / slow - 2) > 0.25) {
            throw new AssertionError("Healed " + slow + " hungry and " + fast + " after a pie");
        }
        int loaves = standing(h -> held(h, "minecraft:bread"));
        take("minecraft:bread");
        eat();
        shoot("fed-full");
        require("nobody spoils a pie with bread", h -> held(h, "minecraft:bread") == loaves && h.mending() == 2);
        Guide.onServer(context, (server, player) -> player.setHealth(player.getMaxHealth()));
        context.waitTicks(4);
        resume();
        require("a full stomach is saved", h -> Math.round(h.player().getMaxHealth() * 5) == plain + 15 && h.player().getHealth() == h.player().getMaxHealth() && h.mending() == 2);
        Guide.onServer(context, (server, player) -> {
            Saga s = Heroes.of(player).saga();
            var pie = Campaign.rules().meals().get("pie");
            s.eat(pie, player.level().getGameTime() - pie.ticks() + 60);
            Heroes.of(player).sync();
        });
        context.waitTicks(20);
        shoot("fed-last");
        context.waitTicks(60);
        require("every meal is used up", h -> h.mending() == 1 && Math.round(h.player().getMaxHealth() * 5) == plain && h.player().getHealth() <= h.player().getMaxHealth());
        context.waitFor(m -> Math.round(OwnFight.fighter().most()) == 100, 60);
        // The chapters after this one count on them again.
        friends.forEach(f -> deed("join " + f));
    }

    // ---- thieves

    /** Barrels hold something. Whoever is seen taking it meets the watch, a cell and the way out of it; outlaws only draw. */
    private void theft() {
        go(campaignMark("maud"), 3);
        context.waitTicks(200);
        // Unseen: nobody has anything to say about it.
        rummage(false, true);
        shoot("theft-prompt");
        use();
        context.waitTicks(10);
        shoot("theft-barrel");
        require("the barrel holds something", h -> h.player().containerMenu.getSlot(0).container.getContainerSize() == 27 && !h.player().containerMenu.getSlot(0).container.isEmpty());
        grab();
        close();
        require("nobody saw it", h -> owed(h) == 0);
        context.getInput().releaseKey(o -> o.keyShift);
        // Seen.
        caught();
        context.waitTicks(4);
        shoot("theft-seen");
        require("the place wants its fine", h -> owed(h) > 0);
        arrested();
        context.waitTicks(60);
        shoot("theft-arrest");
        int swords = standing(WandererTour::arms);
        say("I'll come quietly");
        context.waitTicks(26);
        shoot("theft-curtain");
        context.waitTicks(130);
        shoot("theft-cell");
        require("there is a cell, and no sword in it", h -> h.saga().rap().isLocked() && swords > 0 && arms(h) == 0);
        resume();
        context.waitTicks(20);
        require("a cell outlasts the night", h -> h.saga().rap().isLocked() && arms(h) == 0);
        door();
        use();
        context.waitFor(m -> m.gui.screen() instanceof TalkScreen, 60);
        context.waitTicks(60);
        shoot("theft-door");
        long day = standing(h -> (int) h.campaign().day());
        say("Sit it out");
        context.waitTicks(190);
        shoot("theft-free");
        require("the sentence is served", h -> !h.saga().rap().isLocked() && arms(h) == swords && h.campaign().day() > day);
        // Silver settles it on the spot.
        go(campaignMark("maud"), 3);
        context.waitTicks(100);
        caught();
        int fine = standing(WandererTour::owed);
        Guide.onServer(context, (server, player) -> Heroes.of(player).coin(fine));
        arrested();
        int purse = standing(h -> (int) h.sheet().purse());
        say("We are even");
        context.waitTicks(40);
        shoot("theft-paid");
        require("a fine is paid", h -> owed(h) == 0 && !h.saga().rap().isLocked() && arms(h) == swords && h.sheet().purse() <= purse - fine);
        say("You won't");
        over();
        // Again, and this time with a sword in hand.
        go(campaignMark("maud"), 3);
        context.waitTicks(100);
        caught();
        arrested();
        say("You'll have to take me");
        context.waitTicks(30);
        shoot("theft-fight");
        AtomicReference<Boolean> drawn = new AtomicReference<>(false);
        Guide.onServer(context, (server, player) -> drawn.set(player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.getTarget() == player && n.isEnemy(player)).size() > 0));
        context.waitTicks(4);
        if (!drawn.get()) {
            throw new AssertionError("No guard draws a sword");
        }
        Guide.onServer(context, (server, player) -> player.hurtServer(player.level(), player.damageSources().generic(), 1000));
        context.waitTicks(100);
        Guide.press(context, "dynasty.defeat.rise");
        context.waitTicks(160);
        shoot("theft-beaten");
        require("the beaten wake up behind bars", h -> h.saga().rap().isLocked() && arms(h) == 0 && h.player().isAlive());
        door();
        deed("breakout");
        context.waitTicks(10);
        shoot("theft-breakout");
        require("the door is open", h -> !h.saga().rap().isLocked() && arms(h) == 0);
        Guide.onServer(context, (server, player) -> {
            Cell cell = Cell.near(campaign(), campaign().homeland().home()).orElseThrow();
            Vec3 by = Vec3.atBottomCenterOf(cell.box().relative(player.level().getBlockState(cell.box()).getValue(dev.dynasty.mod.block.Strongbox.FACING)));
            turn(player, by, Vec3.atCenterOf(cell.box()).subtract(0, 0.2, 0));
        });
        context.waitTicks(20);
        shoot("theft-box");
        use();
        context.waitTicks(10);
        require("the box gives everything back", h -> arms(h) == swords);
    }

    /** A castle from below: in by the drain on foot, a full sack, one pair of eyes too many, a cell of the castle's own, and out again the way one came. */
    private void burglary() {
        SettlementId castle = campaign().homeland().castle();
        SitePlan plan = campaign().plan(castle);
        Guide.onServer(context, (server, player) -> player.teleportTo(server.overworld(), plan.info().site().x(), plan.info().site().groundY() + 30, plan.info().site().z(), Set.of(), 0, 60, true));
        context.waitTicks(20);
        AtomicReference<BlockPos> hatch = new AtomicReference<>();
        AtomicReference<BlockPos> store = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            var level = server.overworld();
            if (!Cellars.ready(level, plan)) {
                throw new AssertionError("Nothing under " + plan.info().name());
            }
            hatch.set(CellarGameTests.hatch(level, plan));
            store.set(under(plan, "cellarer"));
            turn(player, Vec3.atBottomCenterOf(hatch.get()), Vec3.atCenterOf(hatch.get()).add(1, -1, 0));
        });
        context.waitFor(m -> store.get() != null, 200);
        context.waitTicks(60);
        shoot("burglary-hatch");
        tread(store.get(), false);
        shoot("burglary-store");
        require("nobody minds who has taken nothing", h -> fined(h, castle) == 0 && !h.saga().rap().isLocked());
        // Under the eyes of the cellarer.
        for (int tries = 0; tries < 6 && standing(h -> fined(h, castle)) == 0; tries++) {
            if (context.computeOnClient(m -> m.gui.screen() != null)) {
                close();
            }
            rummage(false, false);
            Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(60, 6, 60),
                    n -> n.purpose() instanceof Townsfolk.Neighbour b && !b.isGuard()).stream().min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(n -> {
                        Vec3 aside = player.position().add(player.getLookAngle().multiply(-1, 0, -1).normalize().scale(1.2));
                        n.pose("", dev.dynasty.terrain.people.Stop.Rest.STAND);
                        n.snapTo(aside.x, player.getY(), aside.z, player.getYRot(), 0);
                        n.setYHeadRot(player.getYRot());
                    }));
            context.waitTicks(4);
            use();
            grab();
        }
        require("the castle wants its fine", h -> fined(h, castle) > 0);
        arrested();
        context.waitTicks(40);
        shoot("burglary-arrest");
        int swords = standing(WandererTour::arms);
        say("I'll come quietly");
        context.waitTicks(160);
        shoot("burglary-cell");
        require("it is the castle's own cell", h -> h.saga().rap().isLocked() && h.saga().rap().cell() == castle.value() && arms(h) == 0
                && Cell.near(campaign(), castle).orElseThrow().holds(h.player().blockPosition()));
        deed("breakout");
        context.waitTicks(10);
        require("the door is open", h -> !h.saga().rap().isLocked());
        AtomicReference<BlockPos> beside = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            BlockPos box = Cell.near(campaign(), castle).orElseThrow().box();
            beside.set(box.relative(player.level().getBlockState(box).getValue(dev.dynasty.mod.block.Strongbox.FACING)));
        });
        context.waitTicks(4);
        tread(beside.get(), true);
        Guide.onServer(context, (server, player) -> turn(player, player.position(), Vec3.atCenterOf(Cell.near(campaign(), castle).orElseThrow().box()).subtract(0, 0.2, 0)));
        context.waitTicks(4);
        use();
        context.waitTicks(10);
        require("the box gives everything back", h -> arms(h) == swords);
        shoot("burglary-box");
        tread(hatch.get(), true);
        context.waitTicks(10);
        shoot("burglary-out");
        require("the thief is free, and wanted", h -> !h.saga().rap().isLocked() && fined(h, castle) > 0 && h.player().isAlive());
        // Far away nobody follows.
        go(campaignMark("maud"), 3);
        context.waitTicks(100);
        require("nobody hunts beyond the walls", h -> !Law.isFighting(h.player(), plan));
        deed("pardon");
        Guide.onServer(context, (server, player) -> Heroes.of(player).saga().rap().clear(castle.value()));
        context.waitTicks(4);
    }

    private static int fined(Hero h, SettlementId place) {
        return (int) h.saga().rap().fine(place.value(), h.campaign().day());
    }

    /** A place below a castle that somebody works at. */
    private static BlockPos under(SitePlan plan, String anchor) {
        return plan.below("undercroft").stream().flatMap(p -> p.blueprint().anchors().stream().filter(a -> a.kind().equals(anchor)).map(p::spot)).findFirst()
                .map(s -> new BlockPos(s.x(), s.y(), s.z())).orElseThrow();
    }

    /** Where to stand in a block: in the middle, but clear of the rungs and the open hatch where there is a ladder. */
    private static Vec3 footing(net.minecraft.world.level.BlockGetter level, BlockPos at) {
        var s = level.getBlockState(at);
        Vec3 middle = Vec3.atBottomCenterOf(at);
        return s.is(net.minecraft.tags.BlockTags.CLIMBABLE) && s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? middle.add(s.getValue(BlockStateProperties.HORIZONTAL_FACING).getUnitVec3().scale(0.12)) : middle;
    }

    /**
     * Walks underground with the keys, as a player does: opens what is shut, climbs what can be climbed.
     *
     * @param to where to
     * @param hunted whether guards may be after the player, who then talks to none of them
     */
    private void tread(BlockPos to, boolean hunted) {
        AtomicReference<List<BlockPos>> found = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> found.set(CellarGameTests.way(player.level(), player.blockPosition(), to)));
        context.waitFor(m -> found.get() != null, 100);
        List<BlockPos> way = found.get();
        if (way.isEmpty()) {
            throw new AssertionError("No way to " + to.toShortString());
        }
        int next = 0;
        int stuck = 0;
        while (next < way.size()) {
            BlockPos goal = way.get(next);
            boolean last = next == way.size() - 1;
            if (hunted && context.computeOnClient(m -> m.gui.screen() instanceof TalkScreen)) {
                context.getInput().releaseKey(o -> o.keyUp);
                context.getInput().releaseKey(o -> o.keyJump);
                say("You'll have to take me");
                context.waitFor(m -> m.gui.screen() == null, 100);
            }
            if (hunted) {
                Guide.onServer(context, (server, player) -> player.setHealth(player.getMaxHealth()));
            }
            // 0: there, 1: go, 2: go and climb or leap, 3: something is shut.
            int what = context.computeOnClient(m -> {
                Vec3 at = m.player.position();
                Vec3 d = footing(m.level, goal).subtract(at);
                double flat = d.horizontalDistance();
                if (flat < (last ? 0.3 : 0.45) && d.y < 0.75 && d.y > -0.2) {
                    return 0;
                }
                // The last is for a door that somebody has shut on whoever stands in it.
                for (BlockPos p : List.of(goal, goal.above(), goal.above(2), m.player.blockPosition())) {
                    var s = m.level.getBlockState(p);
                    if (p.equals(m.player.blockPosition()) && !s.hasProperty(BlockStateProperties.DOOR_HINGE)) {
                        continue;
                    }
                    if (s.hasProperty(BlockStateProperties.OPEN) && !s.getValue(BlockStateProperties.OPEN) && !s.is(net.minecraft.world.level.block.Blocks.IRON_DOOR)
                            && at.distanceTo(Vec3.atCenterOf(p)) < 3.5 && (Math.abs(d.y) > 0.5 || s.hasProperty(BlockStateProperties.DOOR_HINGE) || p.equals(goal))) {
                        Vec3 t = s.getShape(m.level, p).bounds().getCenter().add(Vec3.atLowerCornerOf(p)).subtract(m.player.getEyePosition());
                        m.player.setYRot((float) Math.toDegrees(Math.atan2(-t.x, t.z)));
                        m.player.setXRot((float) -Math.toDegrees(Math.atan2(t.y, t.horizontalDistance())));
                        return 3;
                    }
                }
                if (flat > 0.1) {
                    m.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                }
                m.player.setXRot(10);
                return d.y > 0.55 ? 2 : 1;
            });
            if (what == 0) {
                next++;
                stuck = 0;
                continue;
            }
            if (what == 3) {
                context.getInput().releaseKey(o -> o.keyUp);
                context.getInput().releaseKey(o -> o.keyJump);
                context.waitTicks(2);
                use();
            } else {
                double flat = context.computeOnClient(m -> footing(m.level, goal).subtract(m.player.position()).horizontalDistance());
                if (flat > 0.1) {
                    context.getInput().holdKey(o -> o.keyUp);
                } else {
                    context.getInput().releaseKey(o -> o.keyUp);
                }
                if (what == 2) {
                    context.getInput().holdKey(o -> o.keyJump);
                } else {
                    context.getInput().releaseKey(o -> o.keyJump);
                }
                context.waitTick();
            }
            if (stuck++ > 160) {
                shoot("stuck");
                String where = context.computeOnClient(m -> m.player.position() + " in " + m.level.getBlockState(m.player.blockPosition()) + ", before " + m.level.getBlockState(goal));
                throw new AssertionError("Stuck at " + where + " on the way to " + goal.toShortString() + ", step " + next + " of " + way.size());
            }
        }
        context.getInput().releaseKey(o -> o.keyUp);
        context.getInput().releaseKey(o -> o.keyJump);
        context.waitTicks(5);
        System.out.printf("[tour] walked %d blocks to %s%n", way.size(), to.toShortString());
    }

    /** A bed at the inn is for whoever pays; anybody else's is a crime, seen or not. */
    private void lodging() {
        go(campaignMark("corvane"), 4);
        deed("coin 5000");
        context.waitTicks(200);
        Guide.onServer(context, (server, player) -> Guide.command(server, "time add " + Math.floorMod(12500 - player.level().getOverworldClockTime(), 24000L)));
        context.waitTicks(20);
        // Not paid, and nobody there to say so: a night's sleep, and trouble in the morning.
        bedside("inn", false);
        shoot("lodging-unpaid");
        long day = standing(h -> (int) h.campaign().day());
        use();
        context.waitTicks(130);
        shoot("lodging-found");
        require("an unpaid bed is found out", h -> h.campaign().day() > day && fined(h) == dev.dynasty.rpg.crime.Rap.TRESPASS);
        arrested();
        context.waitTicks(60);
        shoot("lodging-arrest");
        say("We are even");
        say("You won't");
        over();
        require("the fine is settled", h -> fined(h) == 0);
        // Somebody looks on, in broad daylight: no sleep at all.
        Guide.onServer(context, (server, player) -> Guide.command(server, "time add " + Math.floorMod(5000 - player.level().getOverworldClockTime(), 24000L)));
        context.waitTicks(60);
        long before = standing(h -> (int) h.campaign().day());
        bedside("housing", true);
        use();
        shoot("lodging-seen");
        require("whoever is seen is fined and stays awake", h -> fined(h) == dev.dynasty.rpg.crime.Rap.TRESPASS && h.campaign().day() == before && !h.saga().rap().isLocked());
        deed("pardon");
        // Paid, and slept in later.
        go(townsman("innkeeper"), 2);
        talk(n -> n.role().id().equals("innkeeper"));
        int purse = standing(h -> (int) h.sheet().purse());
        say("A bed for the night");
        context.waitTicks(40);
        shoot("lodging-innkeeper");
        say("go up later");
        over();
        require("the room is paid", h -> h.value("room") > 0 && h.sheet().purse() == purse - 300);
        Guide.onServer(context, (server, player) -> player.setHealth(4));
        bedside("inn", false);
        shoot("lodging-paid");
        long eve = standing(h -> (int) (h.campaign().level().getOverworldClockTime() / 24000));
        use();
        context.waitTicks(130);
        shoot("lodging-morning");
        require("a paid bed is slept in, once", h -> h.campaign().level().getOverworldClockTime() / 24000 == eve + 1 && fined(h) == 0 && h.value("room") == 0
                && h.player().getHealth() == h.player().getMaxHealth());
    }

    private static int fined(Hero h) {
        return (int) h.saga().rap().fine(h.campaign().homeland().town().value(), h.campaign().day());
    }

    /** Stands by a bed in some building of the town, with or without somebody looking on. */
    private void bedside(String function, boolean seen) {
        AtomicReference<String> found = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            var level = player.level();
            var plan = campaign().plan(campaign().homeland().town());
            for (var piece : plan.pieces().stream().filter(p -> p.blueprint().function().equals(function)).toList()) {
                for (BlockPos p : BlockPos.betweenClosedStream(piece.x(), piece.y() - 2, piece.z(), piece.maxX(), piece.y() + 14, piece.maxZ()).map(BlockPos::immutable)
                        .filter(q -> level.getBlockState(q).getBlock() instanceof net.minecraft.world.level.block.BedBlock).toList()) {
                    for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                        BlockPos by = p.relative(d);
                        if (!level.isEmptyBlock(by) || !level.isEmptyBlock(by.above()) || !level.getBlockState(by.below()).isFaceSturdy(level, by.below(), net.minecraft.core.Direction.UP)) {
                            continue;
                        }
                        turn(player, Vec3.atBottomCenterOf(by), Vec3.atCenterOf(p).subtract(0, 0.2, 0));
                        List<HumanoidNpc> near = level.getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(50), n -> n.isAlive() && n.purpose() instanceof Townsfolk.Neighbour b && !b.isGuard());
                        if (seen) {
                            near.stream().min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(n -> {
                                n.pose("", dev.dynasty.terrain.people.Stop.Rest.STAND);
                                Vec3 aside = player.position().subtract(player.getLookAngle().multiply(1, 0, 1).normalize().scale(0.6));
                                n.snapTo(aside.x, aside.y, aside.z, player.getYRot(), 0);
                                n.setYHeadRot(player.getYRot());
                            });
                        } else {
                            // Whoever is upstairs goes for a walk.
                            near.stream().filter(n -> n.distanceTo(player) < 17).forEach(n -> n.snapTo(plan.info().site().x(), player.getY() + 30, plan.info().site().z()));
                        }
                        found.set(p.toShortString());
                        return;
                    }
                }
            }
            found.set("");
        });
        context.waitTicks(seen ? 5 : 10);
        if (found.get() == null || found.get().isEmpty()) {
            throw new AssertionError("No bed to stand by: " + function);
        }
    }

    /** Outlaws have no judge to call for. */
    private void plunder() {
        go(campaignMark("rook"), 4);
        context.waitTicks(100);
        rummage(true, false);
        // Under the eyes of one of them; the others may sit with their backs to it.
        Guide.onServer(context, (server, player) -> {
            HumanoidNpc n = player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), o -> o.isOutlaw() && o.isAlive()).stream()
                    .min(Comparator.comparingDouble(player::distanceToSqr)).orElseThrow(() -> new AssertionError("Nobody is at the camp"));
            Vec3 aside = player.position().add(player.getLookAngle().multiply(-1, 0, -1).normalize().scale(1.2));
            n.pose("", dev.dynasty.terrain.people.Stop.Rest.STAND);
            n.snapTo(aside.x, player.getY(), aside.z, player.getYRot(), 0);
            n.setYHeadRot(player.getYRot());
        });
        context.waitTicks(4);
        shoot("plunder-camp");
        use();
        context.waitTicks(10);
        grab();
        context.waitTicks(20);
        shoot("plunder-outlaws");
        // Some of them turn on the company instead of the thief.
        AtomicReference<Boolean> angry = new AtomicReference<>(false);
        Guide.onServer(context, (server, player) -> angry.set(campaign().marks().contains("rook_war") && player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.isOutlaw() && n.getTarget() != null).size() > 1));
        context.waitTicks(4);
        if (!angry.get()) {
            throw new AssertionError("The outlaws do not mind");
        }
        clear();
    }

    /** Waits for the watch. */
    private void arrested() {
        for (int i = 0; i < 60; i++) {
            if (context.computeOnClient(m -> m.gui.screen() instanceof TalkScreen)) {
                return;
            }
            context.waitTicks(15);
        }
        AtomicReference<String> watch = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> watch.set("at " + player.blockPosition().toShortString() + ", guards: " + player.level().getEntitiesOfClass(HumanoidNpc.class,
                player.getBoundingBox().inflate(130), n -> n.purpose() instanceof Townsfolk.Neighbour b && b.isGuard()).stream()
                .map(n -> n.blockPosition().toShortString() + " " + n.rest() + (n.getNavigation().getPath() == null ? " standing" : " walking to " + n.getNavigation().getPath().getTarget().toShortString()
                        + (n.getNavigation().getPath().canReach() ? "" : " in vain"))).toList()));
        context.waitTicks(4);
        throw new AssertionError("No guard ever came; " + watch.get());
    }

    private static int owed(Hero h) {
        return (int) h.saga().rap().fine(h.campaign().homeland().home().value(), h.campaign().day());
    }

    private static int arms(Hero h) {
        int n = 0;
        for (int i = 0; i < h.player().getInventory().getContainerSize(); i++) {
            ItemStack s = h.player().getInventory().getItem(i);
            n += s.getItem() instanceof WeaponItem || s.getItem() instanceof ShieldItem ? 1 : 0;
        }
        return n;
    }

    /** Takes everything out of whatever is open, as somebody in a hurry does. */
    private void grab() {
        Guide.onServer(context, (server, player) -> {
            for (int i = 0; i < 27; i++) {
                player.containerMenu.quickMoveStack(player, i);
            }
        });
        context.waitTicks(8);
    }

    /** Steals under somebody's nose. */
    private void caught() {
        for (int tries = 0; tries < 6 && standing(WandererTour::owed) == 0; tries++) {
            if (context.computeOnClient(m -> m.gui.screen() != null)) {
                // Behind the lid of the last one nothing else can be opened.
                close();
            }
            rummage(false, false);
            Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(60),
                    n -> n.purpose() instanceof Townsfolk.Neighbour b && !b.isGuard() && !n.role().id().equals("reeve")).stream().min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(n -> {
                        Vec3 aside = player.position().add(player.getLookAngle().multiply(-1, 0, -1).normalize().scale(1.5));
                        n.pose("", dev.dynasty.terrain.people.Stop.Rest.STAND);
                        n.snapTo(aside.x, player.getY(), aside.z, player.getYRot(), 0);
                        n.setYHeadRot(player.getYRot());
                    }));
            context.waitTicks(4);
            use();
            grab();
        }
        require("somebody saw the thief", h -> owed(h) > 0);
    }

    /** Faces a barrel that still holds something, with or without anybody looking. */
    private void rummage(boolean camp, boolean unseen) {
        if (unseen) {
            context.getInput().holdKey(o -> o.keyShift);
        }
        AtomicReference<String> found = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            BlockPos here = player.blockPosition();
            int reach = camp ? 14 : 70;
            for (BlockPos p : BlockPos.betweenClosedStream(here.offset(-reach, -8, -reach), here.offset(reach, 8, reach)).filter(q -> Stores.of(player.level(), q) != null).map(BlockPos::immutable)
                    .sorted(Comparator.comparingDouble(here::distSqr)).toList()) {
                if (robbed.contains(p)) {
                    continue;
                }
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    BlockPos by = p.relative(d);
                    var level = player.level();
                    if (level.isEmptyBlock(by) && level.isEmptyBlock(by.above()) && level.getBlockState(by.below()).isFaceSturdy(level, by.below(), net.minecraft.core.Direction.UP)) {
                        Vec3 stand = Vec3.atBottomCenterOf(by);
                        turn(player, stand, Vec3.atCenterOf(p));
                        if (unseen && !level.getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(12), n -> n.isAlive()).isEmpty()) {
                            continue;
                        }
                        robbed.add(p);
                        found.set(p.toShortString());
                        return;
                    }
                }
            }
            found.set("");
        });
        context.waitTicks(10);
        if (found.get() == null || found.get().isEmpty()) {
            throw new AssertionError("There is nothing to steal here");
        }
    }

    /** Turns to the door of the cell. */
    private void door() {
        Guide.onServer(context, (server, player) -> turn(player, player.position(), Vec3.atCenterOf(Cell.near(campaign(), campaign().homeland().home()).orElseThrow().door()).add(0, 0.5, 0)));
        context.waitTicks(20);
    }

    private static int held(Hero h, String item) {
        return h.player().getInventory().countItem(Hero.stack(item).getItem());
    }

    /** Puts something from the pack into the right hand. */
    private void take(String item) {
        Guide.onServer(context, (server, player) -> {
            var pack = player.getInventory();
            for (int i = 0; i < pack.getContainerSize(); i++) {
                if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(pack.getItem(i).getItem()).toString().equals(item)) {
                    var found = pack.getItem(i);
                    pack.setItem(i, player.getMainHandItem());
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, found);
                    return;
                }
            }
        });
        context.waitTicks(10);
    }

    /** Holds the button for far longer than one meal takes. */
    private void eat() {
        // Up, where nobody stands who would be spoken to instead.
        Guide.onServer(context, (server, player) -> player.teleportTo(server.overworld(), player.getX(), player.getY(), player.getZ(), Set.of(), 180, -35, true));
        context.waitTicks(5);
        context.getInput().holdKey(o -> o.keyUse);
        context.waitTicks(20);
        shoot("eating");
        context.waitTicks(30);
        shoot("eaten");
        context.waitTicks(40);
        context.getInput().releaseKey(o -> o.keyUse);
        context.waitTicks(10);
    }

    /** Health points regained in ten seconds of calm. */
    private double healed() {
        Guide.onServer(context, (server, player) -> player.setHealth(4));
        context.waitTicks(200);
        int before = standing(h -> Math.round(h.player().getHealth() * 1000));
        context.waitTicks(200);
        return (standing(h -> Math.round(h.player().getHealth() * 1000)) - before) / 200.0;
    }

    /** Leaves for the title screen and continues. */
    private void resume() {
        context.runOnClient(m -> m.disconnectFromWorld(Component.empty()));
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
        context.runOnClient(m -> m.gui.setScreen(new DynastyTitleScreen()));
        context.waitTicks(40);
        Guide.press(context, "dynasty.menu.continue");
        context.waitFor(m -> m.level != null && m.player != null && Known.sheet().isPresent(), LOAD_TICKS);
        context.waitTicks(40);
    }

    // ---- the reel: staged scenes, filmed to be put together as a video

    /** Whoever was put on stage for a scene. */
    private final List<HumanoidNpc> cast = new CopyOnWriteArrayList<>();
    private boolean settled;
    private Film film;

    /** Scenes for `tools/verify/reel.py`, filmed at the game's own speed with a list of every sound the game played meanwhile. */
    private void reel() {
        film = new Film(context);
        deed("teach firebolt");
        deed("teach frost_lance");
        deed("teach mend");
        String only = System.getProperty("tour.scenes", "");
        scene(only, "village", () -> fly(campaignMark("maud").add(0, 9, 0), 34, 0.2, 150, 390));
        scene(only, "town", () -> fly(campaignMark("corvane").add(0, 12, 0), 46, 2.4, 150, 780));
        scene(only, "folk", this::folk);
        scene(only, "brawl", this::brawl);
        scene(only, "bout", this::bout);
        scene(only, "spells", this::spells);
        scene(only, "fallen", this::fallen);
        scene(only, "seal", () -> {
            view("step", 0, "seal", 5);
            context.waitTicks(100);
            context.getInput().pressKey(o -> o.keyUse);
            roll("seal", 130);
        });
        scene(only, "warden", () -> duel("warden", "foe/warden/warden", "gate/enter", 340));
        scene(only, "prelate", () -> {
            // The Warden has to fall before the Prelate rises.
            view("gate/enter", 0, "foe/warden/warden", 0);
            context.waitTicks(40);
            near("foe/warden/warden", 9);
            context.waitTicks(20);
            clear();
            duel("prelate", "foe/bell/prelate", "return", 440);
        });
    }

    private void scene(String only, String name, Runnable play) {
        if (only.isEmpty() || List.of(only.split(",")).contains(name)) {
            play.run();
        }
    }

    private void roll(String name, int ticks) {
        film.begin(name);
        for (int i = 0; i < ticks; i++) {
            if (i % 10 == 0) {
                heal();
            }
            film.tick();
        }
        film.cut();
    }

    /** Circles a place from above. */
    private void fly(Vec3 at, double off, double from, int ticks, int settle) {
        context.runOnClient(m -> m.gui.hud.toggle());
        Guide.onServer(context, (server, player) -> player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR));
        for (int i = -settle; i < ticks; i++) {
            double a = from + Math.max(0, i) * 0.0045;
            Vec3 eye = at.add(Math.cos(a) * off, off * 0.24, Math.sin(a) * off);
            Vec3 d = at.subtract(0, 6, 0).subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
            if (i == -settle) {
                Guide.onServer(context, (server, player) -> player.teleportTo(server.overworld(), eye.x, eye.y, eye.z, Set.of(), yaw, pitch, true));
            }
            context.runOnClient(m -> {
                m.player.setPos(eye);
                m.player.setDeltaMovement(Vec3.ZERO);
                m.player.setYRot(yaw);
                m.player.setXRot(pitch);
            });
            if (i == 0) {
                film.begin("fly" + (int) off);
            }
            if (i >= 0) {
                film.tick();
            } else {
                context.waitTick();
            }
        }
        film.cut();
        Guide.onServer(context, (server, player) -> player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
        context.runOnClient(m -> m.gui.hud.toggle());
        context.waitTicks(10);
    }

    /** Leads the player to open ground, away from people, and waits until the screen is empty. */
    private Vec3 clearing(int wide) {
        go(campaignMark("chapel").add(0, 0, 60 + 5 * wide), 0);
        List<HumanoidNpc> before = List.copyOf(cast);
        cast.clear();
        Guide.onServer(context, (server, player) -> before.forEach(HumanoidNpc::discard));
        AtomicReference<Vec3> stand = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            stand.set(glade(player, wide));
            player.teleportTo(stand.get().x, stand.get().y, stand.get().z);
            player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(40), n -> !(n instanceof HumanoidNpc)).forEach(Mob::discard);
        });
        // Until the banners of the skipped chapters and the first hints have gone.
        for (int i = settled ? 54 : 0; i < 60; i++) {
            heal();
            context.waitTicks(10);
        }
        settled = true;
        return stand.get();
    }

    /** Whoever lives, rules and prays here, in three rows that the eye passes along. No two of them look alike. */
    private void folk() {
        Vec3 stand = clearing(9);
        List<List<String>> rows = List.of(
                List.of("commoner", "commoner", "smith", "merchant", "commoner", "priest", "commoner", "innkeeper", "commoner", "merchant", "guard", "commoner", "reeve"),
                List.of("commoner", "levy", "commoner", "commoner", "guard", "commoner", "innkeeper", "commoner", "footman", "commoner", "commoner", "levy"),
                List.of("cutthroat", "archer", "brute", "commoner", "cutthroat", "commoner", "archer", "commoner", "brute", "cutthroat", "archer", "commoner", "cutthroat"));
        Guide.onServer(context, (server, player) -> {
            int n = 0;
            for (int r = 0; r < rows.size(); r++) {
                List<String> who = rows.get(r);
                for (int i = 0; i < who.size(); i++) {
                    stage(player, who.get(i), n++, stand.add((i - who.size() / 2.0 + 0.5) * 1.3, 0, -4 - 1.7 * r), 0).setNoAi(true);
                }
            }
        });
        unseen(() -> {
            watch(stand.add(0, 4.2, 3.4), stand.add(0, 0.9, -5.4));
            context.waitTicks(30);
            shoot("crowd");
            for (int i = -20; i < 340; i++) {
                double x = Mth.lerp(Math.clamp(i / 330.0, 0.0, 1.0), -7.2, 7.2);
                watch(stand.add(x - 0.9, 1.75, -1.6), stand.add(x + 0.35, 1.3, -4));
                if (i == 0) {
                    film.begin("folk");
                }
                if (i >= 0) {
                    film.tick();
                } else {
                    context.waitTick();
                }
            }
            film.cut();
        });
    }

    /** The watch meets outlaws. The eye stays beside one pair, with the others behind them, and turns to the next when it is decided. */
    private void brawl() {
        Vec3 stand = clearing(6);
        unseen(() -> {
            Guide.onServer(context, (server, player) -> {
                List<String> law = List.of("guard", "captain", "guard");
                List<String> band = List.of("cutthroat", "brute", "cutthroat");
                for (int k = 0; k < 3; k++) {
                    stage(player, law.get(k), k, stand.add(-2.6, 0, -9 + 3.5 * k), -90);
                    stage(player, band.get(k), k, stand.add(2.6, 0, -9 + 3.5 * k), 90);
                }
            });
            context.waitTicks(4);
            Vec3 middle = stand.add(0, 1, -2);
            Vec3 beside = new Vec3(0, 0, 1);
            HumanoidNpc one = null;
            HumanoidNpc other = null;
            int over = 0;
            film.begin("brawl");
            for (int i = 0; i < 420 && over < 50; i++) {
                List<HumanoidNpc> up = cast.stream().filter(HumanoidNpc::isAlive).toList();
                boolean decided = one == null || !one.isAlive() || !other.isAlive();
                if (decided && (one == null || ++over > 28)) {
                    double best = 99;
                    for (HumanoidNpc a : up) {
                        for (HumanoidNpc b : up) {
                            double far = a.distanceTo(b) + 0.2 * a.position().distanceTo(middle);
                            if (a.role().side() != b.role().side() && far < best) {
                                best = far;
                                one = a;
                                other = b;
                                over = 0;
                            }
                        }
                    }
                }
                Vec3 heart = one.position().add(other.position()).scale(0.5).add(0, 1.05, 0);
                Vec3 along = other.position().subtract(one.position()).multiply(1, 0, 1).normalize();
                Vec3 side = new Vec3(-along.z, 0, along.x);
                side = side.dot(beside) < 0 ? side.scale(-1) : side;
                middle = middle.lerp(heart, 0.07);
                beside = beside.lerp(side.add(along.scale(0.45)).normalize(), 0.03).normalize();
                double off = 2.2 + 0.35 * Math.min(4, one.distanceTo(other));
                watch(middle.add(beside.x * off, 0.55, beside.z * off), middle);
                film.tick();
            }
            film.cut();
        });
        clear();
    }

    /** One against one, through the player's own eyes: shield up against what comes, then an answer. */
    private void bout() {
        Vec3 stand = clearing(3);
        AtomicReference<HumanoidNpc> foe = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            foe.set(stage(player, "cutthroat", 1, stand.add(0, 0, -7), 0));
            turn(player, stand, stand.add(0, 1.4, -7));
        });
        context.waitTicks(4);
        // The server answers a tick later, as it does for anybody who plays.
        AtomicReference<Boolean> danger = new AtomicReference<>(false);
        AtomicReference<Boolean> open = new AtomicReference<>(false);
        boolean guarding = false;
        int held = 0;
        int waited = 0;
        int busy = 0;
        film.begin("bout");
        for (int i = 0; i < 480 && foe.get().isAlive(); i++) {
            Guide.onServer(context, (server, player) -> {
                Fighter f = Combat.of(foe.get()).fighter();
                // As late as a good player dares, so that the blow is turned and not just stopped.
                danger.set(f.isCutting() || f.isWindingUp() && f.move().activeStart() - f.actTick() <= 6);
                open.set(f.act() == Act.REEL || f.act() == Act.STAGGER || f.act() == Act.STRIKE && f.actTick() >= f.move().activeEnd());
                if (player.getHealth() < player.getMaxHealth() * 0.45) {
                    player.setHealth(player.getMaxHealth() * 0.7F);
                }
            });
            waited = open.get() ? 99 : waited + 1;
            held++;
            boolean up = danger.get() || guarding && held < 8 && !open.get();
            if (up != guarding) {
                guarding = up;
                held = 0;
                if (up) {
                    context.getInput().holdKey(o -> o.keyUse);
                } else {
                    context.getInput().releaseKey(o -> o.keyUse);
                }
            }
            double off = context.computeOnClient(m -> {
                Entity n = m.level.getEntity(foe.get().getId());
                if (n == null) {
                    return 9.0;
                }
                Vec3 to = n.getEyePosition().subtract(m.player.getEyePosition());
                m.player.setYRot(Mth.rotLerp(0.3F, m.player.getYRot(), (float) Math.toDegrees(Math.atan2(-to.x, to.z))));
                m.player.setXRot(Mth.lerp(0.3F, m.player.getXRot(), (float) -Math.toDegrees(Math.atan2(to.y - 0.4, Math.hypot(to.x, to.z)))));
                return Math.hypot(to.x, to.z);
            });
            if (off > 2.1) {
                context.getInput().holdKey(o -> o.keyUp);
            } else {
                context.getInput().releaseKey(o -> o.keyUp);
            }
            if (--busy <= 0 && !guarding && off < 2.6 && waited > 34) {
                context.getInput().pressKey(o -> o.keyAttack);
                busy = 9;
                waited = open.get() ? 99 : 0;
            }
            film.tick();
        }
        context.getInput().releaseKey(o -> o.keyUp);
        context.getInput().releaseKey(o -> o.keyUse);
        for (int i = 0; i < 50; i++) {
            film.tick();
        }
        film.cut();
        clear();
    }

    private HumanoidNpc stage(ServerPlayer player, String role, int look, Vec3 at, float yaw) {
        HumanoidNpc n = DynastyEntities.person(role).create(player.level(), EntitySpawnReason.EVENT);
        n.setLook(look);
        n.snapTo(at.x, Footing.ground(player.level(), Mth.floor(at.x), Mth.floor(at.z)).getY(), at.z, yaw, 0);
        n.setYHeadRot(yaw);
        n.yBodyRot = yaw;
        n.setPersistenceRequired();
        player.level().addFreshEntity(n);
        cast.add(n);
        return n;
    }

    /** Plays something while the player is only a pair of eyes. */
    private void unseen(Runnable play) {
        context.runOnClient(m -> m.gui.hud.toggle());
        Guide.onServer(context, (server, player) -> player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR));
        context.waitTicks(4);
        play.run();
        Guide.onServer(context, (server, player) -> player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
        context.runOnClient(m -> m.gui.hud.toggle());
        context.waitTicks(10);
    }

    private void watch(Vec3 eye, Vec3 at) {
        Vec3 d = at.subtract(eye);
        context.runOnClient(m -> {
            m.player.setPos(eye.subtract(0, m.player.getEyeHeight(), 0));
            m.player.setDeltaMovement(Vec3.ZERO);
            m.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            m.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        });
    }

    /** How the living go, and how the drowned do. */
    private void fallen() {
        Vec3 stand = clearing(3);
        Guide.onServer(context, (server, player) -> {
            for (String who : List.of("cutthroat", "drowned_sentinel")) {
                HumanoidNpc n = DynastyEntities.person(who).create(player.level(), EntitySpawnReason.EVENT);
                n.snapTo(stand.x + (who.equals("cutthroat") ? -1.4 : 1.4), stand.y, stand.z - 4, 0, 0);
                n.setNoAi(true);
                player.level().addFreshEntity(n);
            }
            turn(player, stand, stand.add(0, 0.6, -4));
        });
        context.waitTicks(20);
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(6), n -> n.isEnemy(player))
                .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), 200)));
        roll("fallen", 120);
    }

    private void spells() {
        Vec3 stand = clearing(3);
        // Targets that stand still, set out only now: a passing guard would not leave them alone for long.
        Guide.onServer(context, (server, player) -> {
            stage(player, "brute", 1, stand.add(0.3, 0, -6.2), 0).setNoAi(true);
            stage(player, "cutthroat", 2, stand.add(-2.6, 0, -7.4), 20).setNoAi(true);
        });
        for (int slot = 0; slot < 3; slot++) {
            Guide.onServer(context, (server, player) -> turn(player, stand, cast.getFirst()));
            context.waitTicks(6);
            String spell = List.of("firebolt", "frost_lance", "mend").get(slot);
            int at = context.computeOnClient(m -> Known.sheet().orElseThrow().wheel().indexOf(spell));
            if (slot == 2) {
                context.runOnClient(m -> m.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
                context.waitTicks(4);
            }
            context.runOnClient(m -> OwnFight.cast(at, Magic.casting(spell)));
            roll("spell" + slot, slot == 2 ? 62 : 80);
        }
        context.runOnClient(m -> m.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        clear();
    }

    /** The nearest open ground with nothing between the caster and a target nine blocks to the north. */
    private static Vec3 glade(ServerPlayer player, int wide) {
        for (int r = 0; r < 110; r += 3) {
            for (int k = 0; k < 16; k++) {
                BlockPos here = Footing.ground(player.level(), (int) (player.getX() + Math.cos(k * Math.PI / 8) * r), (int) (player.getZ() + Math.sin(k * Math.PI / 8) * r));
                boolean open = true;
                for (int x = -wide; x <= wide && open; x++) {
                    for (int z = -13; z <= 4 && open; z++) {
                        BlockPos p = here.offset(x, 0, z);
                        open = player.level().canSeeSky(p.above(2)) && player.level().isEmptyBlock(p.above(2)) && player.level().isEmptyBlock(p.above(3)) && Math.abs(Footing.ground(player.level(), p.getX(), p.getZ()).getY() - here.getY()) <= 1;
                    }
                }
                if (open) {
                    return Vec3.atBottomCenterOf(here);
                }
            }
        }
        return player.position();
    }

    private void duel(String who, String post, String gate, int ticks) {
        view(gate, 0, post, 0);
        context.waitTicks(40);
        near(post, 9);
        if (who.equals("prelate")) {
            near(post, 6);
            context.waitFor(m -> m.gui.screen() instanceof TalkScreen, 100);
            close();
        }
        film.begin(who);
        for (int i = 0; i < ticks; i++) {
            if (i % 9 == 0) {
                heal();
            }
            // The eyes follow the great one without jumping.
            context.runOnClient(m -> m.level.getEntitiesOfClass(HumanoidNpc.class, m.player.getBoundingBox().inflate(40), n -> n.role().id().equals(who)).stream()
                    .findFirst().ifPresent(n -> {
                        Vec3 to = n.getEyePosition().subtract(m.player.getEyePosition());
                        m.player.setYRot(Mth.rotLerp(0.1F, m.player.getYRot(), (float) Math.toDegrees(Math.atan2(-to.x, to.z))));
                        m.player.setXRot(Mth.lerp(0.1F, m.player.getXRot(), (float) -Math.toDegrees(Math.atan2(to.y - 0.5, Math.hypot(to.x, to.z)))));
                    }));
            film.tick();
        }
        film.cut();
    }

    /** Stands some way off a marked place, on the player's side of it, and faces it. */
    private void near(String kind, double off) {
        Guide.onServer(context, (server, player) -> {
            Vec3 at = spot(kind, 0);
            Vec3 back = player.position().subtract(at).multiply(1, 0, 1).normalize().scale(off);
            turn(player, at.add(back), at.add(0, 1.4, 0));
        });
        context.waitTicks(10);
    }

    /** Stands before a chest and opens it. */
    private void open(String kind, double off) {
        Guide.onServer(context, (server, player) -> {
            Vec3 at = spot(kind, 0);
            Vec3 out = Vec3.atLowerCornerOf(player.level().getBlockState(BlockPos.containing(at)).getValue(BlockStateProperties.HORIZONTAL_FACING).getUnitVec3i());
            turn(player, at.add(out.scale(off)), at.add(0, 0.5, 0));
        });
        context.waitTicks(10);
        use();
        context.waitTicks(16);
    }

    /** Stands at one marked place and looks at another. */
    private void view(String from, int n, String to, int k) {
        Guide.onServer(context, (server, player) -> turn(player, spot(from, n).add(0, player.level().getBlockState(BlockPos.containing(spot(from, n))).isSolid() ? 1 : 0, 0),
                spot(to, k).add(0, 1, 0)));
        context.waitTicks(14);
    }

    private void film(String name, int pictures, int every) {
        for (int i = 0; i < pictures; i++) {
            rest(every);
            shoot(name + "-" + i);
        }
    }

    /** Lets time pass without letting the player, who only stands there, be beaten. */
    private void rest(int ticks) {
        for (int t = 0; t < ticks; t += 4) {
            context.waitTicks(Math.min(4, ticks - t));
            heal();
        }
    }

    /** Lets a great enemy show what they can do for a while, then wears them down. */
    private void fight(String who, String post) {
        near(post, 7);
        for (int i = 0; i < 16; i++) {
            aim();
            rest(16);
            shoot(who + "-" + i);
        }
        unward();
        wounded(who, 0.5F);
        require("the " + who + " calls for help", h -> h.player().level().getEntitiesOfClass(HumanoidNpc.class, h.player().getBoundingBox().inflate(40),
                n -> n.role().id().equals("drowned_sentinel") && n.isAlive()).size() >= 2);
        for (int i = 0; i < 6; i++) {
            aim();
            rest(12);
            shoot(who + "-half-" + i);
        }
        unward();
        wounded(who, 0.25F);
        for (int i = 0; i < 10; i++) {
            // The one who fights, not those who help.
            Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.role().id().equals(who))
                    .forEach(n -> turn(player, player.position(), n)));
            rest(9);
            shoot(who + "-last-" + i);
        }
        for (int i = 0; i < 60; i++) {
            AtomicReference<Boolean> over = new AtomicReference<>();
            Guide.onServer(context, (server, player) -> {
                campaign().land().vault().spots("ward").forEach(w -> VaultDirector.struck(player.level(), new Vec3(w.x() + 0.5, w.y() + 0.5, w.z() + 0.5), 1));
                List<HumanoidNpc> left = player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.role().id().equals(who) && n.isAlive());
                left.stream().filter(n -> !n.isShielded()).forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), n.getMaxHealth() / 12));
                over.set(left.isEmpty());
            });
            heal();
            context.waitTicks(12);
            if (Boolean.TRUE.equals(over.get())) {
                shoot(who + "-falls");
                return;
            }
        }
        throw new AssertionError("The " + who + " would not fall");
    }

    /** Strikes the lamps that keep a ward up until it breaks. */
    private void unward() {
        for (int i = 0; i < 6; i++) {
            Guide.onServer(context, (server, player) -> campaign().land().vault().spots("ward")
                    .forEach(w -> VaultDirector.struck(player.level(), new Vec3(w.x() + 0.5, w.y() + 0.5, w.z() + 0.5), 1)));
            context.waitTicks(8);
        }
    }

    /** A great guard has lost that much of their strength; what comes of it is up to them. */
    private void wounded(String who, float left) {
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.role().id().equals(who) && n.isAlive())
                .forEach(n -> n.setHealth(n.getMaxHealth() * left)));
        rest(8);
    }

    private static Vec3 spot(String kind, int n) {
        Spot s = campaign().land().vault().spots(kind).get(n);
        return new Vec3(s.x() + 0.5, s.y(), s.z() + 0.5);
    }

    private void close() {
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitTicks(6);
        context.waitFor(m -> m.gui.screen() == null, 40);
    }

    // ---- the broken crown

    /** The story from the second bell to the last: four places under the land, a brooch, a village, a door and a choice, {@code -Dtour.crown=worn,broken,vesper}. */
    private void crown() {
        deed("coin 20000");
        if (System.getProperty("tour.from", "").equals("heart")) {
            for (String d : List.of("start twelve", "finish twelve", "start heads", "finish heads", "start thirteenth", "stage thirteenth door", "set vesper_ally")) {
                deed(d);
            }
            context.waitTicks(20);
        } else {
            shards();
        }
        go(under(c -> Crown.on(c, Crown.step(c, Sundered.HEART))), 14);
        context.waitTicks(60);
        shoot("m10-heart-shut");
        walk(under(c -> Crown.on(c, Crown.beside(Crown.step(c, Sundered.HEART), 0, -1))), under(c -> Crown.on(c, Crown.beside(Crown.step(c, Sundered.HEART), 0, 6))));
        for (int i = 0; i < 4; i++) {
            context.waitTicks(10);
            shoot("m10-heart-opens-" + i);
        }
        require("the door is open", h -> h.value("quest:thirteenth") == 4);
        vesper("door", "Is there a way", "We'll see");
        Vec3 throne = under(c -> Crown.on(c, Crown.end(c, Sundered.HEART)));
        walk(under(c -> Crown.on(c, Crown.place(c, Sundered.HEART).last().spots("way/in").getFirst())), throne.add(0, 1, 0));
        context.waitTicks(60);
        shoot("m10-throne");
        talk(n -> n.role().id().equals("caldren"));
        context.waitTicks(60);
        shoot("m10-talk-caldren");
        say("You're Caldren");
        say("You drank the wells dry");
        say("Let them go");
        context.waitTicks(40);
        shoot("m10-talk-caldren-last");
        say("[Draw]");
        for (int i = 0; i < 24; i++) {
            lookAt("caldren");
            rest(14);
            shoot("m10-caldren-" + (i < 10 ? "0" : "") + i);
            if (i == 7) {
                wounded("caldren", 0.55F);
            } else if (i == 15) {
                wounded("caldren", 0.25F);
            }
        }
        for (int i = 0; i < 80 && standing(h -> (int) h.value("quest:thirteenth")) == 4; i++) {
            hurt("caldren", 60);
            rest(8);
        }
        shoot("m10-caldren-falls");
        require("he has let go", h -> h.value("quest:thirteenth") == 5);
        boolean again = false;
        for (String end : System.getProperty("tour.crown", "worn").split(",")) {
            if (again) {
                // The crown lies on the step once more, and nobody has decided anything.
                Guide.onServer(context, (server, player) -> Answers.forget(Heroes.of(player), "thirteenth", "crown_worn", "crown_broken", "crown_vesper", "forge_owed"));
                deed("start thirteenth");
                deed("stage thirteenth crown");
                walk(throne.add(0, 0, 4), throne);
                rest(60);
            }
            ending(end);
            again = true;
        }
    }

    /** What becomes of the crown, and what they say about it in town and at home. */
    private void ending(String end) {
        look(Keepsake.class, k -> k.topic().equals("crown"));
        shoot("m10-crown-lies-" + end);
        use();
        context.waitTicks(60);
        shoot("m10-crown-choice-" + end);
        say(end.equals("worn") ? "[Put it on]" : end.equals("broken") ? "[Break it" : "[Hold it out");
        for (int i = 0; i < 5; i++) {
            context.waitTicks(8);
            shoot("m10-crown-chosen-" + end + "-" + i);
        }
        say("[Go up into the light]");
        if (end.equals("vesper")) {
            vesper("minding", "The grass has grown", "I'll bring you some");
        }
        Guide.onServer(context, (server, player) -> player.getInventory().add(dev.dynasty.mod.combat.Make.set(new ItemStack(dev.dynasty.mod.combat.DynastyItems.get("greatsword")), dev.dynasty.combat.Grade.MASTERWORK)));
        corvane("after-" + end, end.equals("worn") ? "It's still" : end.equals("broken") ? "Was any of it left" : "Was any of the crown left", "This one");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(10);
        shoot("m10-crownforge-" + end);
        Guide.press(context, "dynasty.counter.do.forge");
        context.waitTicks(30);
        shoot("m10-crownforged-" + end);
        close();
        require("one piece is Crown-forged", h -> h.value("flag:forge_owed") == 0 && h.player().getInventory().contains(i -> dev.dynasty.mod.combat.Make.of(i) == dev.dynasty.combat.Grade.CROWNFORGED));
        go(campaignMark("maud"), 5);
        talk(n -> n.role().id().equals("reeve"));
        context.waitTicks(50);
        shoot("m10-sunrise-" + end);
        say("It was long enough");
        context.waitTicks(20);
        shoot("m10-story-over-" + end);
        require("the story is over", h -> h.value("done:thirteenth") > 0);
    }

    /** Everything until the last door: twelve shards, what comes of putting them together, and what climbs out of the ground. */
    private void shards() {
                corvane("eleven", "You said there were eleven", "Who would do that", "Where is the nearest", "I'll go");
        require("the second story begins", h -> h.value("quest:twelve") == 1);
        shard(Sundered.IMPERIAL, "shard_vault");
        corvane("orders", "Who signed it", "Then she's dead", "Then I'll be there first");
        shard(Sundered.BARROW, "shard_barrow");
        go(under(c -> Crown.on(c, Crown.step(c, Sundered.BARROW))), 5);
        vesper("vesper", "You broke the crown", "Then why gather", "What are they for", "And the last shard", "I can");
        require("the first half is told", h -> h.value("done:twelve") > 0 && h.value("quest:heads") == 1);
        go(campaignMark("brooch"), 3);
        lord();
        context.waitTicks(50);
        shoot("m10-brooch");
        say("Eighty crowns");
        say("Sleep well");
        shard(Sundered.WELL, "shard_well");
        corvane("strokes", "Vesper knows", "I'll excuse them");
        conquer(Sundered.ARCHIVE, "m10-archive");
        vesper("archive", "Thirteen", "Then I've been waking", "What do you mean to do", "I'll take them from you");
        context.waitTicks(10);
        for (int i = 0; i < 8; i++) {
            lookAt("vesper");
            rest(14);
            shoot("m10-duel-" + i);
        }
        for (int i = 0; i < 40 && standing(h -> (int) h.value("flag:vesper_beaten")) == 0; i++) {
            hurt("vesper", 12);
            rest(8);
        }
        rest(20);
        vesper("beaten", "Get up", "At the door, then");
        require("all twelve are together", h -> h.value("done:heads") > 0 && h.value("quest:thirteenth") == 1 && h.value("flag:vesper_ally") > 0);
        corvane("forging", "Put it together", "What have we done", "I'm on my way");
        shoot("m10-sundering");
        require("the ground is breaking open", h -> h.value("quest:thirteenth") == 2);
        go(campaignMark("rising"), 5);
        talk(n -> n.role().id().equals("reeve"));
        context.waitTicks(40);
        shoot("m10-talk-rising");
        say("Now. Stay behind me");
        waves("m10-rising", HumanoidNpc::isAggressive);
        context.waitTicks(20);
        shoot("m10-rising-won");
        require("the village stands", h -> h.value("quest:thirteenth") == 3);
        rift();
    }

    /** One of the places where the ground stands open, and what comes of standing there. */
    private void rift() {
        for (int i = 0; i < 20 && standing(h -> Rifts.open(campaign()).size()) == 0; i++) {
            context.waitTicks(20);
        }
        require("the ground has torn somewhere", h -> !Rifts.open(campaign()).isEmpty());
        Vec3 at = under(c -> Vec3.atBottomCenterOf(Rifts.open(c).getFirst().spot()));
        go(at, 40);
        context.waitTicks(100);
        shoot("m10-rift-far");
        Guide.onServer(context, (server, player) -> {
            BlockPos on = dev.dynasty.mod.people.Footing.ground(player.level(), (int) at.x, (int) at.z + 9);
            turn(player, Vec3.atBottomCenterOf(on), at.add(0, 2, 0));
        });
        context.waitTicks(40);
        shoot("m10-rift");
        waves("m10-rift", HumanoidNpc::isAggressive);
        context.waitTicks(20);
        shoot("m10-rift-closed");
        require("it has closed", h -> campaign().marks().contains("rifts_closed/1"));
    }

    /** Speaks with the magister, and says these things one after another. */
    private void corvane(String name, String... words) {
        go(campaignMark("corvane"), 4);
        context.waitTicks(40);
        talk(n -> n.role().id().equals("magister"));
        context.waitTicks(50);
        shoot("m10-corvane-" + name);
        for (String w : words) {
            say(w);
        }
    }

    private void vesper(String name, String... words) {
        talk(n -> n.role().id().equals("vesper"));
        context.waitTicks(60);
        shoot("m10-vesper-" + name);
        for (String w : words) {
            say(w);
        }
    }

    /** Goes to the end of a place, beats whoever it belongs to and takes what they kept. */
    private void shard(Sundered part, String topic) {
        conquer(part, "m10-" + topic);
        look(Keepsake.class, k -> k.topic().equals(topic));
        shoot("m10-" + topic + "-lies");
        use();
        context.waitTicks(50);
        shoot("m10-" + topic + "-read");
        say("[Take the shard");
        context.waitTicks(10);
        shoot("m10-" + topic + "-taken");
        say("[Go]");
    }

    private void conquer(Sundered part, String name) {
        Vec3 end = under(c -> Crown.on(c, Crown.end(c, part)));
        walk(under(c -> Crown.on(c, Crown.place(c, part).last().spots("way/in").getFirst())), end.add(0, 1, 0));
        rest(80);
        shoot(name + "-hall");
        walk(end.add(0, 0, 6), end.add(0, 1, 0));
        for (int i = 0; i < 90 && standing(h -> Crown.isWon(campaign(), part) ? 1 : 0) == 0; i++) {
            Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.isAlive() && n.isAggressive() && !n.isShielded())
                    .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), Math.max(20, n.getMaxHealth() / 10))));
            rest(8);
        }
        require("nobody guards " + part + " any more", h -> Crown.isWon(campaign(), part));
        rest(40);
    }

    private void hurt(String who, float much) {
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.role().id().equals(who) && n.isAlive() && !n.isShielded())
                .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), much)));
    }

    private void lookAt(String who) {
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.role().id().equals(who) && n.isAlive()).stream().findFirst()
                .ifPresent(n -> turn(player, player.position(), n)));
    }

    /** Stands somewhere and looks at something else. */
    private void walk(Vec3 at, Vec3 to) {
        Guide.onServer(context, (server, player) -> turn(player, at, to));
        context.waitTicks(20);
    }

    private Vec3 under(java.util.function.Function<Campaign, Vec3> what) {
        AtomicReference<Vec3> at = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> at.set(what.apply(campaign())));
        context.waitFor(m -> at.get() != null, 100);
        return at.get();
    }

    // ---- the stories of the six peoples

    /** Whose story, where they are first met, and its parts in order. */
    private record Story(String companion, String mark, List<String> quests) {
    }

    private static final Map<String, Story> STORIES = new LinkedHashMap<>();

    static {
        STORIES.put("ostrane", new Story("maelis", "maelis", List.of("lists", "ford", "gate")));
        STORIES.put("vaelmark", new Story("sigrun", "sigrun", List.of("beacon", "ring", "shieldwall")));
        STORIES.put("sarith", new Story("idris", "idris", List.of("shortweight", "mint", "trueweight")));
        STORIES.put("druhmar", new Story("wren", "wren", List.of("teeth", "axeline", "roots")));
        STORIES.put("celestine", new Story("cassian", "cassian", List.of("rollcall", "standard", "dismissed")));
        STORIES.put("grael", new Story("dace", "dace", List.of("beacons", "sallow", "ash")));
        STORIES.put("lantern", new Story("ysolt", "ysolt_hall", List.of("exam", "darklamp", "lantern")));
        STORIES.put("door", new Story("decimus", "decimus", List.of("relief")));
    }

    /** Every story of the peoples from the first word to the last, {@code -Dtour.stories=ostrane,vaelmark}. Nobody told this wanderer what to say: they read their journal and look for the answer that leads on. */
    private void stories() {
        List.of("coin 60000", "renown 200", "start twelve", "finish twelve").forEach(this::deed);
        Guide.onServer(context, (server, player) -> Heroes.of(player).saga().company().order(Company.Order.FOLLOW));
        String only = System.getProperty("tour.stories", "");
        List<String> stuck = new ArrayList<>();
        STORIES.forEach((name, story) -> {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(name)) {
                return;
            }
            try {
                story(name, story);
            } catch (AssertionError e) {
                // The others can be told all the same.
                stuck.add(name + ": " + e.getMessage());
                System.out.println("[stories] stuck: " + name + ": " + e);
                context.takeScreenshot(TestScreenshotOptions.of("trouble-" + name).disableCounterPrefix());
                over();
                Guide.onServer(context, (server, player) -> Answers.hush(Heroes.of(player)));
            }
            deed("leave " + story.companion());
        });
        if (!stuck.isEmpty()) {
            throw new AssertionError("Stories that go no further: " + stuck);
        }
    }

    private void story(String name, Story story) {
        go(campaignMark(story.mark()), 3);
        context.waitTicks(40);
        talk(n -> n.role().id().equals(story.companion()));
        context.waitTicks(50);
        shoot("m10-" + story.companion() + "-met");
        if (name.equals("door")) {
            // He comes along first and is relieved later.
            seek("join " + story.companion());
            over();
        }
        for (String quest : story.quests()) {
            if (standing(h -> h.value("quest:" + quest) > 0 ? 1 : 0) == 0) {
                if (!context.computeOnClient(m -> m.gui.screen() instanceof TalkScreen)) {
                    talk(n -> n.role().id().equals(story.companion()));
                    context.waitTicks(20);
                }
                seek("start " + quest);
            }
            over();
            for (int i = 0; standing(h -> h.value("done:" + quest) > 0 ? 1 : 0) == 0; i++) {
                if (i == 12) {
                    throw new AssertionError(quest + " never ends");
                }
                follow(quest, story.companion());
            }
            shoot("m10-" + quest + "-done");
            if (standing(h -> h.value("companion:" + story.companion()) > 0 ? 1 : 0) == 0) {
                // Some want to be asked once it is over.
                go(campaignMark(story.mark()), 3);
                talk(n -> n.role().id().equals(story.companion()));
                context.waitTicks(20);
                seek("join " + story.companion());
                over();
            }
            require(story.companion() + " has come along", h -> h.value("companion:" + story.companion()) > 0);
        }
    }

    /** Does what the journal asks for next. */
    private void follow(String quest, String companion) {
        AtomicReference<Quest.Goal> next = new AtomicReference<>();
        AtomicReference<String> stage = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            Hero h = Heroes.of(player);
            var entry = h.saga().quests().entries().get(quest);
            var at = QuestLog.stage(Campaign.rules().quests().get(quest), entry);
            stage.set(at.id());
            next.set(at.goals().stream().filter(g -> h.saga().quests().awaits(Campaign.rules().quests(), g.event())).findFirst().orElseThrow(() -> new AssertionError(quest + "/" + at.id() + " waits for nothing")));
        });
        context.waitFor(m -> next.get() != null, 100);
        var goal = next.get();
        String name = "m10-" + quest + "-" + stage.get();
        System.out.println("[stories] " + quest + "/" + stage.get() + ": " + goal.event() + " at " + goal.mark());
        String verb = goal.event().substring(0, goal.event().indexOf(':'));
        var rules = Campaign.rules().scenes();
        switch (verb) {
            case "clear" -> empty(goal.mark(), name);
            case "hold" -> {
                go(campaignMark(goal.mark()), 4);
                context.waitTicks(60);
                shoot(name + "-place");
                var fight = rules.fights().get(goal.event().substring(5));
                if (!fight.arrival()) {
                    take(rules.parts().values().stream().filter(p -> p.at().equals(fight.at()) && !p.item().isEmpty()).findFirst().orElseThrow().id(), name, "cue fight/" + fight.id());
                }
                battle(name, fight.id());
            }
            case "take", "light" -> {
                AtomicReference<String> part = new AtomicReference<>();
                Guide.onServer(context, (server, player) -> {
                    Hero h = Heroes.of(player);
                    part.set(rules.parts().values().stream().filter(p -> (p.id().equals(goal.mark()) || p.id().startsWith(goal.mark() + "_")) && !p.item().isEmpty() && p.due(h) && !h.saga().flags().contains(p.taken()))
                            .findFirst().orElseThrow(() -> new AssertionError("Nothing left of " + goal.mark())).id());
                });
                context.waitFor(m -> part.get() != null, 100);
                if (rules.parts().get(part.get()).at().endsWith(Scenes.END)) {
                    empty(part.get(), name);
                } else {
                    go(campaignMark(part.get()), 3);
                    context.waitTicks(50);
                }
                take(part.get(), name + "-" + part.get(), "event " + goal.event());
            }
            default -> {
                var part = rules.parts().get(goal.mark());
                if (part != null && part.at().endsWith(Scenes.END)) {
                    empty(goal.mark(), name);
                }
                boolean own = goal.mark().equals(companion) && standing(h -> h.value("companion:" + companion) > 0 ? 1 : 0) == 1;
                if (!own) {
                    go(campaignMark(goal.mark()), 3);
                    context.waitTicks(40);
                }
                Predicate<HumanoidNpc> who = part == null ? n -> n.role().id().equals(goal.mark().equals("corvane") ? "magister" : goal.mark())
                        : n -> n.role().id().equals(part.role()) && (own || n.getCustomName() != null && n.getCustomName().getString().equals(part.name()));
                talk(who);
                context.waitTicks(50);
                shoot(name + "-talk");
                if (!seek("event " + goal.event(), "fight")) {
                    // It has come to blows.
                    over();
                    for (int i = 0; i < 6; i++) {
                        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(30), who).stream().findFirst().ifPresent(n -> turn(player, player.position(), n)));
                        rest(14);
                        shoot(name + "-duel-" + i);
                    }
                    for (int i = 0; i < 60 && standing(h -> h.saga().flags().contains(part.beaten()) ? 1 : 0) == 0; i++) {
                        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), who.and(n -> n.isAlive() && n.isEnemy(player)))
                                .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), n.getMaxHealth() / 9)));
                        rest(8);
                    }
                    require(part.name() + " is beaten", h -> h.saga().flags().contains(part.beaten()));
                    rest(30);
                    shoot(name + "-beaten");
                    return;
                }
                if (verb.equals("tell") && standing(h -> h.value("companion:" + companion) > 0 ? 1 : 0) == 0 && goal.mark().equals(companion)) {
                    seek("join " + companion);
                }
                over();
            }
        }
    }

    /** Picks something up, or does with it what can be done with it. */
    private void take(String part, String name, String deed) {
        var p = Campaign.rules().scenes().parts().get(part);
        look(Keepsake.class, k -> k.topic().equals(p.talk()));
        shoot(name + "-lies");
        use();
        context.waitTicks(40);
        shoot(name + "-read");
        seek(deed);
        over();
        context.waitTicks(10);
    }

    /** Looks through everything that can be said for the shortest way to something, and says it; false if only the last of several was to be had. */
    private boolean seek(String... deeds) {
        context.waitFor(m -> m.gui.screen() instanceof TalkScreen, 100);
        for (int d = 0; d < deeds.length; d++) {
            for (int step = 0; step < 14; step++) {
                String deed = deeds[d];
                AtomicReference<String> say = new AtomicReference<>();
                Guide.onServer(context, (server, player) -> say.set(Answers.way(Heroes.of(player), deed)));
                context.waitFor(m -> say.get() != null, 100);
                if (say.get().equals("none")) {
                    break;
                }
                if (say.get().equals("here")) {
                    return d == 0 || deeds.length == 1;
                }
                boolean last = say.get().startsWith("!");
                say(say.get().substring(1));
                context.waitTicks(8);
                if (last) {
                    return d == 0;
                }
            }
        }
        throw new AssertionError("Nothing that can be said leads to " + List.of(deeds));
    }

    /** Goes down to the end of a place under the land and leaves nobody there. */
    private void empty(String mark, String name) {
        Vec3 door = campaignMark(mark);
        AtomicReference<Delve> place = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> place.set(campaign().land().delves().stream().min(Comparator.comparingDouble(d -> Math.hypot(d.step().x() - door.x, d.step().z() - door.z))).orElseThrow()));
        context.waitFor(m -> place.get() != null, 100);
        Delve d = place.get();
        go(door, 9);
        context.waitTicks(40);
        shoot(name + "-door");
        Vec3 end = under(c -> Crown.on(c, d.last().spots("lord").getFirst()));
        walk(under(c -> Crown.on(c, d.last().spots("way/in").getFirst())), end.add(0, 1, 0));
        rest(60);
        shoot(name + "-hall");
        walk(end.add(0, 0, 6), end.add(0, 1, 0));
        for (int i = 0; i < 90 && standing(h -> DelveDirector.isCleared(campaign(), d.place()) ? 1 : 0) == 0; i++) {
            Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(40), n -> n.isAlive() && n.isEnemy(player) && !n.isShielded())
                    .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), Math.max(20, n.getMaxHealth() / 10))));
            rest(8);
        }
        require("nobody guards " + mark + " any more", h -> DelveDirector.isCleared(campaign(), d.place()));
        rest(50);
        walk(end.add(0, 0, 4), end.add(0, 1, 0));
    }

    /** Holds a place against everybody who comes, however many times they do. */
    private void battle(String name, String id) {
        for (int i = 0; i < 30 && standing(h -> Raid.is(id) ? 1 : 0) == 0; i++) {
            rest(10);
        }
        require(id + " begins", h -> Raid.is(id));
        rest(30);
        shoot(name + "-ready");
        int wave = 0;
        for (int i = 0; i < 260 && standing(h -> Raid.is(id) ? 1 : 0) == 1; i++) {
            int now = standing(h -> Raid.wave());
            boolean near = standing(h -> Raid.foremost().map(o -> o.distanceTo(h.player().position()) < 12).orElse(false) ? 1 : 0) == 1;
            if (now > wave && near) {
                wave = now;
                for (int k = 0; k < 3; k++) {
                    Guide.onServer(context, (server, player) -> Raid.foremost().ifPresent(o -> turn(player, player.position(), o.add(0, 1.3, 0))));
                    rest(14);
                    shoot(name + "-wave-" + now + "-" + k);
                }
            }
            if (now == wave) {
                Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(110), n -> n.isAlive() && n.isEnemy(player))
                        .forEach(n -> n.hurtServer(player.level(), player.damageSources().playerAttack(player), Math.max(14, n.getMaxHealth() / 8))));
            }
            rest(10);
        }
        require(id + " is over", h -> !Raid.is(id));
        shoot(name + "-won");
        rest(20);
    }

    // ---- hands and eyes

    private static Campaign campaign() {
        return CampaignManager.campaign();
    }

    /** Carries goods and sees a traveller home: takes both notices off the board in town, buys what is asked for and gets paid. */
    private void work() {
        deed("coin 9000");
        go(townsman("innkeeper"), 2);
        context.waitTicks(40);
        // By now it may be night and the stalls are shut.
        Guide.onServer(context, (server, player) -> Guide.command(server, "time add " + Math.floorMod(2000 - player.level().getOverworldClockTime(), 24000L)));
        context.waitTicks(200);
        shoot("morning");
        talk(n -> n.role().id().equals("innkeeper"));
        say("Is there work");
        say("I'll have a look");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(6);
        List<String> notices = context.computeOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).stream().map(l -> l.getMessage().getString()).toList());
        for (int i = 0; i < notices.size(); i++) {
            pick(notices.get(i));
            shoot("board-" + i);
        }
        Guide.press(context, "dynasty.counter.do.accept");
        context.waitTicks(16);
        close();
        require("work taken from the board is in the journal", h -> Known.world().works().size() == 1);
        // What a board offers changes every few days; these two are for the rest of the chapter.
        Guide.onServer(context, (server, player) -> {
            Hero h = Heroes.of(player);
            List.copyOf(h.saga().contracts()).forEach(h.saga()::close);
        });
        accept(w -> w.kind() == Contract.Kind.DELIVER);
        accept(w -> w.kind() == Contract.Kind.ESCORT);
        context.waitTicks(30);
        AtomicReference<Contract> goods = new AtomicReference<>();
        AtomicReference<Contract> guest = new AtomicReference<>();
        AtomicReference<String> name = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            List<Contract> taken = Heroes.of(player).saga().contracts();
            goods.set(taken.stream().filter(c -> c.kind() == Contract.Kind.DELIVER).findFirst().orElseThrow());
            guest.set(taken.stream().filter(c -> c.kind() == Contract.Kind.ESCORT).findFirst().orElseThrow());
            name.set("dynasty.good." + DynastyId.parse(goods.get().good()).path());
        });
        context.waitFor(m -> name.get() != null, 100);
        // Whoever goes to the end of the road with empty hands is told what is missing, and the compass leads to a merchant.
        require("one knows that the goods are still to be bought", h -> Known.world().works().stream().anyMatch(w -> w.step().key().equals("dynasty.work.buy.text"))
                && Known.world().marks().stream().anyMatch(m -> m.label().key().equals("dynasty.work.buy")));
        shoot("goods-to-buy");
        context.getInput().pressKey(InputConstants.KEY_J);
        context.waitTicks(20);
        shoot("goods-journal");
        close();
        Guide.onServer(context, (server, player) -> {
            Vec3 at = Footing.on(player.level(), Townsfolk.paymaster(CampaignManager.campaign(), new SettlementId(goods.get().payer())).at());
            player.teleportTo(server.overworld(), at.x, at.y, at.z, Set.of(), 180, 5, true);
        });
        context.waitTicks(120);
        talk(n -> List.of("innkeeper", "reeve", "captain").contains(n.role().id()));
        context.waitTicks(60);
        shoot("goods-awaited");
        say("I still owe you|I'll fetch it");
        context.waitTicks(40);
        shoot("goods-owed");
        if (context.computeOnClient(m -> m.gui.screen() instanceof TalkScreen)) {
            say("I'll fetch it");
        }
        go(townsman("merchant"), 2);
        talk(n -> n.role().id().equals("merchant"));
        say("Let's trade");
        say("Let me see");
        context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 60);
        context.waitTicks(6);
        pick(context.computeOnClient(m -> Component.translatable(name.get()).getString()));
        shoot("goods-wanted");
        for (int i = 0; i < goods.get().units(); i++) {
            context.runOnClient(m -> Guide.widgets(m.gui.screen(), OakButton.class).stream()
                    .filter(b -> b.getMessage().getString().equals(Component.translatable("dynasty.counter.buy.count", 1).getString())).findFirst().orElseThrow().onPress(null));
            context.waitTicks(8);
        }
        shoot("goods-bought");
        close();
        // The compass is told once a second.
        context.waitTicks(40);
        require("the compass goes on to whoever waits for the goods", h -> Known.world().marks().stream().noneMatch(m -> m.label().key().equals("dynasty.work.buy")));
        for (Contract c : List.of(goods.get(), guest.get())) {
            deliver(c);
        }
    }

    /** Takes such work from whatever board has it, the nearest first. */
    private Contract accept(Predicate<Contract> which) {
        AtomicReference<Contract> out = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            Hero h = Heroes.of(player);
            var map = h.campaign().sim().map();
            Contract w = map.sites().stream().filter(s -> !h.campaign().sim().state().settlements().get(s.id()).ruined())
                    .sorted(Comparator.comparingDouble(s -> Math.hypot(s.x() - player.getX(), s.z() - player.getZ())))
                    .flatMap(s -> Answers.board(h, s.id()).stream()).filter(x -> !h.saga().took(x.id())).filter(which).findFirst().orElseThrow();
            h.saga().accept(w);
            out.set(w);
        });
        context.waitFor(m -> out.get() != null, 200);
        return out.get();
    }

    /** One of every kind of work that takes place in the world, as whoever took it from a board meets it. */
    private void jobs() {
        Guide.onServer(context, (server, player) -> List.copyOf(Heroes.of(player).saga().contracts()).forEach(Heroes.of(player).saga()::close));
        day(6000);
        Contract w = near(Contract.Kind.BOUNTY, x -> true);
        clear();
        await(w, n -> n.isOpen());
        shoot("jobs-bounty-yields");
        talk(n -> n.purpose() instanceof Hired && n.isOpen());
        context.waitTicks(40);
        shoot("jobs-bounty-talk");
        say("You're coming with me");
        finish(w);

        w = near(Contract.Kind.RESCUE, x -> true);
        clear();
        context.waitTicks(20);
        talk(n -> n.purpose() instanceof Hired && n.isOpen());
        shut();
        shoot("jobs-rescue-tied");
        talk(n -> n.purpose() instanceof Hired && n.isOpen());
        context.waitTicks(60);
        shoot("jobs-rescue-talk");
        say("Cut the ropes");
        context.waitTicks(20);
        shut();
        context.waitTicks(40);
        shoot("jobs-rescue-free");
        context.getInput().pressKey(InputConstants.KEY_J);
        context.waitTicks(20);
        shoot("jobs-journal");
        shut();
        finish(w);

        w = near(Contract.Kind.HUNT, x -> true);
        context.waitTicks(30);
        shoot("jobs-hunt-close");
        finish(w);

        w = near(Contract.Kind.SEARCH, x -> x.band() == 0);
        look(Keepsake.class, k -> k.topic().equals("found"));
        shoot("jobs-search-found");
        use();
        context.waitTicks(40);
        shoot("jobs-search-talk");
        say("to bring it back");
        shut();
        finish(w);

        w = near(Contract.Kind.FORAGE, x -> true);
        look(Keepsake.class, k -> k.topic().isEmpty());
        shoot("jobs-forage-found");
        use();
        context.waitTicks(20);
        Contract forage = w;
        require("what is picked is counted", h -> h.saga().contracts().stream().anyMatch(x -> x.id().equals(forage.id()) && x.left() == x.units() - 1));
        shoot("jobs-forage-picked");
        finish(w);

        w = accept(x -> x.kind() == Contract.Kind.LETTER);
        AtomicReference<Integer> slot = new AtomicReference<>();
        Contract letter = w;
        Guide.onServer(context, (server, player) -> {
            var a = Townsfolk.addressee(campaign(), new SettlementId(letter.to()), letter.id().hashCode());
            player.teleportTo(server.overworld(), a.at().x() + 1.5, a.at().y() + 0.1, a.at().z() + 0.5, Set.of(), 90, 5, true);
            slot.set(a.slot());
        });
        context.waitTicks(120);
        talk(n -> n.purpose() instanceof Townsfolk.Neighbour b && b.who().slot() == slot.get() && b.home().info().site().id().value() == letter.to());
        context.waitTicks(60);
        shoot("jobs-letter");
        say("Hand over the letter");
        context.waitTicks(50);
        shoot("jobs-letter-paid");
        shut();
        require("a letter is paid by whoever gets it", h -> h.saga().contracts().stream().noneMatch(x -> x.id().equals(letter.id())));

        w = accept(x -> x.kind() == Contract.Kind.WATCH);
        Contract watch = w;
        Guide.onServer(context, (server, player) -> {
            Vec3 at = Footing.on(player.level(), Townsfolk.paymaster(campaign(), new SettlementId(watch.from())).at());
            player.teleportTo(server.overworld(), at.x, at.y, at.z, Set.of(), 180, 5, true);
        });
        context.waitTicks(120);
        talk(n -> List.of("innkeeper", "reeve", "captain").contains(n.role().id()));
        context.waitTicks(40);
        shoot("jobs-watch-day");
        say("Wake me when");
        context.waitTicks(20);
        shoot("jobs-watch-dusk");
        context.waitTicks(60);
        shut();
        require("it is night after dozing off", h -> h.campaign().isNight());
        for (int i = 0; i < 60 && standing(h -> Worksites.isRaided(h, watch) ? 1 : 0) == 0; i++) {
            context.waitTicks(20);
        }
        shoot("jobs-watch-horn");
        context.waitTicks(60);
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(60), n -> n.purpose() instanceof Hired).stream()
                .min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(n -> face(player, n)));
        context.waitTicks(6);
        shoot("jobs-watch-raid");
        finish(w);
        day(6000);
    }

    private void shut() {
        if (context.computeOnClient(m -> m.gui.screen() != null)) {
            close();
        }
    }

    private void day(int tick) {
        Guide.onServer(context, (server, player) -> Guide.command(server, "time set " + tick));
        context.waitTicks(10);
    }

    /** Takes such work and goes to where it is to be done, close enough to see it. */
    private Contract near(Contract.Kind kind, Predicate<Contract> which) {
        Contract w = accept(x -> x.kind() == kind && which.test(x));
        String name = "jobs-" + kind.key();
        Guide.onServer(context, (server, player) -> {
            Vec3 at = Vec3.atBottomCenterOf(Worksites.place(campaign(), w));
            Vec3 from = floor(player, at.add(0, 0, 14));
            turn(player, from, at.add(0, 1, 0));
            player.setHealth(player.getMaxHealth());
        });
        context.waitTicks(110);
        shoot(name + "-far");
        Guide.onServer(context, (server, player) -> {
            Vec3 at = floor(player, Vec3.atBottomCenterOf(Worksites.place(campaign(), w)));
            turn(player, floor(player, at.add(2, 0, 7)), at.add(0, 0.8, 0));
        });
        context.waitTicks(6);
        shoot(name + "-near");
        System.out.printf("[tour] job %s: %s at %s, %d pence%n", w.id(), w.tale(), Worksites.place(campaign(), w), w.pay());
        return w;
    }

    private static Vec3 floor(ServerPlayer player, Vec3 at) {
        return Vec3.atBottomCenterOf(Footing.ground(player.level(), (int) Math.floor(at.x), (int) Math.floor(at.z)));
    }

    private void await(Contract w, Predicate<HumanoidNpc> how) {
        for (int i = 0; i < 40; i++) {
            if (standing(h -> Worksites.person(h, w) != null && how.test(Worksites.person(h, w)) ? 1 : 0) == 1) {
                context.waitTicks(20);
                return;
            }
            clear();
        }
        throw new AssertionError("Nobody of " + w.id() + " gives up");
    }

    /** Leaves some work behind, done or not. */
    private void finish(Contract w) {
        shut();
        Guide.onServer(context, (server, player) -> {
            Hero h = Heroes.of(player);
            h.saga().contracts().stream().filter(x -> x.id().equals(w.id())).findFirst().ifPresent(h.saga()::close);
            player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(60), n -> n.purpose() instanceof Hired).forEach(Entity::discard);
        });
        context.waitTicks(10);
    }

    private void deliver(Contract c) {
        Guide.onServer(context, (server, player) -> {
            // Straight to whoever pays, as the compass would lead.
            Vec3 at = Footing.on(player.level(), Townsfolk.paymaster(CampaignManager.campaign(), new SettlementId(c.payer())).at());
            player.teleportTo(server.overworld(), at.x, at.y, at.z, Set.of(), 180, 5, true);
        });
        context.waitTicks(120);
        shoot("arrived-" + c.kind().name().toLowerCase(java.util.Locale.ROOT));
        talk(n -> List.of("innkeeper", "reeve", "captain").contains(n.role().id()));
        context.waitTicks(40);
        shoot("paid-" + c.kind().name().toLowerCase(java.util.Locale.ROOT));
        close();
        AtomicReference<Boolean> paid = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> paid.set(Heroes.of(player).saga().contracts().stream().noneMatch(o -> o.id().equals(c.id()))));
        context.waitFor(m -> paid.get() != null, 100);
        if (!paid.get()) {
            throw new AssertionError(c.id() + " was not paid; ready: " + c.isReady());
        }
        System.out.printf("[tour] %s to settlement %d: paid %d pence%n", c.kind(), c.to(), c.pay());
    }

    /** Clicks the line of a counter that has these words in it. */
    private void pick(String words) {
        context.runOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).stream().filter(a -> a.getMessage().getString().contains(words)).findFirst()
                .orElseThrow(() -> new AssertionError("No line with " + words)).onPress(null));
        context.waitTicks(4);
    }

    private Vec3 campaignMark(String mark) {
        // Client and server take turns in a test, so neither may wait for the other.
        AtomicReference<Vec3> at = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> at.set(Marks.where(campaign(), mark)));
        context.waitFor(m -> at.get() != null, 100);
        return at.get();
    }

    /** Where somebody with this trade is in the town just now. Towns are wide, and nobody appears who is further off than one can see. */
    private Vec3 townsman(String role) {
        AtomicReference<Vec3> at = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            Campaign c = campaign();
            var plan = c.plan(c.homeland().town());
            var who = c.folk(plan).stream().filter(r -> r.role().equals(role)).findFirst().orElseThrow();
            at.set(Footing.on(server.overworld(), Townsfolk.whereabouts(c, plan, who).spot()));
        });
        context.waitFor(m -> at.get() != null, 100);
        return at.get();
    }

    /** The first seat or bench in some building of the town; whoever waits in one only comes in once somebody is near. */
    private Vec3 seat(String building) {
        AtomicReference<Vec3> at = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> {
            var plan = campaign().plan(campaign().homeland().town());
            var piece = plan.pieces().stream().filter(p -> p.blueprint().id().contains(building)).findFirst().orElseThrow();
            var spot = piece.spot(piece.blueprint().anchors().stream().filter(a -> List.of("seat", "bench").contains(a.kind())).findFirst().orElseThrow());
            at.set(new Vec3(spot.x() + 0.5, spot.y(), spot.z() + 0.5));
        });
        context.waitFor(m -> at.get() != null, 100);
        return at.get();
    }

    private void deed(String deed) {
        Guide.onServer(context, (server, player) -> server.getCommands().performPrefixedCommand(player.createCommandSourceStack()
                .withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER), "dynasty tell " + deed));
        context.waitTicks(5);
    }

    /** Goes near a place and looks at it. */
    private void go(Vec3 at, double away) {
        Guide.onServer(context, (server, player) -> player.teleportTo(server.overworld(), at.x, at.y + 0.1, at.z + away, Set.of(), 180, 5, true));
        context.waitTicks(50);
    }

    /** Walks up to somebody and speaks to them; whoever is still on the way to their counter gets a moment. */
    private void talk(Predicate<HumanoidNpc> who) {
        AtomicReference<Boolean> there = new AtomicReference<>(false);
        for (int i = 0; i < 40 && !there.get(); i++) {
            // A place just reached fills with its people little by little.
            Guide.onServer(context, (server, player) -> there.set(!player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(130), who).isEmpty()));
            context.waitTicks(20);
        }
        for (int i = 0; ; i++) {
            look(HumanoidNpc.class, who);
            use();
            context.waitTicks(14);
            if (context.computeOnClient(m -> m.gui.screen() instanceof TalkScreen)) {
                if (isWith(who)) {
                    return;
                }
                // One of the company has stepped in between.
                close();
            }
            if (i % 6 == 5) {
                // Too narrow here for everybody who follows: out into the open, where they spread.
                Guide.onServer(context, (server, player) -> {
                    boolean own = player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(130), who).stream()
                            .anyMatch(n -> Campaign.rules().companions().containsKey(n.role().id()) && Heroes.of(player).value("companion:" + n.role().id()) > 0);
                    if (own) {
                        Vec3 to = glade(player, 5);
                        player.teleportTo(to.x, to.y, to.z);
                    }
                });
                context.waitTicks(60);
            }
            if (i == 12) {
                AtomicReference<String> found = new AtomicReference<>();
                Guide.onServer(context, (server, player) -> found.set(player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(4)).stream()
                        .map(n -> n.role().id() + " '" + n.pastime() + "' " + n.rest() + " " + n.position() + (who.test(n) ? " '" + n.purpose().talk(n, player) + "' with " + n.partner() : "")).toList()
                        + " at " + player.level().getOverworldClockTime() % 24000 + ", player at " + player.position() + ", looking for "
                        + player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(130), who).stream().map(n -> n.role().id() + " at " + n.position()).toList()));
                context.waitFor(m -> found.get() != null, 100);
                throw new AssertionError("Nobody answers: " + found.get());
            }
            context.waitTicks(50);
        }
    }

    /** Whether the open conversation is with somebody like that, or with nobody in particular. */
    private boolean isWith(Predicate<HumanoidNpc> who) {
        int id = context.computeOnClient(m -> {
            Entity partner = TalkScreen.partner(m);
            return partner == null ? -1 : partner.getId();
        });
        AtomicReference<Boolean> right = new AtomicReference<>();
        Guide.onServer(context, (server, player) -> right.set(id < 0 || player.level().getEntity(id) instanceof HumanoidNpc n && who.test(n)));
        context.waitFor(m -> right.get() != null, 100);
        return right.get();
    }

    private <T extends Entity> void look(Class<T> type, Predicate<T> which) {
        // Things and people come in when the place they belong to has woken.
        for (int i = 0; standing(h -> h.player().level().getEntitiesOfClass(type, h.player().getBoundingBox().inflate(130), which).isEmpty() ? 0 : 1) == 0; i++) {
            if (i == 20) {
                AtomicReference<String> state = new AtomicReference<>();
                Guide.onServer(context, (server, player) -> state.set("health " + player.getHealth() + ", hurt last by " + player.getLastDamageSource()
                        + ", in a wall: " + player.isInWall() + ", at " + player.position()));
                context.waitFor(m -> state.get() != null, 100);
                throw new AssertionError("Nobody to look at; " + state.get());
            }
            context.waitTicks(10);
        }
        Guide.onServer(context, (server, player) -> {
            T e = player.level().getEntitiesOfClass(type, player.getBoundingBox().inflate(130), which).stream()
                    .min(Comparator.comparingDouble(player::distanceToSqr)).orElseThrow(() -> new AssertionError("Nobody to look at near " + player.position()));
            face(player, e);
            if (e instanceof Keepsake || player.distanceTo(e) > 3 || !clear(player, player.position(), e)) {
                // Things lie on tables, people sleep in bunks and stand beside tents, with little room around any of them.
                aside(player, e);
            }
        });
        context.waitTicks(8);
        // Once more from wherever the feet have found ground.
        Guide.onServer(context, (server, player) -> player.level().getEntitiesOfClass(type, player.getBoundingBox().inflate(130), which).stream()
                .min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(e -> turn(player, player.position(), e)));
        context.waitTicks(4);
    }

    /** Steps around until nothing and nobody stands between the player and a thing. */
    private static void aside(ServerPlayer player, Entity thing) {
        for (int i = 0; i < 64; i++) {
            double away = i % 32 < 16 ? 1.7 : 2.4;
            // Up onto the verge, where someone stands on a sunken path.
            Vec3 at = thing.position().add(Math.cos(i * Math.PI / 8) * away, i < 32 ? 0 : 0.6, Math.sin(i * Math.PI / 8) * away);
            if (clear(player, at, thing)) {
                turn(player, at, thing);
                return;
            }
        }
    }

    /** Whether there is room to stand somewhere and a free view of a thing from there. */
    private static boolean clear(ServerPlayer player, Vec3 at, Entity thing) {
        Vec3 to = thing.getBoundingBox().getCenter();
        Vec3 eye = at.add(0, player.getEyeHeight(), 0);
        // A hearth has room to stand in, but not for long.
        return player.level().getBlockStates(player.getDimensions(player.getPose()).makeBoundingBox(at)).noneMatch(b -> b.is(net.minecraft.tags.BlockTags.CAMPFIRES) || b.is(net.minecraft.tags.BlockTags.FIRE))
                && player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(at).deflate(0.05))
                && player.level().clip(new ClipContext(eye, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS
                && player.level().getEntitiesOfClass(HumanoidNpc.class, player.getBoundingBox().inflate(5), n -> n != thing
                        && (n.getBoundingBox().inflate(0.4).clip(eye, to).isPresent() || n.getBoundingBox().inflate(0.3).contains(eye))).isEmpty();
    }

    private static void face(ServerPlayer player, Entity e) {
        Vec3 from = e.position().add(e.getLookAngle().multiply(1, 0, 1).normalize().scale(2));
        // Nobody walks into a wall to be polite, nor through one and out of the house.
        boolean free = player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(from).deflate(0.05))
                && player.level().clip(new ClipContext(from.add(0, player.getEyeHeight(), 0), e.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                        .getType() == HitResult.Type.MISS;
        turn(player, free ? from : player.position(), e);
    }

    private static void turn(ServerPlayer player, Vec3 from, Entity e) {
        turn(player, from, e.getBoundingBox().getCenter().add(0, e instanceof HumanoidNpc ? 0.5 : 0, 0));
    }

    private static void turn(ServerPlayer player, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from.x, from.y + player.getEyeHeight(), from.z);
        player.teleportTo(player.level(), from.x, from.y, from.z, Set.of(), (float) Math.toDegrees(Math.atan2(-d.x, d.z)),
                (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))), true);
    }

    private void use() {
        context.getInput().pressKey(o -> o.keyUse);
        context.waitTicks(6);
    }

    /** Hears somebody out and gives the answer with these words in it. */
    private void say(String words) {
        context.waitFor(m -> m.gui.screen() instanceof TalkScreen, 100);
        for (int i = 0; i < 40; i++) {
            Integer at = context.computeOnClient(m -> {
                List<Area> open = m.gui.screen() == null ? List.of() : Guide.widgets(m.gui.screen(), Area.class);
                for (int k = 0; k < open.size(); k++) {
                    String line = open.get(k).getMessage().getString();
                    if (Arrays.stream(words.split("\\|")).anyMatch(line::contains)) {
                        return k;
                    }
                }
                return -1;
            });
            if (at >= 0) {
                context.getInput().pressKey(InputConstants.KEY_1 + at);
                context.waitTicks(6);
                return;
            }
            context.getInput().pressKey(InputConstants.KEY_SPACE);
            context.waitTicks(4);
        }
        String heard = context.computeOnClient(m -> m.gui.screen() == null ? "nothing" : Guide.widgets(m.gui.screen(), Area.class).stream().map(a -> a.getMessage().getString()).toList().toString());
        throw new AssertionError("Could not say \"" + words + "\", only " + heard);
    }

    private void shoot(String name) {
        if (FAST && !name.matches(System.getProperty("tour.pictures", ""))) {
            return;
        }
        context.takeScreenshot(TestScreenshotOptions.of(name.matches("m(5|6|7|9|10)-.*|gear-.*") ? name : "m4-" + name).withSize(Guide.WIDTH, Guide.HEIGHT).disableCounterPrefix());
    }
}
