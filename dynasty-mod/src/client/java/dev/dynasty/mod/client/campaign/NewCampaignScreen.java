package dev.dynasty.mod.client.campaign;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.ui.ChoiceSlider;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.client.ui.TextField;
import dev.dynasty.mod.worldgen.ContinentGenerator;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import dev.dynasty.strategy.worldgen.Difficulty;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.jspecify.annotations.Nullable;

/** Sets up a new campaign, showing the continent and its kingdoms as they would be. */
public final class NewCampaignScreen extends Screen {
    private static final String KEY = "dynasty.new_campaign.";
    private static final int GAP = 4;
    private static final int LABEL = 11;
    private static final int ROW = 20;
    private static final int TOP = 30;

    private final Screen parent;
    private String name = Component.translatable(KEY + "default_name").getString();
    private String seedText = Long.toString(WorldOptions.randomSeed());
    private int size = CampaignSettings.DEFAULT_SIZE;
    private int kingdoms = 6;
    private int history = 100;
    private Difficulty difficulty = Difficulty.STANDARD;

    private @Nullable MapPreview preview;
    private @Nullable OakButton begin;
    private @Nullable Component trouble;
    private int left;
    private int column;
    private int mapX;
    private int mapSize;
    private int hintY;

    /**
     * Creates the screen.
     *
     * @param parent screen to go back to
     */
    public NewCampaignScreen(Screen parent) {
        super(Component.translatable("dynasty.menu.new_campaign"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (preview == null) {
            preview = new MapPreview(minecraft);
        }
        int margin = Math.clamp(width / 30, 8, 40);
        mapSize = Math.min(height - TOP - 12, width - 2 * margin - 160 - 12);
        column = Math.min(240, width - 2 * margin - mapSize - 14);
        left = (width - column - 14 - mapSize) / 2;
        mapX = left + column + 14;

        int y = TOP + LABEL;
        TextField nameBox = new TextField(font, left, y, column, Component.translatable(KEY + "name"));
        nameBox.setMaxLength(32);
        nameBox.setValue(name);
        nameBox.setResponder(s -> {
            name = s;
            refresh();
        });
        addRenderableWidget(nameBox);
        y += ROW + GAP + LABEL;
        int dice = 60;
        TextField seedBox = new TextField(font, left, y, column - dice - GAP, Component.translatable(KEY + "seed"));
        seedBox.setMaxLength(32);
        seedBox.setValue(seedText);
        seedBox.setResponder(s -> {
            seedText = s;
            refresh();
        });
        seedBox.setTooltip(tip("seed"));
        addRenderableWidget(seedBox);
        addRenderableWidget(new OakButton(left + column - dice, y, dice, Component.translatable(KEY + "reroll"),
                () -> seedBox.setValue(Long.toString(WorldOptions.randomSeed()))));
        y += ROW + GAP + 2;
        y = slider(y, "size", List.of(4096, 6144, 8192, 12288, 16384), size, s -> Component.translatable(KEY + "size." + s), s -> size = s);
        y = slider(y, "kingdoms", List.of(3, 4, 5, 6, 7, 8), kingdoms, n -> Component.translatable(KEY + "kingdoms", n), n -> kingdoms = n);
        y = slider(y, "history", List.of(0, 20, 50, 100, 150, 200), history,
                n -> n == 0 ? Component.translatable(KEY + "history.none") : Component.translatable(KEY + "history", n), n -> history = n);
        hintY = slider(y, "difficulty", List.of(Difficulty.values()), difficulty,
                d -> Component.translatable(KEY + "difficulty." + d.name().toLowerCase(Locale.ROOT)), d -> difficulty = d);

        int foot = TOP + mapSize - ROW;
        int half = (column - GAP) / 2;
        addRenderableWidget(new OakButton(left, foot, half, Component.translatable("gui.back"), this::onClose));
        begin = addRenderableWidget(new OakButton(left + half + GAP, foot, column - half - GAP, Component.translatable(KEY + "begin"), this::begin));
        refresh();
    }

    private <T> int slider(int y, String key, List<T> choices, T initial, Function<T, Component> label, Consumer<T> set) {
        ChoiceSlider<T> slider = new ChoiceSlider<>(left, y, column, choices, initial, label, v -> {
            set.accept(v);
            refresh();
        });
        slider.setTooltip(tip(key));
        addRenderableWidget(slider);
        return y + ROW + GAP;
    }

    private static Tooltip tip(String key) {
        return Tooltip.create(Component.translatable(KEY + key + ".tip"));
    }

    private ContinentGenerator.Choices choices() {
        return new ContinentGenerator.Choices(size, kingdoms, history, difficulty);
    }

    /** Words make seeds too, as they do in vanilla. An empty box means seed 0, so the preview never lies. */
    private long seed() {
        return WorldOptions.parseSeed(seedText).orElse(0);
    }

    private void refresh() {
        trouble = null;
        if (begin != null) {
            begin.active = !name.isBlank();
        }
        if (preview != null) {
            preview.want(choices().withSeed(seed()));
        }
    }

    private void begin() {
        try {
            CampaignLauncher.create(minecraft, this, name.strip(), seed(), choices(), GameType.SURVIVAL);
        } catch (IOException e) {
            DynastyMod.LOG.error("Could not create a folder for campaign {}", name, e);
            trouble = Component.translatable(KEY + "no_folder");
        }
    }

    @Override
    public void tick() {
        if (preview != null) {
            preview.tick();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Skin.backdrop(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        Skin.text(g, Lettering.TITLE.of(title), left, 9, Skin.GOLD);
        g.fill(left, 23, mapX + mapSize, 24, 0xFF6B5330);
        g.text(font, Component.translatable(KEY + "name"), left, TOP, Skin.DIM);
        g.text(font, Component.translatable(KEY + "seed"), left, TOP + LABEL + ROW + GAP, Skin.DIM);
        if (trouble != null) {
            g.text(font, trouble, left, hintY, 0xFFE0705A);
        } else if (hintY + 12 < TOP + mapSize - ROW) {
            g.text(font, Component.translatable(KEY + "hint"), left, hintY, Skin.DIM);
        }
        map(g);
    }

    private void map(GuiGraphicsExtractor g) {
        MapPreview p = preview;
        if (p == null) {
            return;
        }
        Skin.parchment(g, mapX, TOP, mapSize, mapSize);
        int in = 4;
        int side = mapSize - 2 * in;
        RealmMap shown = p.shown();
        if (shown != null) {
            g.blit(GuiPipeline.TEXTURED, p.texture(), mapX + in, TOP + in, 0, 0, side, side, RealmMap.SIZE, RealmMap.SIZE,
                    RealmMap.SIZE, RealmMap.SIZE, p.current() ? 0xFFFFFFFF : 0xFF8C8478);
        }
        if (p.failed()) {
            note(g, Component.translatable(KEY + "map_failed"), shown != null);
        } else if (!p.current()) {
            int dots = (int) (Util.getMillis() / 400 % 4);
            note(g, Component.translatable(KEY + "drawing").append(".".repeat(dots)), shown != null);
        } else if (shown != null) {
            name(g, shown, mapX + in, TOP + in, side);
        }
        Skin.frame(g, mapX, TOP, mapSize, mapSize);
    }

    private void note(GuiGraphicsExtractor g, Component text, boolean overMap) {
        int y = TOP + mapSize / 2;
        if (overMap) {
            int half = font.width(text) / 2 + 12;
            g.fill(mapX + mapSize / 2 - half, y - 7, mapX + mapSize / 2 + half, y + 13, 0xC01B1410);
        }
        g.text(font, text, mapX + (mapSize - font.width(text)) / 2, y - 1, overMap ? Skin.PARCHMENT : Skin.INK, false);
    }

    /** Names the realm under the pointer. */
    private void name(GuiGraphicsExtractor g, RealmMap map, int x, int y, int side) {
        int px = (g.mouseX() - x) * RealmMap.SIZE / side;
        int py = (g.mouseY() - y) * RealmMap.SIZE / side;
        if (g.mouseX() < x || g.mouseY() < y || px >= RealmMap.SIZE || py >= RealmMap.SIZE) {
            return;
        }
        int owner = map.owners()[py * RealmMap.SIZE + px];
        if (owner >= 0) {
            RealmMap.Realm r = map.realms().get(owner);
            g.setComponentTooltipForNextFrame(font, List.of(Component.literal(r.name()).withColor(ARGB.scaleRGB(r.colour(), 1.35F)),
                    Component.translatable(KEY + "holdings", r.holdings()).withColor(Skin.DIM)), g.mouseX(), g.mouseY());
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        if (preview != null) {
            preview.close();
            preview = null;
        }
    }
}
