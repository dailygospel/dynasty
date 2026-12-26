package dev.dynasty.mod.client.saga;

import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.client.hud.Keys;
import dev.dynasty.mod.client.screen.Book;
import dev.dynasty.mod.client.ui.Skin;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * How things work: the entries of the guide in the traveller's book. The words are in the language file, as
 * {@code dynasty.guide.<name>} and {@code dynasty.guide.<name>.text}.
 */
public enum Lore {
    /** What to do next. */
    PATH("quest", () -> List.of(Keys.page(Book.Page.JOURNAL), Keys.page(Book.Page.MAP))),
    /** Where everything is, and how far one has come. */
    BELONGINGS("stash", () -> List.of(Keys.page(Book.Page.BELONGINGS), Keys.page(Book.Page.JOURNAL))),
    /** Striking, guarding, dodging. */
    FIGHT("one_handed", () -> List.of(attack(), Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage(), OwnFight.dodge())),
    /** Closing wounds. */
    HEALING("restoration", List::of),
    /** What eating is for. */
    FOOD("grain", () -> List.of(Minecraft.getInstance().options.keyUse.getTranslatedKeyMessage())),
    /** Spells and mana. */
    MAGIC("spell", () -> List.of(Keys.cast())),
    /** Skills, levels, perks. */
    GROWTH("level", () -> List.of(Keys.page(Book.Page.CHARACTER))),
    /** Weapons and armour. */
    GEAR("shield", List::of),
    /** Earning and spending. */
    COIN("purse", List::of),
    /** Other people's barrels, and the watch. */
    THEFT("wanted", List::of),
    /** Notice boards. */
    WORK("work", List::of),
    /** Buying, riding, calling. */
    HORSES("horse", () -> List.of(Keys.whistle())),
    /** Companions and soldiers. */
    COMPANY("company", () -> List.of(Keys.order())),
    /** Barrows, mines, lairs, and what lies in them. */
    DELVES("delve", List::of),
    /** Hosts and orders. */
    BATTLES("battle", () -> List.of(Keys.order())),
    /** Walls, and how to get over them. */
    SIEGES("tower", List::of),
    /** Service, oaths, land. */
    CROWNS("crown", List::of),
    /** Wars, treaties, and being heard at court. */
    COURT("influence", List::of),
    /** Ruling and building. */
    HOLDING("castle", () -> List.of(Keys.holding())),
    /** A crown of one's own. */
    REALM("throne", () -> List.of(Keys.page(Book.Page.REALM))),
    /** Digging, building, crafting. */
    LAND("tools", List::of);

    private static Lore latest = PATH;

    private final String icon;
    private final Supplier<List<Component>> keys;

    Lore(String icon, Supplier<List<Component>> keys) {
        this.icon = icon;
        this.keys = keys;
    }

    private static Component attack() {
        return Minecraft.getInstance().options.keyAttack.getTranslatedKeyMessage();
    }

    /** @return emblem beside it */
    public String icon() {
        return icon;
    }

    private String key() {
        return "dynasty.guide." + name().toLowerCase(Locale.ROOT);
    }

    /** @return what it is about */
    public Component title() {
        return Component.translatable(key());
    }

    /** @return the explanation, with the keys as they are set just now */
    public Component text() {
        return Component.translatable(key() + ".text", keys.get().stream().map(k -> Component.literal("[").append(k).append("]").withColor(Skin.WAX)).toArray());
    }

    /** @return the entry the guide opens at: whatever was read or hinted at last */
    public static Lore latest() {
        return latest;
    }

    /** @param now the entry the guide should open at */
    public static void latest(Lore now) {
        latest = now;
    }
}
