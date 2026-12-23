package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

/** The game holds its breath. */
public final class PauseMenu extends Screen {
    private static final int WIDTH = 180;
    private static final int STEP = 24;

    /** Creates the screen. */
    public PauseMenu() {
        super(Component.translatable("dynasty.pause.title"));
    }

    @Override
    protected void init() {
        int y = height / 2 - 44;
        button(y, "resume", this::onClose);
        OakButton book = button(y + STEP, "book", () -> minecraft.gui.setScreen(new Book(Book.Page.JOURNAL)));
        book.active = Known.sheet().isPresent();
        button(y + 2 * STEP, "settings", () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
        button(y + 3 * STEP, "leave", () -> minecraft.disconnectFromWorld(Component.translatable("dynasty.pause.saving")));
    }

    private OakButton button(int y, String key, Runnable action) {
        return addRenderableWidget(new OakButton((width - WIDTH) / 2, y, WIDTH, Component.translatable("dynasty.pause." + key), action));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Skin.veil(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int top = height / 2 - 92;
        Skin.board(g, (width - WIDTH) / 2 - 18, top, WIDTH + 36, 158);
        Skin.centred(g, Lettering.TITLE.of(title), width / 2, top + 12, Skin.GOLD, true);
        Skin.rule(g, width / 2 - 80, top + 29, 160, 0xFF8A6A34);
        String place = Known.world().place().show().getString();
        Component where = place.isEmpty() ? Component.translatable("dynasty.pause.day", Known.world().day() + 1)
                : Component.translatable("dynasty.pause.where", Known.world().day() + 1, place);
        Skin.centred(g, Lettering.SMALL.of(where), width / 2, top + 34, Skin.DIM, true);
        super.extractRenderState(g);
    }
}
