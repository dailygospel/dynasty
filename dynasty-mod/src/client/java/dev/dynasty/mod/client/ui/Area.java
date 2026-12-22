package dev.dynasty.mod.client.ui;

import dev.dynasty.mod.client.sound.Chimes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** Something to point at and choose that draws itself: a line in a list, a tab, a place on a wheel. */
public final class Area extends AbstractButton {
    /** Draws an area. */
    public interface Painter {
        /**
         * @param g canvas
         * @param area the area
         * @param lit whether it is pointed at
         */
        void paint(GuiGraphicsExtractor g, Area area, boolean lit);
    }

    private final Painter painter;
    private final Runnable action;

    /**
     * @param x left edge
     * @param y top edge
     * @param width width
     * @param height height
     * @param label what a narrator calls it
     * @param painter draws it
     * @param action what choosing it does
     */
    public Area(int x, int y, int width, int height, Component label, Painter painter, Runnable action) {
        super(x, y, width, height, label);
        this.painter = painter;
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
        painter.paint(g, this, active && isHighlighted());
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
