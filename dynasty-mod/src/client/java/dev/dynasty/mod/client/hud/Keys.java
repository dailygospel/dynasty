package dev.dynasty.mod.client.hud;

import com.mojang.blaze3d.platform.InputConstants;
import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.screen.Book;
import dev.dynasty.mod.client.screen.CreationScreen;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.rpg.company.Company;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** DYNASTY's keys outside a fight. */
public final class Keys {
    private static KeyMapping cast;
    private static KeyMapping character;
    private static KeyMapping journal;
    private static KeyMapping map;
    private static KeyMapping order;
    private static KeyMapping whistle;
    private static KeyMapping guide;
    private static KeyMapping belongings;
    private static KeyMapping holding;

    private Keys() {
    }

    static void register() {
        cast = key("cast", InputConstants.KEY_R);
        character = key("character", InputConstants.KEY_C);
        journal = key("journal", InputConstants.KEY_J);
        map = key("map", InputConstants.KEY_M);
        order = key("order", InputConstants.KEY_G);
        whistle = key("whistle", InputConstants.KEY_H);
        guide = key("guide", InputConstants.KEY_B);
        belongings = key("belongings", InputConstants.KEY_I);
        holding = key("holding", InputConstants.KEY_K);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(Keys::tick);
    }

    /** Iris reloads its shader pack with R unless told otherwise, which would freeze the game with every spell. Whoever chose a key for it keeps that. */
    private static void clear() {
        KeyMapping reload = KeyMapping.get("iris.keybind.reload");
        if (reload != null && reload.isDefault() && reload.same(cast)) {
            reload.setKey(InputConstants.UNKNOWN);
            KeyMapping.resetMapping();
        }
    }

    private static KeyMapping key(String name, int code) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dynasty." + name, InputConstants.Type.KEYBOARD, code, OwnFight.KEYS));
    }

    private static void tick(Minecraft client) {
        if (client.player == null) {
            return;
        }
        if (client.gui.screen() != null) {
            Wheel.close();
            Orders.close();
            return;
        }
        boolean made = Known.sheet().isPresent();
        page(client, character, made ? Book.Page.CHARACTER : null);
        page(client, journal, made ? Book.Page.JOURNAL : null);
        page(client, map, made ? Book.Page.MAP : null);
        page(client, guide, made ? Book.Page.GUIDE : null);
        page(client, belongings, made ? Book.Page.BELONGINGS : null);
        while (whistle.consumeClick()) {
            if (made) {
                Known.wish(Wish.Kind.WHISTLE, "", 0);
            }
        }
        while (holding.consumeClick()) {
            if (made) {
                Known.wish(Wish.Kind.RULE, "open", 0);
            }
        }
        Orders.tick(client, order);
        while (order.consumeClick()) {
            Company company = Known.saga().company();
            if (!company.people().isEmpty()) {
                Known.wish(Wish.Kind.ORDER, "", (company.order().ordinal() + 1) % Company.Order.values().length);
            }
        }
        Wheel.tick(client, cast);
    }

    private static void page(Minecraft client, KeyMapping key, Book.Page page) {
        while (key.consumeClick()) {
            if (page != null) {
                client.gui.setScreen(new Book(page));
            } else if (Known.isUnmade()) {
                CreationScreen.open(client);
            }
        }
    }

    /** @return whether the key that casts was struck; whoever asks has a use for it, and no spell comes of it */
    public static boolean turned() {
        boolean struck = cast.consumeClick();
        cast.setDown(false);
        return struck;
    }

    /** @return name of the key that opens the books of one's land */
    public static Component holding() {
        return holding.getTranslatedKeyMessage();
    }

    /** @return name of the key that casts */
    public static Component cast() {
        return cast.getTranslatedKeyMessage();
    }

    /** @return name of the key for a page of the book */
    public static Component page(Book.Page page) {
        return of(page).getTranslatedKeyMessage();
    }

    /**
     * @param page page of the book
     * @param event a key
     * @return whether the key belongs to the page
     */
    public static boolean isPage(Book.Page page, net.minecraft.client.input.KeyEvent event) {
        return of(page).matches(event);
    }

    private static KeyMapping of(Book.Page page) {
        return switch (page) {
            case JOURNAL -> journal;
            case MAP -> map;
            case GUIDE -> guide;
            case BELONGINGS -> belongings;
            default -> character;
        };
    }

    /** @return name of the key that calls the horse */
    public static Component whistle() {
        return whistle.getTranslatedKeyMessage();
    }

    /** @return name of the key that orders the company */
    public static Component order() {
        return order.getTranslatedKeyMessage();
    }

    /**
     * Draws a key as it looks on the keyboard.
     *
     * @return width taken
     */
    public static int cap(GuiGraphicsExtractor g, Component key, int x, int y) {
        Component label = Lettering.SMALL.of(key);
        int w = Math.max(13, Skin.width(label) + 8);
        Skin.sprite(g, "hud/key", x, y, w, 13);
        Skin.ink(g, label, x + (w - Skin.width(label)) / 2, y + 2, Skin.INK);
        return w;
    }
}
