package dev.dynasty.mod.client.screen;

import dev.dynasty.content.Culture;
import dev.dynasty.content.GameContent;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.client.ui.TextField;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Background;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Skill;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Who the player will be: a name, a people, a past, and six points to make it their own. */
public final class CreationScreen extends Screen {
    private static final String KEY = "dynasty.creation.";
    private static final int ROW = 21;
    private static final List<Attribute> ATTRIBUTES = List.of(Attribute.values());

    private final List<Culture> cultures;
    private final List<Background> pasts = new ArrayList<>(Campaign.rules().backgrounds().values());
    private final Map<Attribute, Integer> spent = new EnumMap<>(Attribute.class);
    private String name = Minecraft.getInstance().getUser().getName().replaceAll("[^\\p{L} '-]", "").strip();
    private int culture;
    private int past;
    /** Odd for a woman, even for a man. */
    private int look;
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
            int ry = y + i * ROW;
            OakButton less = addRenderableWidget(new OakButton(x + column - 60, ry, 18, Component.literal("-"), () -> spend(a, -1)));
            OakButton more = addRenderableWidget(new OakButton(x + column - 18, ry, 18, Component.literal("+"), () -> spend(a, 1)));
            less.active = spent.getOrDefault(a, 0) > 0;
            more.active = left() > 0 && value(a) < Creation.CEILING;
            Tooltip tip = Tooltip.create(Lettering.BODY.key("dynasty.attribute." + a.key() + ".text"));
            less.setTooltip(tip);
            more.setTooltip(tip);
        }
        int half = (column - 4) / 2;
        for (int i = 0; i < 2; i++) {
            int n = i;
            Component who = Component.translatable(KEY + (i == 0 ? "man" : "woman"));
            addRenderableWidget(new Area(x + i * (half + 4), top + tall - 52, half, 16, who, (g, a, lit) -> {
                Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), n == look, lit);
                Skin.centred(g, Lettering.BOLD.of(who), a.getX() + a.getWidth() / 2, a.getY() + 3, Skin.INK, false);
            }, () -> look = n));
        }
        begin = addRenderableWidget(new OakButton(left + wide - column - 14, top + tall - 32, column, Component.translatable(KEY + "begin"), this::begin));
        check();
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
        return new Creation(name, cultures.get(culture).id().toString(), pasts.get(past).id(), look, clean);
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
        Skin.ink(g, Lettering.BOLD.of(title(b)), a.getX() + 19, a.getY() + 3, Skin.INK);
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
            int ry = top + 48 + i * ROW;
            Skin.emblem(g, a.key(), x, ry + 2, 16);
            Skin.ink(g, Lettering.BOLD.key("dynasty.attribute." + a.key()), x + 19, ry + 5, Skin.INK);
            Skin.centred(g, Lettering.TITLE.plain(Integer.toString(value(a))), x + column - 30, ry + 6, spent.getOrDefault(a, 0) > 0 ? Skin.WAX : Skin.INK, false);
        }
        Background b = pasts.get(past);
        int bx = left + 14 + column + 10;
        int by = top + 48 + pasts.size() * 17 + 6;
        by = Skin.paragraph(g, Line.fill("dynasty.background." + b.id() + ".text", b.text(), Map.of()).show(), Lettering.ITALIC, bx, by, column, Skin.INK, false) + 3;
        String skills = b.skills().entrySet().stream().map(e -> Component.translatable("dynasty.skill." + e.getKey().key()).getString() + " " + e.getValue())
                .collect(Collectors.joining(", "));
        Skin.paragraph(g, Component.translatable(KEY + "starts", skills, Coins.of(b.purse())), Lettering.SMALL, bx, by, column, Skin.FADED, false);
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
