package dev.dynasty.mod.client.hud;

import dev.dynasty.combat.Grade;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.saga.Lore;
import dev.dynasty.mod.client.saga.Tales;
import dev.dynasty.mod.client.screen.Book;
import dev.dynasty.mod.client.sound.Score;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.saga.Meals;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.standing.Rank;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;

/** A word of advice the first time something matters, and never again. */
public final class Hints {
    private record Hint(String id, Lore more, Supplier<Boolean> when, Supplier<List<Component>> keys) {
    }

    private static final float STAY = 190;
    /** What the cheapest horse costs, in pence. */
    private static final long HORSE = 3200;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("dynasty_hints.txt");
    private static final Minecraft CLIENT = Minecraft.getInstance();

    private static final List<Hint> ALL = List.of(
            new Hint("compass", Lore.PATH, () -> Tales.followed() != null, List::of),
            new Hint("guide", Lore.PATH, () -> true, () -> List.of(Keys.page(Book.Page.GUIDE))),
            new Hint("whistle", Lore.HORSES, () -> Known.saga().horse().isPresent(), () -> List.of(Keys.whistle())),
            new Hint("strike", Lore.FIGHT, () -> CLIENT.player.getMainHandItem().getItem() instanceof WeaponItem,
                    () -> List.of(CLIENT.options.keyAttack.getTranslatedKeyMessage(), CLIENT.options.keyUse.getTranslatedKeyMessage())),
            new Hint("dodge", Lore.FIGHT, () -> CLIENT.player.getMainHandItem().getItem() instanceof WeaponItem, () -> List.of(OwnFight.dodge())),
            new Hint("homespun", Lore.GEAR, () -> CLIENT.player.getMainHandItem().is(ItemTags.SWORDS) && Homespun.is(CLIENT.player.getMainHandItem()), List::of),
            new Hint("wounds", Lore.HEALING, () -> CLIENT.player.getHealth() < CLIENT.player.getMaxHealth() * 0.7F, List::of),
            new Hint("shield", Lore.GEAR, () -> CLIENT.player.getInventory().contains(s -> s.getItem() instanceof ShieldItem) && !(CLIENT.player.getOffhandItem().getItem() instanceof ShieldItem),
                    () -> List.of(CLIENT.options.keySwapOffhand.getTranslatedKeyMessage())),
            new Hint("forge", Lore.GEAR, () -> CLIENT.player.getInventory().countItem(DynastyItems.STEEL) >= 2, List::of),
            new Hint("cast", Lore.MAGIC, () -> !Known.sheet().orElseThrow().spells().isEmpty(), () -> List.of(Keys.cast())),
            new Hint("journal", Lore.PATH, () -> !Known.saga().quests().entries().isEmpty(),
                    () -> List.of(Keys.page(Book.Page.JOURNAL), Keys.page(Book.Page.MAP), Keys.page(Book.Page.CHARACTER))),
            new Hint("meal", Lore.FOOD, () -> Known.saga().fed(CLIENT.level.getGameTime()) == 0 && CLIENT.player.getInventory().contains(s -> Meals.of(s).isPresent()),
                    () -> List.of(CLIENT.options.keyUse.getTranslatedKeyMessage())),
            new Hint("town", Lore.COIN, () -> Known.world().zone().equals("town"), List::of),
            new Hint("work", Lore.WORK, () -> !Known.world().works().isEmpty(), List::of),
            new Hint("horse", Lore.HORSES, () -> Known.saga().horse().filter(m -> !m.isHumble()).isEmpty() && Known.sheet().orElseThrow().purse() >= HORSE, List::of),
            new Hint("wild", Lore.HORSES, () -> !CLIENT.level.getEntitiesOfClass(Warhorse.class, CLIENT.player.getBoundingBox().inflate(24), Warhorse::isWild).isEmpty(),
                    () -> List.of(CLIENT.options.keyUse.getTranslatedKeyMessage())),
            new Hint("points", Lore.GROWTH, () -> Known.sheet().orElseThrow().points() > 0, () -> List.of(Keys.page(Book.Page.CHARACTER))),
            new Hint("perk", Lore.GROWTH, () -> Known.sheet().filter(s -> Arrays.stream(Skill.values()).anyMatch(k -> s.open(k) > 0)).isPresent(), () -> List.of(Keys.page(Book.Page.CHARACTER))),
            new Hint("delve", Lore.DELVES, () -> Known.world().zone().equals("delve"), List::of),
            new Hint("enchant", Lore.GEAR, () -> Known.saga().rank().compareTo(Rank.LORD) >= 0 && Make.of(CLIENT.player.getMainHandItem()).compareTo(Grade.MASTERWORK) >= 0, List::of),
            new Hint("realm", Lore.REALM, () -> !Known.throne().realm().isEmpty(), () -> List.of(Keys.page(Book.Page.REALM))),
            new Hint("aether", Lore.REALM, () -> Known.throne().arcane().aether() > 0, () -> List.of(Keys.page(Book.Page.REALM))),
            new Hint("belongings", Lore.BELONGINGS, () -> !Known.saga().chronicle().stashes().isEmpty(), () -> List.of(Keys.page(Book.Page.BELONGINGS))),
            new Hint("order", Lore.COMPANY, () -> !Known.saga().company().people().isEmpty(), () -> List.of(Keys.order())),
            new Hint("crown", Lore.CROWNS, () -> Known.saga().standing().isHired(), List::of),
            new Hint("lance", Lore.HORSES, () -> CLIENT.player.getVehicle() instanceof Warhorse && CLIENT.player.getMainHandItem().getItem() instanceof WeaponItem w && w.weapon().couched(), List::of));

    private static final Set<String> SEEN = read();
    private static Hint now;
    private static float age;
    private static int bottom;
    private static float quiet = 60;

    private Hints() {
    }

    /** Everything is explained once more, as it comes up. */
    public static void again() {
        SEEN.clear();
        now = null;
        quiet = 20;
        write();
    }

    private static Set<String> read() {
        try {
            return Files.exists(FILE) ? new HashSet<>(Files.readAllLines(FILE)) : new HashSet<>();
        } catch (IOException e) {
            DynastyMod.LOG.warn("Could not read which hints were seen", e);
            return new HashSet<>();
        }
    }

    /** @return whether the player has been told something, or has found it out */
    static boolean knows(String id) {
        return SEEN.contains(id);
    }

    /** @param id what nobody needs to tell the player any more */
    static void learn(String id) {
        if (SEEN.add(id)) {
            write();
        }
    }

    private static void write() {
        try {
            Files.write(FILE, SEEN);
        } catch (IOException e) {
            DynastyMod.LOG.warn("Could not note which hints were seen", e);
        }
    }

    /** @return where there is room below the hint; 0 if there is none */
    static int below() {
        return now == null ? 0 : bottom;
    }

    private static Component words(Hint h) {
        return Lettering.BODY.key("dynasty.hint." + h.id, h.keys.get().stream().map(c -> Component.literal("[").append(c).append("]").withColor(Skin.GOLD)).toArray());
    }

    static void draw(GuiGraphicsExtractor g, float ticks) {
        if (now == null) {
            quiet -= ticks;
            if (quiet > 0 || !Pref.HINTS.isOn() || CLIENT.gui.screen() != null || Notices.hasAny() || Score.isFighting() || BattleHud.isOn() || BattleHud.read() > 0) {
                return;
            }
            quiet = 20;
            now = ALL.stream().filter(h -> !SEEN.contains(h.id) && h.when.get()).findFirst().orElse(null);
            age = 0;
            if (now == null) {
                return;
            }
            learn(now.id);
            Lore.latest(now.more);
            CLIENT.getNarrator().saySystemQueued(words(now));
        }
        if (Wheel.shown() > 0) {
            // It lies where the words are, and is soon closed.
            return;
        }
        age += ticks;
        if (BattleHud.isOn() || BattleHud.read() > 0) {
            // The state of a battle stands in the same place, and matters more.
            age = Math.max(age, Notices.stay(STAY) - 16);
        }
        float k = Math.min(Notices.smooth(age / 10), Notices.smooth((Notices.stay(STAY) - age) / 16));
        if (age > Notices.stay(STAY)) {
            now = null;
            quiet = 100;
            return;
        }
        Component text = words(now);
        // Between the story on the left and the news on the right.
        int room = Math.clamp(g.guiWidth() - 226, 200, 350);
        int w = Math.min(room, Skin.width(text));
        int x = (g.guiWidth() - w) / 2;
        int y = g.guiHeight() / 4;
        var lines = Skin.lines(text, Lettering.BODY, room);
        int h = 13 + Math.max(2, lines.size()) * Lettering.BODY.line();
        bottom = y - 8 + h + 3;
        Skin.plate(g, x - 9, y - 8, w + 18, h, Notices.tint(0xFFFFFFFF, k));
        y += lines.size() > 1 ? -2 : 3;
        for (var line : lines) {
            g.text(CLIENT.font, line, (g.guiWidth() - CLIENT.font.width(line)) / 2, y, Notices.tint(Skin.PARCHMENT, k), true);
            y += Lettering.BODY.line();
        }
    }
}
