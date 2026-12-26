package dev.dynasty.mod.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.dynasty.combat.Grade;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.client.campaign.NewCampaignScreen;
import dev.dynasty.mod.client.hud.BattleHud;
import dev.dynasty.mod.client.hud.Hints;
import dev.dynasty.mod.client.hud.Notices;
import dev.dynasty.mod.client.hud.Orders;
import dev.dynasty.mod.client.hud.Overlay;
import dev.dynasty.mod.client.hud.Wheel;
import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.prefs.Prefs;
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
import dev.dynasty.mod.client.screen.SettingsScreen;
import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.TextField;
import dev.dynasty.mod.entity.DynastyEntities;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.News;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.chronicle.Stash;
import dev.dynasty.rpg.company.Mount;
import dev.dynasty.strategy.holding.Boon;
import dev.dynasty.strategy.holding.Boons;
import dev.dynasty.strategy.holding.BuildingType;
import dev.dynasty.strategy.holding.HoldingRules;
import dev.dynasty.strategy.worldgen.SettlementType;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;

/**
 * Opens every screen of the game on screens of several sizes, filled with the longest names and highest numbers there can
 * be, and lets {@link Ledger} look for words that touch something they should not. {@code -Dtour.fast=true} takes pictures
 * only of what is wrong, {@code -Dtour.widths=854} looks at windows of that width alone, and {@code -Dtour.only=display}
 * only at what is on the screen while one walks about and fights ({@code counters}, {@code book} and {@code holding} at those).
 */
public final class ScreensTour implements FabricClientGameTest {
    private static final boolean FAST = Boolean.getBoolean("tour.fast");
    /**
     * Sizes of the window at a scale of 2. The first is what a wide screen of any size leaves at the largest scale, the
     * second is full HD at a scale of 4, the third the same at 3.
     */
    private static final int[][] SIZES = {{854, 480}, {960, 540}, {1280, 720}};

    private static final String LORD = "Wilhelmina of Wolframshausen";
    private static final String TOWN = "Wolframshausen";
    private static final String CROWN = "Margravate of Wolframshausen";

    private final Set<String> troubles = new TreeSet<>();
    private ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext c) {
        if (!Guide.wants("screens")) {
            Guide.finish(c);
            return;
        }
        context = c;
        quiet();
        context.runOnClient(m -> {
            m.options.guiScale().set(2);
            m.options.renderDistance().set(4);
            m.gui.setScreen(new DynastyTitleScreen());
        });
        sizes("title", () -> { });
        Guide.press(context, "dynasty.menu.new_campaign");
        context.waitFor(m -> m.gui.screen() instanceof NewCampaignScreen);
        context.runOnClient(m -> {
            List<TextField> fields = Guide.widgets(m.gui.screen(), TextField.class);
            fields.get(0).setValue("The Margravine of Wolframshausen");
            fields.get(1).setValue(System.getProperty("tour.seed", "3"));
        });
        sizes("new-campaign", () -> { });
        Guide.press(context, "dynasty.new_campaign.begin");
        context.waitFor(m -> m.gui.screen() instanceof CreationScreen, 6000);
        context.runOnClient(m -> Guide.widgets(m.gui.screen(), TextField.class).getFirst().setValue("Wilhelmina Wolframsdottir".substring(0, 24)));
        int pasts = context.computeOnClient(m -> Campaign.rules().backgrounds().size());
        int peoples = context.computeOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).size()) - pasts;
        sizes("creation", () -> {
            for (int i = 0; i < peoples + pasts; i++) {
                press(i);
                look("creation-" + i);
            }
        });
        Guide.create(context);
        sizes("creation-looks", () -> { });
        Guide.press(context, "dynasty.creation.begin");
        context.waitFor(m -> m.gui.screen() == null, 200);
        context.waitTicks(200);
        provide();
        sizes("", this::every);
        // Last of all, because once advice is given again it goes on for a while.
        sizes("", () -> {
            context.runOnClient(m -> Hints.again());
            look("display-hint", 50);
        });
        context.runOnClient(m -> m.disconnectFromWorld(Component.empty()));
        context.waitFor(m -> m.getSingleplayerServer() == null && CampaignManager.simulation().isEmpty(), 400);
        context.waitTicks(2);
        Guide.finish(context);
        troubles.forEach(t -> System.out.println("[screens] " + t));
        // With tools/lang/pseudo.py: whatever stands in here in plain English has been forgotten.
        try {
            Files.write(FabricLoader.getInstance().getGameDir().resolve("said.txt"), Ledger.said().stream().map(l -> l.replace('\n', ' ')).toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (!troubles.isEmpty()) {
            throw new AssertionError(troubles.size() + " places where words touch something, the first: " + troubles.iterator().next());
        }
    }

    /** Pretends that all advice was given before, or it would come up between the pictures. Has to happen before the display is first drawn. */
    private static void quiet() {
        try (InputStream in = ScreensTour.class.getResourceAsStream("/assets/dynasty/lang/en_us.json")) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Files.write(FabricLoader.getInstance().getConfigDir().resolve("dynasty_hints.txt"),
                    Pattern.compile("\"dynasty\\.hint\\.([a-z_]+)\"").matcher(text).results().map(r -> r.group(1)).toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- looking

    private int[] size = SIZES[0];

    private void sizes(String name, Runnable more) {
        for (int[] s : SIZES) {
            if (!Set.of(System.getProperty("tour.widths", "" + s[0]).split(",")).contains(s[0] + "")) {
                continue;
            }
            size = s;
            context.getInput().resizeWindow(s[0], s[1]);
            context.waitTicks(3);
            if (!name.isEmpty()) {
                look(name);
            }
            more.run();
        }
    }

    private void look(String name) {
        look(name, 2);
    }

    private void look(String name, int ticks) {
        context.waitTicks(ticks);
        Set<String> found = troubles();
        if (found.stream().anyMatch(t -> t.endsWith(" leaves the screen"))) {
            // Some things slide in and out. What is meant to stay has arrived by now.
            context.waitTicks(15);
            found = troubles();
        }
        String at = size[0] / 2 + "x" + size[1] / 2 + "-" + name;
        found.forEach(t -> troubles.add(at + ": " + t));
        if (!FAST || !found.isEmpty()) {
            context.takeScreenshot(TestScreenshotOptions.of("screens-" + at).disableCounterPrefix());
        }
    }

    private Set<String> troubles() {
        return context.computeOnClient(m -> Ledger.troubles(m.getWindow().getGuiScaledWidth(), m.getWindow().getGuiScaledHeight()));
    }

    private void show(String name, Supplier<Screen> screen) {
        context.runOnClient(m -> m.gui.setScreen(screen.get()));
        look(name, 3);
    }

    private void press(int area) {
        context.runOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).get(area).onPress(null));
    }

    /** As if the server had said it. */
    private void hear(Record news) {
        context.runOnClient(m -> {
            try {
                Method hear = Known.class.getDeclaredMethod("hear", Minecraft.class, News.class);
                hear.setAccessible(true);
                hear.invoke(null, m, new News(news.getClass().getSimpleName().toLowerCase(Locale.ROOT), Topics.GSON.toJson(news)));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    // ---- what there is to see

    /** Somebody who has everything, and much of it. */
    private void provide() {
        Guide.onServer(context, (server, player) -> {
            Hero h = Heroes.of(player);
            var saga = h.saga();
            Campaign.rules().companions().forEach((id, p) -> saga.company().join(id, p.name(), 0));
            Campaign.rules().troops().values().stream().limit(8).forEach(t -> saga.company().hire(t, "Wilhelmina", 0, 0, h.sheet(), 12));
            Campaign.rules().spells().keySet().forEach(h.sheet()::learn);
            for (Skill s : Skill.values()) {
                h.sheet().practise(s, 3000);
            }
            for (Attribute a : Attribute.values()) {
                h.sheet().raise(a);
            }
            h.sheet().renown(1234);
            h.coin(12_345_678);
            saga.standing().honour(-100);
            saga.standing().influence(1234);
            saga.horse(new Mount("destrier", 0, "Nightshade"));
            Campaign.rules().goods().keySet().forEach(g -> saga.load(g, 128));
            for (int i = 0; i < 9; i++) {
                saga.chronicle().keep(new Stash(100_000 + i, 70, -100_000, TOWN, i % 2 == 0,
                        IntStream.range(0, 14).mapToObj(n -> new Stash.Thing("minecraft:cobblestone", Grade.values()[0].ordinal(), "", 1000 + n)).toList()));
            }
            Campaign.rules().quests().values().forEach(q -> saga.quests().start(q));
            var town = CampaignManager.campaign().land().plans().stream().filter(p -> !p.info().ruined() && p.info().site().type() == SettlementType.TOWN).findFirst().orElseThrow().info().site();
            player.teleportTo(server.overworld(), town.x() + 0.5, town.groundY() + 1, town.z() + 0.5, Set.of(), 0, 0, true);
        });
        context.waitTicks(100);
    }

    private void deed(String deed) {
        Guide.onServer(context, (server, player) -> perform(player, deed));
        context.waitTicks(4);
    }

    private static void perform(ServerPlayer player, String deed) {
        player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack()
                .withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER), "dynasty tell " + deed);
    }

    private void every() {
        switch (System.getProperty("tour.only", "")) {
            case "counters" -> counters();
            case "book" -> book();
            case "holding" -> holding();
            case "display" -> display();
            default -> everything();
        }
    }

    private void everything() {
        // Notices of what was just given have gone by the time the display is looked at.
        counters();
        book();
        holding();
        talk();
        show("defeat", () -> new DefeatScreen(false));
        look("defeat-shown", 30);
        show("defeat-last", () -> new DefeatScreen(true));
        look("defeat-last-shown", 30);
        show("pause", PauseMenu::new);
        settings();
        show("load", () -> new LoadScreen(new PauseMenu()));
        look("load-listed", 20);
        context.setScreen(() -> null);
        display();
    }

    /** The settings with every choice of every one of them, and what differs elsewhere when they are changed. */
    private void settings() {
        for (Pref.Page page : Pref.Page.values()) {
            context.runOnClient(m -> SettingsScreen.turn(page));
            show("settings-" + page.name().toLowerCase(Locale.ROOT), () -> new SettingsScreen(new PauseMenu()));
        }
        int most = Arrays.stream(Pref.values()).mapToInt(p -> p.choices().size()).max().orElse(0);
        for (int i = 0; i < most; i++) {
            int nth = i;
            context.runOnClient(m -> Arrays.stream(Pref.values()).forEach(p -> Prefs.set(p, p.choices().get(Math.min(nth, p.choices().size() - 1)))));
            for (Pref.Page page : Pref.Page.values()) {
                context.runOnClient(m -> SettingsScreen.turn(page));
                show("settings-" + page.name().toLowerCase(Locale.ROOT) + "-" + i, () -> new SettingsScreen(new PauseMenu()));
            }
        }
        context.runOnClient(m -> Arrays.stream(Pref.values()).forEach(p -> Prefs.set(p, p.normal())));
    }

    private void counters() {
        List<String> open = new ArrayList<>(List.of("trade", "forge", "enchant", "hire", "board"));
        open.addAll(context.computeOnClient(m -> Campaign.rules().shops().keySet().stream().map(s -> "shop " + s).toList()));
        for (String deed : open) {
            deed(deed);
            context.waitFor(m -> m.gui.screen() instanceof CounterScreen, 100);
            rows("counter-" + deed.replace(' ', '-').replace('/', '-'));
        }
        // The dearest market there can be, and a cheap one with next to nothing.
        for (long price : new long[] {15_099, 87}) {
            List<Topics.Row> rows = context.computeOnClient(m -> Campaign.rules().goods().keySet().stream().map(g -> new Topics.Row(g, Line.of("dynasty.good." + g),
                    Line.of("dynasty.work.wanted", Line.plain("12 barrels of ale").nested(), TOWN), 999, price, price * 4 / 5, price > 100 ? 200 : 40, true)).toList());
            hear(new Topics.Counter("market", Line.of("dynasty.counter.market", TOWN), rows));
            look("counter-market-" + price);
            context.setScreen(() -> null);
        }
        List<Topics.Row> jobs = IntStream.range(0, 7).mapToObj(i -> new Topics.Row("work" + i, Line.plain("Bring twelve bales of cloth from here to " + TOWN),
                Line.plain("The reeve of " + TOWN + " waits for twelve bales of cloth, and wants them within nine days. You have to buy them yourself, in a market where they are cheap."),
                1, 0, 12_399, 100, true)).toList();
        for (String shop : context.computeOnClient(m -> List.copyOf(Campaign.rules().shops().keySet()))) {
            hear(new Topics.Counter("shop/" + shop, Line.of("dynasty.counter.shop." + shop, TOWN), List.of()));
            look("counter-empty-" + shop);
            context.setScreen(() -> null);
        }
        hear(new Topics.Counter("board", Line.of("dynasty.counter.board", TOWN), jobs));
        look("counter-board-long");
        context.setScreen(() -> null);
    }

    private void rows(String name) {
        int rows = context.computeOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).size());
        look(name);
        for (int i = 1; i < rows; i++) {
            press(i);
            look(name + "-" + i, 1);
        }
        context.setScreen(() -> null);
        context.waitTicks(2);
    }

    /** The books of a town with everything in them, and whatever can come before its lord. */
    private void holding() {
        HoldingRules rules = context.computeOnClient(m -> CampaignManager.campaign().sim().stewardship().rules());
        hear(books(rules, null));
        for (String page : List.of("state", "orders", "stores", "governor", "build", "houses")) {
            leaf("dynasty.holding.page." + page);
            look("holding-" + page);
            if (page.equals("build") || page.equals("houses")) {
                for (String id : rules.buildings().keySet()) {
                    leaf("dynasty.building." + id);
                    look("holding-" + page + "-" + id, 1);
                }
            }
        }
        for (String id : rules.matters().keySet()) {
            hear(books(rules, id));
            leaf("dynasty.holding.page.matter");
            look("holding-matter-" + id, 1);
        }
        context.setScreen(() -> null);
    }

    /** Presses the line with these words, turning the wheel until it can be seen. */
    private void leaf(String key) {
        String words = Component.translatable(key).getString();
        for (int i = 0; i < 24; i++) {
            int down = i < 12 ? 1 : -1;
            if (context.computeOnClient(m -> {
                var at = Guide.widgets(m.gui.screen(), Area.class).stream().filter(a -> a.getMessage().getString().equals(words)).findFirst();
                at.ifPresentOrElse(a -> a.onPress(null), () -> m.gui.screen().mouseScrolled(0, 0, 0, -down));
                return at.isPresent();
            })) {
                return;
            }
        }
        throw new AssertionError("No line " + words);
    }

    private static Topics.Holding books(HoldingRules rules, String matter) {
        Map<String, Double> all = effects(new Boons(Arrays.stream(Boon.values()).collect(java.util.stream.Collectors.toMap(b -> b, b -> b.isShare() ? -0.125 : 12.5))));
        List<Topics.Order> orders = rules.policies().entrySet().stream().map(e -> new Topics.Order(e.getKey().key(), true, e.getValue().price() > 0 ? 12_345 : 0, effects(e.getValue().boons()))).toList();
        List<Topics.Official> officials = IntStream.range(0, 9).mapToObj(i -> new Topics.Official("lord:" + i, LORD, Line.of("dynasty.holding.lord", 100),
                Map.of("martial", 20, "stewardship", 20, "diplomacy", 20, "learning", 20), all)).toList();
        List<Topics.House> houses = new ArrayList<>();
        List<Topics.Project> projects = new ArrayList<>();
        for (BuildingType t : rules.buildings().values()) {
            int n = houses.size();
            houses.add(new Topics.House(n, t.id(), n % 3 == 0 ? "raising" : n % 3 == 1 ? "broken" : "standing", n % 2 == 1, 88, 143, 0, 0, n % 3 == 1 ? t.needs() : Map.of()));
            Map<String, Integer> goods = new java.util.TreeMap<>();
            t.goods().forEach((g, many) -> goods.put(g, many * 4));
            List<Topics.Crew> crews = List.of(new Topics.Crew(2, 123_456, 555), new Topics.Crew(4, 123_456, 555), new Topics.Crew(6, 123_456, 555));
            projects.add(new Topics.Project(t.id(), 8, 8, 12_345, effects(t.boons()), t.needs(),
                    IntStream.range(0, 4).mapToObj(i -> new Topics.Plan("p" + i, goods, Map.of(), n % 2 == 0 ? Map.of() : goods, 1_234_567, crews)).toList()));
        }
        Topics.Matter asked = matter == null ? null : new Topics.Matter(matter, 3, rules.matters().get(matter).choices().stream()
                .map(o -> new Topics.Option(o.id(), o.coin(), o.goods(), o.skill(), 66, "")).toList());
        return new Topics.Holding(true, 1, TOWN, "town", List.of(new Topics.Place(1, TOWN, "town"), new Topics.Place(2, TOWN, "town")), true, 100, 29, 54, 1234, 1234,
                200, 200, 123, 123_456_789, 123_456_789, 123_456, all, "standard", "full", orders, officials.getFirst(), officials, houses, 2, projects,
                List.of("timber", "stone", "tools", "cloth", "weapons").stream().map(g -> new Topics.Store(g, 1234, 1234)).toList(), asked,
                rules.matters().values().stream().map(k -> new Topics.Told(0, "settled", Line.of("dynasty.matter." + k.id() + "." + k.choices().getFirst().id() + "."
                        + k.choices().getFirst().outcomes().getFirst().id()))).toList());
    }

    private static Map<String, Double> effects(Boons b) {
        Map<String, Double> out = new java.util.LinkedHashMap<>();
        for (Boon k : Boon.values()) {
            if (b.get(k) != 0) {
                out.put(k.key(), b.get(k));
            }
        }
        return out;
    }

    /** Crowns at war and at peace, seen by somebody who is heard at court and by somebody who is not. */
    private void crowns(int tabs) {
        List<Topics.Because> because = List.of(new Topics.Because(true, "dynasty.motive.seal.common_foe.for", 3), new Topics.Because(true, "dynasty.motive.seal.siege.against", -5),
                new Topics.Because(false, "dynasty.motive.seal.siege.against", -4), new Topics.Because(false, "dynasty.motive.seal.weariness.for", 2));
        List<Topics.Offer> peace = List.of(new Topics.Offer("war", 30, "truce", because), new Topics.Offer("alliance", 35, "theirs", because), new Topics.Offer("pact", 15, "ours", because), new Topics.Offer("trade", 10, "", because));
        List<Topics.Bond> bonds = List.of(new Topics.Bond("war", 0, Line.of("dynasty.crowns.war", CROWN, Line.of("dynasty.cause.claim").nested()), Line.of("dynasty.crowns.war.badly", 48)),
                new Topics.Bond("siege", 0, Line.of("dynasty.crowns.siege.of", TOWN, CROWN), Line.of("dynasty.siege.breached")),
                new Topics.Bond("tribute", 2, Line.of("dynasty.crowns.paid", CROWN, "12 s 6 d"), Line.of("dynasty.crowns.until", 112)),
                new Topics.Bond("alliance", 3, Line.of("dynasty.crowns.alliance", CROWN), Line.of("dynasty.crowns.until", 112)));
        for (int many : new int[] {3, 8}) {
            for (boolean sworn : new boolean[] {true, false}) {
                List<Topics.Crown> all = IntStream.range(0, many).mapToObj(i -> new Topics.Crown(i, CROWN, List.of("ostrane", "vaelmark_cadet", "sarith", "druhmar").get(i % 4), LORD, "dynasty.trait.honourable",
                        34 - 4 * i, 1240 - 100 * i, 12 * i, 100 - 27 * i, i % 2 == 0 ? bonds : i == 1 ? bonds.subList(1, 4) : List.of(),
                        i == 0 ? List.of() : i == 1 ? List.of(new Topics.Offer("peace", 20, "theirs", because)) : peace)).toList();
                hear(new Topics.Crowns(0, sworn, 25, all));
                String name = "book-crowns-" + many + (sworn ? "-sworn" : "-unheard");
                show(name, () -> new Book(Book.Page.CROWNS));
                for (int i : new int[] {0, 2}) {
                    press(tabs + i);
                    look(name + "-" + i, 1);
                }
            }
        }
    }

    /** A crown of one's own: the least there can be to it, and more than fits. */
    private void throne(int tabs) {
        List<String> laws = List.of("soil serfdom free_towns", "arms great_levy sworn_shields", "justice iron_hand old_rights", "roads crown_tolls open_roads", "magic licensed_craft witch_hunts");
        for (int many : new int[] {0, 9}) {
            Map<String, List<Topics.Bill>> code = new java.util.LinkedHashMap<>();
            List<Topics.Voice> voices = IntStream.range(0, many).mapToObj(i -> new Topics.Voice(LORD, i % 2 == 0, 1 + i)).toList();
            for (String l : laws) {
                String[] w = l.split(" ");
                code.put(w[0], List.of(new Topics.Bill(w[1], many > 0, 80, false, Map.of("harvest", 0.12, "loyalty", -6.0, "levy", 0.35), voices), new Topics.Bill(w[2], false, 40, true, Map.of("dues", -0.1), voices)));
            }
            List<Topics.Vassal> vassals = IntStream.range(0, many).mapToObj(i -> new Topics.Vassal(i, "Wolframsberg", LORD, 100 - 25 * i, i % 3 == 0 ? List.of() : List.of(TOWN, "Ulfsgard"))).toList();
            List<Topics.Guest> envoys = IntStream.range(0, many / 3).mapToObj(i -> new Topics.Guest(i, CROWN, List.of("ostrane", "sarith", "druhmar").get(i), List.of("peace", "alliance", "trade").get(i), 6 - i)).toList();
            hear(new Topics.Throne(CROWN, "vaelmark_cadet", 3 + many, many * 123_456L, many == 0 ? "" : LORD, code, vassals, envoys, many == 0 ? List.of() : List.of(new Topics.Land(1, TOWN, "dynasty.zone.village")), arcane(many)));
            show("book-throne-laws-" + many, () -> new Book(Book.Page.REALM));
            // The first of them takes what is in the coffers, and every envoy has two; then come laws and lords.
            press(tabs + 2 + 2 * context.computeOnClient(m -> (int) Guide.widgets(m.gui.screen(), Area.class).stream().filter(a -> a.getMessage().getString().equals("Agree")).count()));
            look("book-throne-lords-" + many, 1);
            context.runOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).stream().filter(a -> a.getMessage().equals(Component.translatable("dynasty.throne.magic"))).findFirst().orElseThrow().onPress(null));
            look("book-throne-magic-" + many, 1);
        }
        hear(Topics.Throne.NONE);
    }

    /** Nothing to hold a ritual with, or one that is held and a curse to be aimed. */
    private static Topics.Arcane arcane(int many) {
        List<Topics.Ritual> all = List.of(new Topics.Ritual("ward", 60, 30, 2, 28, false, many == 0 ? "" : "gathers", 2, many == 0 ? "tower" : "", Map.of("security", 15.0)),
                new Topics.Ritual("bounty", 70, 25, 3, 28, false, "", 1, many == 0 ? "tower" : "busy", Map.of("harvest", 0.35)),
                new Topics.Ritual("blight", 90, 45, 3, 21, true, "", 1, many == 0 ? "tower" : "", Map.of("harvest", -0.5, "loyalty", -8.0)));
        return new Topics.Arcane(many * 14.4, 40 + 60 * many, many * 1.7, all, many == 0 ? List.of() : List.of(new Topics.Land(1, TOWN, CROWN), new Topics.Land(2, "Ulfsgard", CROWN)));
    }

    private void book() {
        for (Book.Page p : Book.Page.values()) {
            if (p == Book.Page.REALM || p == Book.Page.CROWNS) {
                continue;
            }
            show("book-" + p.name().toLowerCase(Locale.ROOT), () -> new Book(p));
        }
        int tales = context.computeOnClient(m -> Tales.all().size()) + 1;
        int tabs = Book.Page.values().length;
        show("book-journal", () -> new Book(Book.Page.JOURNAL));
        for (int i = 0; i < Math.min(tales, context.computeOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).size()) - tabs); i++) {
            press(tabs + i);
            look("book-journal-" + i, 1);
        }
        if (size == SIZES[0]) {
            stages();
        }
        show("book-character", () -> new Book(Book.Page.CHARACTER));
        for (Skill k : Skill.values()) {
            press(tabs + k.ordinal());
            look("book-skill-" + k.key(), 1);
            Guide.press(context, "dynasty.book.skills");
        }
        for (Lore l : Lore.values()) {
            context.runOnClient(m -> Lore.latest(l));
            show("book-guide-" + l.name().toLowerCase(Locale.ROOT), () -> new Book(Book.Page.GUIDE));
            context.runOnClient(m -> IntStream.range(0, 30).forEach(i -> m.gui.screen().mouseScrolled(0, 0, 0, -1)));
            look("book-guide-" + l.name().toLowerCase(Locale.ROOT) + "-end", 1);
        }
        List<Topics.Fief> fiefs = List.of(new Topics.Fief(TOWN, "dynasty.zone.village", "standard", 100, 100), new Topics.Fief("Ulfsgard", "dynasty.zone.village", "light", 20, 40));
        for (int lords : new int[] {2, 9}) {
            List<Topics.Acquaintance> met = IntStream.range(0, lords).mapToObj(i -> new Topics.Acquaintance(LORD, "Wolframsberg", CROWN, 100 - 25 * i,
                    Line.of("dynasty.court.riding", TOWN), "@dynasty.trait.honourable")).toList();
            hear(new Topics.Court("vassal", CROWN, LORD, "Wolframsberg", 123, 12_345, 1_234_567, fiefs, met));
            show("book-realm-sworn-" + lords, () -> new Book(Book.Page.REALM));
            hear(new Topics.Court("sellsword", CROWN, LORD, "", 123, 12_345, 0, List.of(), met));
            show("book-realm-hired-" + lords, () -> new Book(Book.Page.REALM));
            show("book-belongings-" + lords, () -> new Book(Book.Page.BELONGINGS));
        }
        crowns(tabs);
        throne(tabs);
        context.setScreen(() -> null);
    }

    /** Every step of every story, as the journal tells it where there is least room. */
    private void stages() {
        List<String> all = context.computeOnClient(m -> Campaign.rules().quests().values().stream().flatMap(q -> q.stages().stream().map(s -> q.id() + " " + s.id())).toList());
        for (String at : all) {
            context.setScreen(() -> null);
            Guide.onServer(context, (server, player) -> {
                var rules = Campaign.rules();
                var log = Heroes.of(player).saga().quests();
                String[] p = at.split(" ");
                log.jump(rules.quests().get(p[0]), p[1]);
                log.follow(p[0]);
                Heroes.of(player).sync();
            });
            context.waitTicks(2);
            show("book-stage-" + at.replace(' ', '-'), () -> new Book(Book.Page.JOURNAL));
        }
    }

    private void talk() {
        List<Topics.Answer> answers = List.of(
                new Topics.Answer(0, Line.plain("Give me twelve bales of cloth, and I will carry them to " + TOWN + " before the week is out."), true, "presence 5,coin 12345", "reason", 65),
                new Topics.Answer(1, Line.plain("Who are you?"), true, "", "", 0),
                new Topics.Answer(2, Line.plain("Your crown has no better friend than me, and well you know it."), false, "", "flattery", 0),
                new Topics.Answer(3, Line.plain("Farewell."), true, "", "", 0));
        hear(new Topics.Say(-1, Line.plain(LORD), Line.plain("Ruler of the " + CROWN),
                Line.plain("The roads are not what they were when my father held this town. ".repeat(4)), answers));
        look("talk", 3);
        context.getInput().pressKey(InputConstants.KEY_SPACE);
        look("talk-said", 3);
        if (context.computeOnClient(m -> Guide.widgets(m.gui.screen(), Area.class).size()) != answers.size()) {
            throw new AssertionError("The space bar does not finish what somebody is saying");
        }
        context.runOnClient(m -> TalkScreen.end(m));
    }

    /** What is on the screen while one walks about, and in a battle. */
    private void display() {
        context.runOnClient(m -> Notices.clear());
        context.waitTicks(30);
        look("display", 5);
        context.runOnClient(m -> {
            for (int i = 0; i < 4; i++) {
                Notices.add(new Topics.Notice("coin", Line.of("dynasty.notice.coin.gain", "123 cr 99 p"),
                        Line.plain("The reeve of " + TOWN + " is glad to have the cloth, and has told others.")));
            }
        });
        look("display-news", 20);
        context.runOnClient(m -> Notices.add(new Topics.Notice("quest", Line.plain("The Bell Beneath " + TOWN), Line.plain("A new story has begun. Your journal knows more about it."))));
        look("display-banner", 25);
        context.runOnClient(m -> Notices.clear());
        List<Topics.Host> hosts = List.of(new Topics.Host("The " + CROWN, "grael", 480, 412, 120, 30), new Topics.Host("The Exarchate of Novara", "celestine", 510, 498, 200, 90));
        List<Topics.Band> bands = List.of(new Topics.Band("company1", 112, "follow", "line", true, false), new Topics.Band("foot", 212, "retreat", "wall", true, false),
                new Topics.Band("bows", 103, "charge", "loose", false, true), new Topics.Band("horse", 104, "hold", "wedge", true, false));
        for (Topics.Battle b : List.of(new Topics.Battle("forming", 0, hosts, bands, true, -1), new Topics.Battle("fighting", 0, hosts, bands, false, -1))) {
            hear(b);
            look("display-battle-" + b.stage(), 40);
            hold("key.dynasty.order", () -> around("orders-" + b.stage(), 10, Orders::steer));
        }
        hear(Topics.Battle.NONE);
        context.waitTicks(30);
        hear(new Topics.Aftermath(true, 0, hosts, 123, 45, 754, 120, 45, 1_234_599));
        context.waitTicks(110);
        look("display-aftermath");
        context.runOnClient(m -> BattleHud.clear());
        spells("spells");
        for (String role : Overlay.GREAT) {
            Guide.onServer(context, (server, player) -> {
                HumanoidNpc n = DynastyEntities.person(role).create(player.level(), EntitySpawnReason.EVENT);
                n.snapTo(player.getX(), player.getY(), player.getZ() + 6, 180, 0);
                n.setNoAi(true);
                n.setAggressive(true);
                player.level().addFreshEntity(n);
                great = n;
            });
            look("great-" + role, 40);
            if (role.equals("prelate")) {
                context.runOnClient(m -> {
                    for (int i = 0; i < 4; i++) {
                        Notices.add(new Topics.Notice("coin", Line.of("dynasty.notice.coin.gain", "123 cr 99 p"),
                                Line.plain("The reeve of " + TOWN + " is glad to have the cloth, and has told others.")));
                    }
                });
                look("great-news", 20);
                spells("great-spells");
                context.runOnClient(m -> Notices.clear());
            }
            Guide.onServer(context, (server, player) -> great.discard());
            context.waitTicks(30);
        }
    }

    private HumanoidNpc great;

    private void spells(String name) {
        hold("key.dynasty.cast", () -> around(name, 8, Wheel::steer));
    }

    /** Holds a key for as long as something takes. */
    private void hold(String key, Runnable during) {
        context.getInput().holdKey(o -> KeyMapping.get(key));
        context.waitTicks(16);
        during.run();
        context.getInput().releaseKey(o -> KeyMapping.get(key));
        context.waitTicks(10);
    }

    private interface Hand {
        void steer(double dx, double dy);
    }

    /** Points at everything on a wheel, one after the other. */
    private void around(String name, int places, Hand hand) {
        look(name);
        for (int i = 0; i < places; i++) {
            double a = Math.PI * 2 * i / places;
            // So far that it does not matter where the pointer was.
            context.runOnClient(m -> hand.steer(Math.sin(a) * 1e6, -Math.cos(a) * 1e6));
            look(name + "-" + i);
        }
    }
}
