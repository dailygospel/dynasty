package dev.dynasty.mod.client.ui;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;

/** DYNASTY's typefaces: hand-drawn medieval capitals for titles, Minecraft's own letters for everything that is read. */
public enum Lettering {
    /** The name of the game and of great places. */
    DISPLAY(32),
    /** Headings. */
    TITLE(14),
    /** Small headings. */
    CAPTION(10),
    /** Running text. */
    BODY(10),
    /** Side notes. */
    SMALL(9),
    /** Voices and asides. */
    ITALIC(10),
    /** Labels and names. */
    BOLD(10);

    private final FontDescription font;
    private final int line;

    Lettering(int line) {
        this.font = new FontDescription.Resource(DynastyMod.id(name().toLowerCase(java.util.Locale.ROOT)));
        this.line = line;
    }

    /** @return height of a line */
    public int line() {
        return line;
    }

    /**
     * @param text any text
     * @return the same text in this typeface
     */
    public MutableComponent of(Component text) {
        return Component.empty().withStyle(s -> s.withFont(font)).append(text);
    }

    /**
     * @param key translation key
     * @param args what fills its gaps
     * @return the text in this typeface
     */
    public MutableComponent key(String key, Object... args) {
        return of(Component.translatable(key, args));
    }

    /**
     * @param text any text
     * @return the same text in this typeface
     */
    public MutableComponent plain(String text) {
        return of(Component.literal(text));
    }
}
