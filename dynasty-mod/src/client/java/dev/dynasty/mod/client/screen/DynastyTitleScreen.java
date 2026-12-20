package dev.dynasty.mod.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;

/**
 * M0 spike D: DYNASTY's own main menu, replacing the vanilla title screen.
 *
 * <p>Placeholder visuals (flat colours, vanilla font) per ASSET_GUIDELINES.md §0; final art arrives in M4.
 * "New Campaign" and "Load Campaign" temporarily open the vanilla world list until the campaign wizard (M2) exists.
 */
public final class DynastyTitleScreen extends Screen {
    private static final int BG_TOP = 0xFF1B1410;
    private static final int BG_BOTTOM = 0xFF3A2A1C;
    private static final int GOLD = 0xFFD9B25F;
    private static final int PARCHMENT = 0xFFE8DCC0;
    private static final int BUTTON_W = 200;
    private static final int BUTTON_H = 20;
    private static final int GAP = 4;

    /** Creates the screen. */
    public DynastyTitleScreen() {
        super(Component.translatable("dynasty.menu.title"));
    }

    @Override
    protected void init() {
        int x = (width - BUTTON_W) / 2;
        int y = height / 2 - 10;
        addRenderableWidget(Button.builder(Component.translatable("dynasty.menu.new_campaign"),
                b -> minecraft.gui.setScreen(new SelectWorldScreen(this))).bounds(x, y, BUTTON_W, BUTTON_H).build());
        y += BUTTON_H + GAP;
        Button cont = Button.builder(Component.translatable("dynasty.menu.continue"), b -> { })
                .bounds(x, y, BUTTON_W, BUTTON_H).build();
        cont.active = false;
        addRenderableWidget(cont);
        y += BUTTON_H + GAP;
        addRenderableWidget(Button.builder(Component.translatable("dynasty.menu.load_campaign"),
                b -> minecraft.gui.setScreen(new SelectWorldScreen(this))).bounds(x, y, BUTTON_W, BUTTON_H).build());
        y += BUTTON_H + GAP;
        addRenderableWidget(Button.builder(Component.translatable("dynasty.menu.settings"),
                b -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options))).bounds(x, y, BUTTON_W, BUTTON_H).build());
        y += BUTTON_H + GAP;
        addRenderableWidget(Button.builder(Component.translatable("dynasty.menu.quit"), b -> minecraft.stop())
                .bounds(x, y, BUTTON_W, BUTTON_H).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int cy = height / 2 - 70;
        g.fill(width / 2 - 110, cy - 6, width / 2 + 110, cy - 5, GOLD);
        g.centeredText(font, Component.translatable("dynasty.menu.title"), width / 2, cy + 6, GOLD);
        g.centeredText(font, Component.translatable("dynasty.menu.subtitle"), width / 2, cy + 22, PARCHMENT);
        g.fill(width / 2 - 110, cy + 38, width / 2 + 110, cy + 39, GOLD);
        g.text(font, Component.translatable("dynasty.menu.prealpha"), 4, height - 12, 0xFF8C7A5B);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
