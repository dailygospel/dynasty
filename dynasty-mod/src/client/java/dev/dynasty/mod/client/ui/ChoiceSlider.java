package dev.dynasty.mod.client.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * A slider that stops only at the listed choices.
 *
 * @param <T> what is chosen
 */
public final class ChoiceSlider<T> extends AbstractSliderButton {
    private final List<T> choices;
    private final Function<T, Component> label;
    private final Consumer<T> onChange;
    private int at;

    /**
     * @param x left edge
     * @param y top edge
     * @param width width
     * @param choices choices, left to right; at least two
     * @param initial the choice to start on
     * @param label text for a choice
     * @param onChange told about each new choice
     */
    public ChoiceSlider(int x, int y, int width, List<T> choices, T initial, Function<T, Component> label, Consumer<T> onChange) {
        super(x, y, width, 20, CommonComponents.EMPTY, 0);
        this.choices = List.copyOf(choices);
        this.label = label;
        this.onChange = onChange;
        this.at = Math.max(0, choices.indexOf(initial));
        this.value = position();
        updateMessage();
    }

    private double position() {
        return at / (double) (choices.size() - 1);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (canChangeValue && (event.isLeft() || event.isRight())) {
            setValue(Math.clamp(at + (event.isLeft() ? -1 : 1), 0, choices.size() - 1) / (double) (choices.size() - 1));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected void applyValue() {
        int next = (int) Math.round(value * (choices.size() - 1));
        if (next != at) {
            at = next;
            onChange.accept(choices.get(at));
        }
        value = position();
    }

    @Override
    protected void updateMessage() {
        setMessage(label.apply(choices.get(at)));
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor g) {
        boolean lit = isHighlighted();
        Skin.sprite(g, isFocused() && lit ? "widget/field_highlighted" : "widget/field", getX(), getY(), getWidth(), getHeight());
        Skin.sprite(g, lit ? "widget/handle_highlighted" : "widget/handle", getX() + (int) (value * (getWidth() - HANDLE_WIDTH)), getY(),
                HANDLE_WIDTH, getHeight());
        extractScrollingStringOverContents(g.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE), getMessage(), 2);
        handleCursor(g);
    }
}
