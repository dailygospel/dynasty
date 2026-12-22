package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/** The end of a life: in Ironblood it is the end of the campaign too. */
public final class DefeatScreen extends Screen {
    private final boolean last;
    private float shown;

    /** @param last whether there is no coming back */
    public DefeatScreen(boolean last) {
        super(Component.translatable("dynasty.defeat.title"));
        this.last = last;
    }

    /** @return whether a screen is the one this replaces */
    public static boolean replaces(Screen screen) {
        return screen instanceof DeathScreen;
    }

    @Override
    protected void init() {
        int y = height / 2 + 30;
        if (!last) {
            addRenderableWidget(new OakButton(width / 2 - 90, y, 180, Component.translatable("dynasty.defeat.rise"), () -> {
                minecraft.player.respawn();
                minecraft.gui.setScreen(null);
            }));
        }
        addRenderableWidget(new OakButton(width / 2 - 90, y + 24, 180, Component.translatable("dynasty.pause.leave"),
                () -> minecraft.disconnectFromWorld(Component.translatable("dynasty.pause.saving"))));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        shown = Math.min(1, shown + minecraft.getDeltaTracker().getRealtimeDeltaTicks() * 0.03F);
        g.fill(0, 0, width, height, ARGB.color((int) (225 * shown), 0x0C0504));
        Skin.sprite(g, "panel/vignette", 0, 0, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        Skin.centred(g, Lettering.DISPLAY.of(title), width / 2, height / 2 - 50, 0xFFB4302A, true);
        Skin.rule(g, width / 2 - 110, height / 2 - 12, 220, 0xFF8A6A34);
        String name = Known.sheet().map(s -> s.name()).orElse("");
        Skin.centred(g, Lettering.ITALIC.key(last ? "dynasty.defeat.last" : "dynasty.defeat.text", name, Known.world().day() + 1), width / 2, height / 2 - 4, Skin.PARCHMENT, true);
        super.extractRenderState(g);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
