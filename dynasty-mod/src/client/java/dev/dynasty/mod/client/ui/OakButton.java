package dev.dynasty.mod.client.ui;

import dev.dynasty.mod.client.sound.Chimes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** An oak button bound in iron, gilded while the player points at it. */
public final class OakButton extends AbstractButton {
    private final Runnable action;

    /**
     * @param x left edge
     * @param y top edge
     * @param width width
     * @param label label
     * @param action what pressing it does
     */
    public OakButton(int x, int y, int width, Component label, Runnable action) {
        super(x, y, width, 20, Lettering.BOLD.of(label));
        this.action = action;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        action.run();
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        Chimes.click();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g) {
        Skin.sprite(g, !active ? "widget/button_disabled" : isHighlighted() ? "widget/button_highlighted" : "widget/button",
                getX(), getY(), getWidth(), getHeight());
        Skin.centred(g, Skin.fit(getMessage(), getWidth() - 6, Lettering.BODY, Lettering.SMALL), getX() + getWidth() / 2, getY() + (getHeight() - 9) / 2, !active ? 0xFF8C8074 : isHighlighted() ? 0xFFFFF0C8 : Skin.PARCHMENT, true);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
