package dev.dynasty.mod.client.prefs;

import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/**
 * Something players can set to their liking. The words are in the language file: {@code dynasty.setting.<name>}, the same with
 * {@code .tip}, and {@code .<value>} for values that are more than a number.
 */
public enum Pref {
    /** How hard the view is shaken by blows, in percent. */
    SHAKE(Page.COMFORT, 100, 0, 25, 50, 75, 100),
    /** Whether light may flare up at full strength. */
    FLASH(Page.COMFORT, 1, 0, 1),
    /** Whether the wheels stay open after their key was let go, until it is struck again. */
    WHEEL(Page.COMFORT, 0, 0, 1),
    /** How fast people speak: 0 slowly, 1 as they do, 2 fast, 3 all at once. */
    SPEECH(Page.READING, 1, 0, 1, 2, 3),
    /** How long news and advice stay on the screen, in percent. */
    NEWS(Page.READING, 100, 100, 150, 200, 300),
    /** Whether advice is given. */
    HINTS(Page.READING, 1, 0, 1),
    /** Whether words over the world lie on a dark ground. */
    GROUND(Page.READING, 0, 0, 1),
    /** Whether the star clock is on the screen. */
    CLOCK(Page.READING, 1, 0, 1),
    /** Whether good and bad are blue and orange rather than green and red. */
    COLOURS(Page.READING, 0, 0, 1),
    /** Pictures a second to be held; 0 to leave everything as it is. */
    PACE(Page.PACE, 60, 0, 30, 45, 60, 90, 120),
    /** How much of all sparks, smoke and dust there is, in percent. */
    SPLENDOUR(Page.PACE, 100, 25, 50, 75, 100),
    /** From how far people are seen in full detail, in percent. */
    DETAIL(Page.PACE, 100, 50, 75, 100, 150, 200);

    /** Pages of the settings. */
    public enum Page {
        /** What makes some people ill or is hard on the hands. */
        COMFORT,
        /** Words and colours. */
        READING,
        /** Beauty against speed. */
        PACE;

        /** @return its name */
        public Component title() {
            return Component.translatable("dynasty.setting.page." + name().toLowerCase(Locale.ROOT));
        }
    }

    private final Page page;
    private final int normal;
    private final List<Integer> choices;

    Pref(Page page, int normal, Integer... choices) {
        this.page = page;
        this.normal = normal;
        this.choices = List.of(choices);
    }

    /** @return the page it stands on */
    public Page page() {
        return page;
    }

    /** @return what it is unless somebody changes it */
    public int normal() {
        return normal;
    }

    /** @return all it can be, in order */
    public List<Integer> choices() {
        return choices;
    }

    /** @return name of it in files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return what it is set to */
    public int get() {
        return Prefs.get(this);
    }

    /** @return whether something that is on or off is on */
    public boolean isOn() {
        return get() != 0;
    }

    /** @return what it is set to, as a share of the whole */
    public float share() {
        return get() / 100F;
    }
}
