package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.prefs.Prefs;
import dev.dynasty.mod.client.prefs.Stopwatch;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.ChoiceSlider;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

/** DYNASTY's own settings, on three pages, and the way to Minecraft's. */
public final class SettingsScreen extends Screen {
    private static final String KEY = "dynasty.setting.";
    private static final int ROW = 24;
    private static final int HEAD = 50;
    private static final int FOOT = 34;
    private static final int MOST_ROWS = 6;

    private static Pref.Page page = Pref.Page.COMFORT;

    private final Screen parent;
    private final List<Component> names = new ArrayList<>();
    private int left;
    private int top;
    private int wide;
    private int tall;

    /** @param parent screen to go back to */
    public SettingsScreen(Screen parent) {
        super(Component.translatable("dynasty.menu.settings"));
        this.parent = parent;
    }

    /** @param wanted the page to open at */
    public static void turn(Pref.Page wanted) {
        page = wanted;
    }

    @Override
    protected void init() {
        names.clear();
        wide = Math.min(380, width - 16);
        tall = HEAD + MOST_ROWS * ROW + FOOT;
        left = (width - wide) / 2;
        top = Math.max(2, (height - tall) / 2);
        int tab = (wide - 28) / Pref.Page.values().length;
        for (Pref.Page p : Pref.Page.values()) {
            addRenderableWidget(new Area(left + 14 + p.ordinal() * tab, top + 28, tab - 2, 16, p.title(), (g, a, lit) -> {
                Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), p == page, lit);
                Skin.centred(g, Skin.fit(p.title(), a.getWidth() - 6, Lettering.BOLD, Lettering.SMALL), a.getX() + a.getWidth() / 2, a.getY() + 4, p == page ? Skin.WAX : Skin.INK, false);
            }, () -> {
                page = p;
                rebuildWidgets();
            }));
        }
        for (Pref p : Pref.values()) {
            if (p.page() == page) {
                row(p.key(), p.choices(), p.get(), v -> value(p, v), v -> Prefs.set(p, v));
            }
        }
        if (page == Pref.Page.COMFORT) {
            var guard = minecraft.options.toggleUse();
            row("guard", List.of(0, 1), guard.get() ? 1 : 0, v -> Component.translatable(KEY + "wheel." + v), v -> {
                guard.set(v == 1);
                minecraft.options.save();
            });
            var subtitles = minecraft.options.showSubtitles();
            row("subtitles", List.of(0, 1), subtitles.get() ? 1 : 0, SettingsScreen::onOff, v -> {
                subtitles.set(v == 1);
                minecraft.options.save();
            });
        }
        if (page == Pref.Page.PACE) {
            OakButton measure = new OakButton(control(), rowTop(), left + wide - 14 - control(), Component.translatable(KEY + "measure.start"), () -> {
                Stopwatch.start();
                minecraft.gui.setScreen(null);
            });
            measure.active = minecraft.level != null && !Stopwatch.isRunning();
            measure.setTooltip(Tooltip.create(Component.translatable(KEY + "measure.tip", Stopwatch.SECONDS)));
            names.add(Component.translatable(KEY + "measure"));
            addRenderableWidget(measure);
        }
        int half = (wide - 32) / 2;
        addRenderableWidget(new OakButton(left + 14, top + tall - 29, half, Component.translatable("gui.back"), this::onClose));
        addRenderableWidget(new OakButton(left + 18 + half, top + tall - 29, half, Component.translatable(KEY + "minecraft"), () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options))));
    }

    private int control() {
        return left + wide / 2 + 4;
    }

    private int rowTop() {
        return top + HEAD + names.size() * ROW;
    }

    private void row(String key, List<Integer> choices, int now, Function<Integer, Component> label, Consumer<Integer> set) {
        int at = control();
        ChoiceSlider<Integer> slider = new ChoiceSlider<>(at, rowTop(), left + wide - 14 - at, choices, now, label, set);
        slider.setTooltip(Tooltip.create(Component.translatable(KEY + key + ".tip")));
        names.add(Component.translatable(KEY + key));
        addRenderableWidget(slider);
    }

    private static Component onOff(int v) {
        return Component.translatable(v == 0 ? "options.off" : "options.on");
    }

    private static Component value(Pref p, int v) {
        return switch (p) {
            case HINTS, GROUND, CLOCK -> onOff(v);
            case WHEEL, FLASH, SPEECH, COLOURS -> Component.translatable(KEY + p.key() + "." + v);
            case PACE -> v == 0 ? Component.translatable("options.off") : Component.translatable(KEY + "pace.value", v);
            default -> Component.translatable(KEY + "percent", v);
        };
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) {
            Skin.backdrop(g, width, height);
        } else {
            Skin.veil(g, width, height);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        Skin.parchment(g, left, top, wide, tall);
        Skin.centred(g, Lettering.TITLE.of(title), left + wide / 2, top + 9, Skin.WAX, false);
        for (int i = 0; i < names.size(); i++) {
            int y = top + HEAD + i * ROW;
            var lines = Skin.lines(names.get(i), Lettering.BODY, wide / 2 - 16);
            for (int n = 0; n < lines.size(); n++) {
                g.text(font, lines.get(n), left + 16, y + 6 - 5 * (lines.size() - 1) + n * Lettering.BODY.line(), Skin.INK, false);
            }
        }
        super.extractRenderState(g);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
