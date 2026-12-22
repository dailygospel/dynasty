package dev.dynasty.mod.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** A line of text set into an iron frame. */
public final class TextField extends EditBox {
    private static final int PAD_X = 6;
    private static final int PAD_Y = 6;

    /**
     * @param font font
     * @param x left edge of the frame
     * @param y top edge of the frame
     * @param width width of the frame, which is 20 high
     * @param label name read to the player by the narrator
     */
    public TextField(Font font, int x, int y, int width, Component label) {
        super(font, x + PAD_X, y + PAD_Y, width - 2 * PAD_X, 20 - 2 * PAD_Y, label);
        setBordered(false);
        setTextColor(Skin.PARCHMENT);
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor g) {
        Skin.sprite(g, isFocused() ? "widget/field_highlighted" : "widget/field", getX() - PAD_X, getY() - PAD_Y,
                getWidth() + 2 * PAD_X, getHeight() + 2 * PAD_Y);
        super.extractWidgetRenderState(g);
    }
}
