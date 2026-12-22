package dev.dynasty.mod.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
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
        super(x, y, width, 20, label);
        this.action = action;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        action.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g) {
        Skin.sprite(g, !active ? "widget/button_disabled" : isHighlighted() ? "widget/button_highlighted" : "widget/button",
                getX(), getY(), getWidth(), getHeight());
        extractDefaultLabel(g.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
