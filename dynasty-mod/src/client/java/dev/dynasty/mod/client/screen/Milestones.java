package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.saga.Tales;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.worldgen.LiveLand;
import dev.dynasty.rpg.chronicle.Chronicle;
import dev.dynasty.rpg.chronicle.Progress;
import dev.dynasty.rpg.story.QuestLog;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The first entry of the journal: how far one has come in everything there is to get on with. */
final class Milestones {
    /** The entry's name among the stories. */
    static final String ROAD = "road";

    private static final int ROW = 19;

    private Milestones() {
    }

    /** @return the entry as the journal lists it */
    static Tales.Tale tale() {
        return new Tales.Tale(ROAD, ROAD, Component.translatable("dynasty.road"), Component.empty(), List.of(), QuestLog.State.ACTIVE, false);
    }

    /** Settlements that still stand, outlaw camps, the vault and all that lies under the land: every place the game greets one in. */
    private static int places() {
        if (!LiveLand.isBound()) {
            return 0;
        }
        return (int) (LiveLand.model().plans().stream().filter(p -> !p.info().ruined()).count()
                + LiveLand.model().map().pointsOfInterest().stream().filter(p -> p.kind() == PointOfInterest.Kind.BANDIT_HIDEOUT).count())
                + LiveLand.model().delves().size() + 1;
    }

    static void draw(GuiGraphicsExtractor g, int x, int y, int w, int end) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.road"), x, y, Skin.WAX);
        y += 18;
        for (Progress p : Progress.all(Known.saga(), Campaign.rules(), places())) {
            row(g, p, x, y, w);
            y += ROW;
        }
        y += 3;
        Skin.ink(g, Lettering.CAPTION.key("dynasty.road.deeds"), x, y, Skin.FADED);
        y += 13;
        Chronicle c = Known.saga().chronicle();
        int half = w / 2;
        deed(g, "one_handed", Component.translatable("dynasty.road.foes", c.times(Chronicle.Feat.FOES)), x, y, half);
        deed(g, "work", Component.translatable("dynasty.road.work", c.times(Chronicle.Feat.WORK)), x + half, y, half);
        if (y + 26 <= end) {
            deed(g, "battle", Component.translatable("dynasty.road.battles", c.times(Chronicle.Feat.BATTLES), c.times(Chronicle.Feat.VICTORIES)), x, y + 14, half);
            deed(g, "you", Component.translatable("dynasty.road.days", Known.world().day() + 1), x + half, y + 14, half);
        }
    }

    private static void deed(GuiGraphicsExtractor g, String icon, Component text, int x, int y, int half) {
        Skin.emblem(g, icon, x, y - 2, 12);
        Skin.ink(g, Skin.fit(text, half - 20, Lettering.SMALL), x + 16, y, Skin.INK);
    }

    private static void row(GuiGraphicsExtractor g, Progress p, int x, int y, int w) {
        String key = "dynasty.road." + p.of().name().toLowerCase(Locale.ROOT);
        Skin.emblem(g, icon(p.of()), x, y, 16);
        Component value = value(p);
        Skin.ink(g, Lettering.BOLD.of(name(p, key)), x + 21, y + 1, Skin.INK);
        Skin.right(g, Lettering.SMALL.of(value), x + w, y + 1, p.isDone() ? Skin.good() : Skin.FADED, false);
        int full = w - 21;
        g.fill(x + 21, y + 12, x + w, y + 15, 0x40A8752A);
        g.fill(x + 21, y + 12, x + 21 + (int) Math.round(full * p.share()), y + 15, p.isDone() ? Skin.good() : 0xFFA8752A);
        if (g.mouseX() >= x && g.mouseX() < x + w && g.mouseY() >= y && g.mouseY() < y + ROW) {
            String tip = key + (p.of() == Progress.Matter.RANK && p.isDone() ? ".done" : ".tip");
            g.setTooltipForNextFrame(Minecraft.getInstance().font, Skin.lines(Component.translatable(tip), Lettering.BODY, 200), g.mouseX(), g.mouseY());
        }
    }

    private static Component name(Progress p, String key) {
        return switch (p.of()) {
            case STORY -> Component.translatableWithFallback("dynasty.quest." + Progress.STORY, Campaign.rules().quests().get(Progress.STORY).title());
            case RANK -> {
                Component now = Component.translatable("dynasty.rank." + Known.saga().rank().key());
                yield p.isDone() ? now : Component.translatable(key, now, Component.translatable("dynasty.rank." + Progress.next(Known.saga().rank()).key()));
            }
            case LEVEL -> Component.translatable(key, Known.sheet().orElseThrow().level());
            default -> Component.translatable(key);
        };
    }

    private static Component value(Progress p) {
        return switch (p.of()) {
            case STORY -> p.isDone() ? Component.translatable("dynasty.road.story.done") : Known.saga().quests().entries().containsKey(Progress.STORY)
                    ? Component.translatable("dynasty.road.story.step", p.have() + 1, p.most()) : Component.translatable("dynasty.road.story.none");
            case LEVEL -> Component.translatable("dynasty.road.percent", p.have());
            case RANK -> p.isDone() ? Component.translatable("dynasty.book.renown", Known.sheet().orElseThrow().renown()) : Component.translatable("dynasty.road.of", p.have(), p.most());
            default -> Component.translatable("dynasty.road.of", p.have(), p.most());
        };
    }

    private static String icon(Progress.Matter of) {
        return switch (of) {
            case STORY -> "quest";
            case SIDES -> "side";
            case PLACES -> "place";
            case RANK -> "crown";
            case LEVEL -> "level";
            case PERKS -> "perk";
            case SPELLS -> "spell";
        };
    }
}
