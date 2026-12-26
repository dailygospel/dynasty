package dev.dynasty.mod.client.screen;

import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.render.Portrait;
import dev.dynasty.mod.client.render.Wardrobe;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.client.ui.TextField;
import dev.dynasty.mod.entity.Guise;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.rpg.character.Appearance;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Background;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Skill;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** Who the player will be: first a name, a people, a past and six points to make it their own, then what they look like. */
public final class CreationScreen extends Screen {
    private static final String KEY = "dynasty.creation.";
    private static final int ROW = 21;
    private static final int GIFT = 19;
    /** Width of the picture of the character. */
    private static final int PORTRAIT = 132;
    /** Width of what is written in front of every choice. */
    private static final int LABEL = 76;
    private static final List<Attribute> ATTRIBUTES = List.of(Attribute.values());

    private final List<Culture> cultures;
    private final List<Background> pasts = new ArrayList<>(Campaign.rules().backgrounds().values());
    private final Map<Attribute, Integer> spent = new EnumMap<>(Attribute.class);
    private String name = Minecraft.getInstance().getUser().getName().replaceAll("[^\\p{L} '-]", "").strip();
    private int culture;
    private int past;
    /** Somebody else for every player, until they choose. */
    private Appearance look = Wardrobe.get().somebody(new Random(Minecraft.getInstance().getUser().getName().hashCode()));
    /** Whether it is the second page that is open. */
    private boolean looks;
    private final Random random = new Random();
    private @Nullable OakButton begin;
    private int left;
    private int top;
    private int wide;
    private int tall;
    private int column;

    private CreationScreen() {
        super(Component.translatable(KEY + "title"));
        cultures = GameContent.loadBundled().cultures().stream()
                .sorted(Comparator.comparing((Culture c) -> !c.id().path().equals("ostrane")).thenComparing(Culture::name)).toList();
        name = name.substring(0, Math.min(name.length(), Creation.NAME)).strip();
    }

    /** Opens the screen unless it is open. */
    public static void open(Minecraft client) {
        if (!(client.gui.screen() instanceof CreationScreen)) {
            client.gui.setScreen(new CreationScreen());
        }
    }

    @Override
    protected void init() {
        wide = Math.min(456, width - 14);
        tall = Math.min(250, height - 10);
        left = (width - wide) / 2;
        top = (height - tall) / 2;
        column = (wide - 48) / 3;
        if (looks) {
            looks();
            return;
        }
        int x = left + 14;
        int y = top + 48;
        TextField box = new TextField(font, x, y, column, Component.translatable(KEY + "name"));
        box.setMaxLength(Creation.NAME);
        box.setValue(name);
        box.setResponder(s -> {
            name = s.strip();
            check();
        });
        addRenderableWidget(box);
        y += 38;
        for (int i = 0; i < cultures.size(); i++) {
            int n = i;
            addRenderableWidget(new Area(x, y + i * 17, column, 16, Component.literal(cultures.get(i).name()), (g, a, lit) -> people(g, a, n, lit), () -> culture = n));
        }
        x += column + 10;
        y = top + 48;
        for (int i = 0; i < pasts.size(); i++) {
            int n = i;
            addRenderableWidget(new Area(x, y + i * 17, column, 16, title(pasts.get(i)), (g, a, lit) -> background(g, a, n, lit), () -> {
                past = n;
                spent.clear();
                rebuildWidgets();
            }));
        }
        x += column + 10;
        for (int i = 0; i < ATTRIBUTES.size(); i++) {
            Attribute a = ATTRIBUTES.get(i);
            int ry = y + i * GIFT;
            OakButton less = addRenderableWidget(new OakButton(x + column - 46, ry, 15, Component.literal("-"), () -> spend(a, -1)));
            OakButton more = addRenderableWidget(new OakButton(x + column - 15, ry, 15, Component.literal("+"), () -> spend(a, 1)));
            less.active = spent.getOrDefault(a, 0) > 0;
            more.active = left() > 0 && value(a) < Creation.CEILING;
            Tooltip tip = Tooltip.create(Lettering.BODY.key("dynasty.attribute." + a.key() + ".text"));
            less.setTooltip(tip);
            more.setTooltip(tip);
        }
        // On a small screen what one begins with needs the room above it.
        begin = addRenderableWidget(new OakButton(left + wide - column - 14, top + tall - (tall < 240 ? 28 : 32), column, Component.translatable(KEY + "next"), () -> turn(true)));
        check();
    }

    // ---- the second page

    /** One thing to choose about how somebody looks: how many there are, which one it is, and what somebody looks like with another. */
    private enum Trait {
        SKIN("skin", Appearance::skin, (a, n) -> new Appearance(a.woman(), n, a.shade(), a.eyes(), a.face(), a.hair(), a.beard(), a.cloth())),
        FACE("faces", Appearance::face, (a, n) -> new Appearance(a.woman(), a.skin(), a.shade(), a.eyes(), n, a.hair(), a.beard(), a.cloth())),
        EYES("eyes", Appearance::eyes, (a, n) -> new Appearance(a.woman(), a.skin(), a.shade(), n, a.face(), a.hair(), a.beard(), a.cloth())),
        HAIR("hair", Appearance::hair, (a, n) -> new Appearance(a.woman(), a.skin(), a.shade(), a.eyes(), a.face(), n, a.beard(), a.cloth())),
        SHADE("hair_colour", Appearance::shade, (a, n) -> new Appearance(a.woman(), a.skin(), n, a.eyes(), a.face(), a.hair(), a.beard(), a.cloth())),
        BEARD("beards", Appearance::beard, (a, n) -> new Appearance(a.woman(), a.skin(), a.shade(), a.eyes(), a.face(), a.hair(), n, a.cloth())),
        CLOTH("cloth", Appearance::cloth, (a, n) -> new Appearance(a.woman(), a.skin(), a.shade(), a.eyes(), a.face(), a.hair(), a.beard(), n));

        private final String list;
        private final ToIntFunction<Appearance> get;
        private final BiFunction<Appearance, Integer, Appearance> with;

        Trait(String list, ToIntFunction<Appearance> get, BiFunction<Appearance, Integer, Appearance> with) {
            this.list = list;
            this.get = get;
            this.with = with;
        }

        /** The colour that goes with a past comes before all others. */
        private int count(boolean woman) {
            return Wardrobe.get().choices(woman, list).size() + (this == CLOTH ? 1 : 0);
        }

        private boolean isColour() {
            return this == SKIN || this == EYES || this == SHADE || this == CLOTH;
        }
    }

    private void turn(boolean on) {
        looks = on;
        rebuildWidgets();
    }

    private void looks() {
        int x = left + 14 + PORTRAIT + 14;
        int w = left + wide - 14 - x;
        int y = top + 34;
        int half = (w - LABEL - 4) / 2;
        for (int i = 0; i < 2; i++) {
            boolean woman = i == 1;
            Component who = Component.translatable(KEY + (woman ? "woman" : "man"));
            addRenderableWidget(new Area(x + LABEL + i * (half + 4), y, half, 18, who, (g, a, lit) -> {
                Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), woman == look.woman(), lit);
                Skin.centred(g, Lettering.BOLD.of(who), a.getX() + a.getWidth() / 2, a.getY() + 4, Skin.INK, false);
            }, () -> {
                if (woman != look.woman()) {
                    look = new Appearance(woman, look.skin(), look.shade(), look.eyes(), 0, 0, 0, look.cloth());
                    rebuildWidgets();
                }
            }));
        }
        for (Trait t : traits()) {
            y += ROW;
            addRenderableWidget(new OakButton(x + LABEL, y - 1, 18, Component.literal("<"), () -> step(t, -1)));
            addRenderableWidget(new OakButton(x + w - 18, y - 1, 18, Component.literal(">"), () -> step(t, 1)));
        }
        addRenderableWidget(new OakButton(left + 14, top + tall - 32, PORTRAIT, Component.translatable(KEY + "surprise"), () -> {
            look = Wardrobe.get().somebody(random);
            rebuildWidgets();
        }));
        int button = (w - 8) / 2;
        addRenderableWidget(new OakButton(x, top + tall - 32, button, Component.translatable(KEY + "back"), () -> turn(false)));
        begin = addRenderableWidget(new OakButton(x + w - button, top + tall - 32, button, Component.translatable(KEY + "begin"), this::begin));
        check();
    }

    private List<Trait> traits() {
        return look.woman() ? List.of(Trait.SKIN, Trait.FACE, Trait.EYES, Trait.HAIR, Trait.SHADE, Trait.CLOTH) : List.of(Trait.values());
    }

    private void step(Trait t, int by) {
        int n = t.count(look.woman());
        look = t.with.apply(look, Math.floorMod(t.get.applyAsInt(look) + by, n));
    }

    private void drawLooks(GuiGraphicsExtractor g) {
        int x = left + 14 + PORTRAIT + 14;
        int w = left + wide - 14 - x;
        int y = top + 34;
        Skin.ink(g, Skin.fit(Component.translatable(KEY + "body"), LABEL, Lettering.BOLD, Lettering.SMALL), x, y + 5, Skin.INK);
        for (Trait t : traits()) {
            y += ROW;
            Skin.ink(g, Skin.fit(Component.translatable(KEY + "trait." + t.list), LABEL, Lettering.BOLD, Lettering.SMALL), x, y + 5, Skin.INK);
            int wx = x + LABEL + 20;
            int ww = w - LABEL - 40;
            Skin.well(g, wx, y, ww, 18, false, false);
            int at = t.get.applyAsInt(look) % t.count(look.woman());
            if (t.isColour()) {
                int[] ramp = t == Trait.CLOTH ? Wardrobe.get().cloth(pasts.get(past).id(), at) : Wardrobe.get().ramp(look.woman(), t.list, at);
                // From shadow to light, as it will be on them.
                int each = (ww - 8) / 5;
                for (int i = 0; i < 5; i++) {
                    g.fill(wx + (ww - 5 * each) / 2 + i * each, y + 4, wx + (ww - 5 * each) / 2 + (i + 1) * each, y + 14, 0xFF000000 | ramp[i + 1]);
                }
            } else {
                String name = Wardrobe.get().choices(look.woman(), t.list).get(at);
                Skin.centred(g, Lettering.BODY.key("dynasty.look." + t.list + "." + (name.isEmpty() ? "none" : name)), wx + ww / 2, y + 5, Skin.INK, false);
            }
        }
        int px = left + 14;
        int py = top + 34;
        int high = tall - 34 - 38;
        Skin.well(g, px, py, PORTRAIT, high, false, false);
        boolean near = g.mouseX() >= px && g.mouseX() < px + PORTRAIT && g.mouseY() >= py && g.mouseY() < py + high;
        // They turn slowly, or as the pointer moves over them.
        float turned = near ? (g.mouseX() - px - PORTRAIT / 2F) * 2.6F : Util.getMillis() % 16000 / 16000F * 360 - 25;
        Portrait.draw(g, Guise.of(pasts.get(past).id(), look.pack()), px + 3, py + 3, px + PORTRAIT - 3, py + high - 3, turned);
    }

    private int left() {
        return Creation.POINTS - spent.values().stream().mapToInt(Integer::intValue).sum();
    }

    private int value(Attribute a) {
        return Attribute.ORDINARY + pasts.get(past).attributes().getOrDefault(a, 0) + spent.getOrDefault(a, 0);
    }

    private void spend(Attribute a, int points) {
        spent.merge(a, points, Integer::sum);
        rebuildWidgets();
    }

    private Creation choice() {
        Map<Attribute, Integer> clean = spent.entrySet().stream().filter(e -> e.getValue() > 0)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, Integer::sum, () -> new EnumMap<>(Attribute.class)));
        return new Creation(name, cultures.get(culture).id().toString(), pasts.get(past).id(), look.pack(), clean);
    }

    private void check() {
        if (begin != null) {
            begin.active = choice().problem(Campaign.rules()).isEmpty();
            begin.setTooltip(left() > 0 ? Tooltip.create(Component.translatable(KEY + "unspent")) : null);
        }
    }

    private void begin() {
        Known.wish(Wish.Kind.BEGIN, Topics.GSON.toJson(choice()), 0);
        minecraft.gui.setScreen(null);
    }

    private static Component title(Background b) {
        return Component.translatableWithFallback("dynasty.background." + b.id(), b.title());
    }

    // ---- drawing

    private void people(GuiGraphicsExtractor g, Area a, int n, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), n == culture, lit);
        g.fill(a.getX() + 3, a.getY() + 3, a.getX() + 9, a.getY() + 13, 0xFF000000 | cultures.get(n).colour());
        g.outline(a.getX() + 3, a.getY() + 3, 6, 10, 0xFF3A2A1C);
        Skin.ink(g, Lettering.BOLD.plain(cultures.get(n).name()), a.getX() + 14, a.getY() + 3, Skin.INK);
    }

    private void background(GuiGraphicsExtractor g, Area a, int n, boolean lit) {
        Background b = pasts.get(n);
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), n == past, lit);
        Skill best = b.skills().entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(Skill.ONE_HANDED);
        Skin.emblem(g, b.id().equals("pedlar") ? "purse" : best.key(), a.getX() + 2, a.getY() + 1, 14);
        Skin.ink(g, Skin.fit(title(b), a.getWidth() - 21, Lettering.BOLD, Lettering.SMALL), a.getX() + 19, a.getY() + 3, Skin.INK);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Skin.backdrop(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        Skin.parchment(g, left, top, wide, tall);
        Skin.centred(g, Lettering.TITLE.of(title), left + wide / 2, top + 9, Skin.WAX, false);
        Skin.rule(g, left + 30, top + 27, wide - 60, 0xFFA8752A);
        if (looks) {
            drawLooks(g);
            super.extractRenderState(g);
            return;
        }
        int x = left + 14;
        int y = top + 36;
        Skin.ink(g, Lettering.CAPTION.key(KEY + "name"), x, y, Skin.FADED);
        Skin.ink(g, Lettering.CAPTION.key(KEY + "people"), x, y + 38, Skin.FADED);
        Skin.ink(g, Lettering.CAPTION.key(KEY + "past"), x + column + 10, y, Skin.FADED);
        x += 2 * (column + 10);
        Skin.ink(g, Lettering.CAPTION.key(KEY + "gifts"), x, y, Skin.FADED);
        Skin.right(g, Lettering.SMALL.key(KEY + "points", left()), x + column, y + 1, left() > 0 ? Skin.WAX : Skin.FADED, false);
        for (int i = 0; i < ATTRIBUTES.size(); i++) {
            Attribute a = ATTRIBUTES.get(i);
            int ry = top + 48 + i * GIFT;
            Skin.emblem(g, a.key(), x, ry + 2, 16);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.attribute." + a.key()), column - 60, Lettering.BOLD, Lettering.SMALL), x + 18, ry + 5, Skin.INK);
            Skin.centred(g, Lettering.TITLE.plain(Integer.toString(value(a))), x + column - 23, ry + 5, spent.getOrDefault(a, 0) > 0 ? Skin.WAX : Skin.INK, false);
        }
        Background b = pasts.get(past);
        int bx = left + 14 + column + 10;
        int by = top + 48 + pasts.size() * 17 + 6;
        Skin.paragraph(g, Line.fill("dynasty.background." + b.id() + ".text", b.text(), Map.of()).show(), Lettering.ITALIC, bx, by, column, Skin.INK, false);
        String skills = b.skills().entrySet().stream().map(e -> Component.translatable("dynasty.skill." + e.getKey().key()).getString() + " " + e.getValue())
                .collect(Collectors.joining(", "));
        Skin.paragraph(g, Component.translatable(KEY + "starts", skills, Coins.of(b.purse())), Lettering.SMALL, x, top + 48 + ATTRIBUTES.size() * GIFT + 3, column, Skin.FADED, false);
        Skin.paragraph(g, Component.translatable("dynasty.culture." + cultures.get(culture).id().path() + ".text"), Lettering.SMALL, left + 14,
                top + 86 + cultures.size() * 17 + 4, column, Skin.FADED, false);
        super.extractRenderState(g);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
