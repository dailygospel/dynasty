package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.screen.Book;
import dev.dynasty.mod.client.sound.Score;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.combat.ShieldItem;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.saga.Meals;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** A word of advice the first time something matters, and never again. */
final class Hints {
    private record Hint(String id, Supplier<Boolean> when, Supplier<List<Component>> keys) {
    }

    private static final float STAY = 190;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("dynasty_hints.txt");
    private static final Minecraft CLIENT = Minecraft.getInstance();

    private static final List<Hint> ALL = List.of(
            new Hint("compass", () -> Tale.exists(), List::of),
            new Hint("strike", () -> CLIENT.player.getMainHandItem().getItem() instanceof WeaponItem,
                    () -> List.of(CLIENT.options.keyAttack.getTranslatedKeyMessage(), CLIENT.options.keyUse.getTranslatedKeyMessage())),
            new Hint("shield", () -> CLIENT.player.getInventory().contains(s -> s.getItem() instanceof ShieldItem) && !(CLIENT.player.getOffhandItem().getItem() instanceof ShieldItem),
                    () -> List.of(CLIENT.options.keySwapOffhand.getTranslatedKeyMessage())),
            new Hint("cast", () -> !Known.sheet().orElseThrow().spells().isEmpty(), () -> List.of(Keys.cast())),
            new Hint("journal", Tale::exists, () -> List.of(Keys.page(Book.Page.JOURNAL), Keys.page(Book.Page.MAP), Keys.page(Book.Page.CHARACTER))),
            new Hint("meal", () -> Known.saga().fed(CLIENT.level.getGameTime()) == 0 && CLIENT.player.getInventory().contains(s -> Meals.of(s).isPresent()),
                    () -> List.of(CLIENT.options.keyUse.getTranslatedKeyMessage())),
            new Hint("points", () -> Known.sheet().orElseThrow().points() > 0, () -> List.of(Keys.page(Book.Page.CHARACTER))),
            new Hint("order", () -> !Known.saga().company().people().isEmpty(), () -> List.of(Keys.order())),
            new Hint("whistle", () -> CLIENT.player.getVehicle() instanceof Warhorse, () -> List.of(Keys.whistle())),
            new Hint("lance", () -> CLIENT.player.getVehicle() instanceof Warhorse && CLIENT.player.getMainHandItem().getItem() instanceof WeaponItem w && w.weapon().couched(), List::of));

    private static final Set<String> SEEN = read();
    private static Hint now;
    private static float age;
    private static float quiet = 60;

    private Hints() {
    }

    private static final class Tale {
        static boolean exists() {
            return !Known.saga().quests().entries().isEmpty();
        }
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
        if (!SEEN.add(id)) {
            return;
        }
        try {
            Files.write(FILE, SEEN);
        } catch (IOException e) {
            DynastyMod.LOG.warn("Could not note that a hint was seen", e);
        }
    }

    static void draw(GuiGraphicsExtractor g, float ticks) {
        if (now == null) {
            quiet -= ticks;
            if (quiet > 0 || CLIENT.gui.screen() != null || Notices.hasBanner() || Score.isFighting()) {
                return;
            }
            quiet = 20;
            now = ALL.stream().filter(h -> !SEEN.contains(h.id) && h.when.get()).findFirst().orElse(null);
            age = 0;
            if (now == null) {
                return;
            }
            learn(now.id);
        }
        age += ticks;
        float k = Math.min(Notices.smooth(age / 10), Notices.smooth((STAY - age) / 16));
        if (age > STAY) {
            now = null;
            quiet = 100;
            return;
        }
        Component text = Lettering.BODY.key("dynasty.hint." + now.id,
                now.keys.get().stream().map(c -> Component.literal("[").append(c).append("]").withColor(Skin.GOLD)).toArray());
        int w = Math.min(350, Skin.width(text));
        int x = (g.guiWidth() - w) / 2;
        int y = g.guiHeight() / 4;
        Skin.sprite(g, "panel/banner", x - 50, y - 9, w + 100, 38, Notices.tint(0xFFFFFFFF, k));
        var lines = Skin.lines(text, Lettering.BODY, 350);
        y += lines.size() > 1 ? -2 : 3;
        for (var line : lines) {
            g.text(CLIENT.font, line, (g.guiWidth() - CLIENT.font.width(line)) / 2, y, Notices.tint(Skin.PARCHMENT, k), true);
            y += Lettering.BODY.line();
        }
    }
}
