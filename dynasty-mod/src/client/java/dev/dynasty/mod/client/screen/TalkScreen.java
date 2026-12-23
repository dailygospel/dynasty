package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;

/** A conversation: the words appear as they are spoken, the answers once they are said. */
public final class TalkScreen extends Screen {
    private static final float LETTERS = 2.1F;
    /** Letters between one sound of a voice and the next. */
    private static final int BREATH = 70;
    private static final int ROW = 15;

    private Topics.Say say;
    private List<FormattedCharSequence> lines = List.of();
    private int letters;
    private float spoken;
    private float bars;
    private boolean answered;
    private int left;
    private int top;
    private int wide;
    private int tall;

    private TalkScreen(Topics.Say say) {
        super(say.name().show());
        this.say = say;
    }

    /** Lets somebody speak. */
    public static void show(Minecraft client, Topics.Say say) {
        if (client.gui.screen() instanceof TalkScreen t) {
            t.say = say;
            t.answered = false;
            t.spoken = 0;
            t.rebuildWidgets();
        } else {
            client.gui.setScreen(new TalkScreen(say));
        }
        Chimes.page();
    }

    /** Ends the conversation. */
    public static void end(Minecraft client) {
        if (client.gui.screen() instanceof TalkScreen t) {
            t.answered = true;
            client.gui.setScreen(null);
        }
    }

    @Override
    protected void init() {
        wide = Math.min(360, width - 24);
        lines = Skin.lines(say.text().show(), Lettering.BODY, wide - 28);
        letters = lines.stream().mapToInt(TalkScreen::length).sum();
        int answers = say.answers().size() * ROW;
        tall = 32 + lines.size() * Lettering.BODY.line() + 8 + answers + 8;
        left = (width - wide) / 2;
        top = height - tall - 20;
        if (isSaid()) {
            offer();
        }
    }

    private boolean isSaid() {
        return spoken >= letters;
    }

    private void offer() {
        int y = top + tall - 8 - say.answers().size() * ROW;
        for (int i = 0; i < say.answers().size(); i++) {
            Topics.Answer a = say.answers().get(i);
            int number = i + 1;
            Area area = new Area(left + 10, y, wide - 20, ROW, a.text().show(), (g, w, lit) -> answer(g, w, a, number, lit), () -> choose(a));
            area.active = a.open();
            addRenderableWidget(area);
            y += ROW;
        }
    }

    private static void answer(GuiGraphicsExtractor g, Area w, Topics.Answer a, int number, boolean lit) {
        int x = w.getX();
        int y = w.getY();
        if (lit) {
            g.fill(x, y, x + w.getWidth(), y + ROW - 1, 0x38D9B25F);
            g.fill(x, y, x + 2, y + ROW - 1, Skin.GOLD);
        }
        int colour = !a.open() ? 0xFF7C7064 : lit ? 0xFFFFF0C8 : Skin.PARCHMENT;
        Skin.text(g, Lettering.SMALL.plain(number + "."), x + 7, y + 3, a.open() ? Skin.GOLD : colour);
        Component needs = needs(a.needs());
        int end = x + 20;
        if (needs != null) {
            Component tag = Lettering.SMALL.of(needs);
            Skin.text(g, tag, end, y + 3, a.open() ? 0xFF9CC58A : 0xFFC06A56);
            end += Skin.width(tag) + 5;
        }
        Component text = Lettering.BODY.of(a.text().show());
        FormattedCharSequence line = Minecraft.getInstance().font.split(text, x + w.getWidth() - end - 4).getFirst();
        g.text(Minecraft.getInstance().font, line, end, y + 2, colour, true);
    }

    /** What an answer takes: a talent like {@code presence 5}, or money. */
    private static Component needs(String needs) {
        if (needs.isEmpty()) {
            return null;
        }
        String[] p = needs.split(" ");
        Component what = p[0].equals("coin") ? Coins.of(Long.parseLong(p[1])) : Component.translatable("dynasty.talent." + p[0], p[1]);
        return Component.literal("[").append(what).append("]");
    }

    private void choose(Topics.Answer a) {
        if (!answered && a.open()) {
            answered = true;
            clearWidgets();
            Known.wish(Wish.Kind.ANSWER, "", a.index());
        }
    }

    private void hurry() {
        if (!isSaid()) {
            spoken = letters;
            offer();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int n = event.key() - '1';
        if (event.key() == ' ' || event.key() == 257) {
            if (!isSaid()) {
                hurry();
                return true;
            }
            if (say.answers().size() == 1) {
                choose(say.answers().getFirst());
                return true;
            }
        }
        if (n >= 0 && n < say.answers().size() && isSaid()) {
            Chimes.click();
            choose(say.answers().get(n));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (!isSaid()) {
            hurry();
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override
    public void onClose() {
        if (!answered) {
            answered = true;
            Known.wish(Wish.Kind.ANSWER, "", -1);
        }
        super.onClose();
    }

    /** @return somebody to look at while talking; null if nobody is */
    public static Entity partner(Minecraft client) {
        return client.gui.screen() instanceof TalkScreen t && t.say.who() >= 0 && client.level != null ? client.level.getEntity(t.say.who()) : null;
    }

    /**
     * @param who anybody
     * @param now ticks
     * @return whether their mouth is open at this moment, because they are saying something
     */
    public static boolean speaks(Minecraft client, Entity who, float now) {
        return client.gui.screen() instanceof TalkScreen t && t.say.who() == who.getId() && !t.isSaid() && Math.floorMod((int) (now / 2.2F) * 7919, 13) > 5;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        float ticks = Math.min(3, minecraft.getDeltaTracker().getRealtimeDeltaTicks());
        bars = Math.min(1, bars + ticks * 0.12F);
        // Black bars close in on the two who talk.
        int bar = Math.round(18 * bars * (2 - bars));
        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar, width, height, 0xFF000000);
        g.fillGradient(0, height / 2, width, height - bar, 0x00000000, 0xA0000000);
        if (!isSaid()) {
            float before = spoken;
            spoken += LETTERS * ticks;
            Entity who = partner(minecraft);
            if (who != null && (before == 0 || (int) (before / BREATH) != (int) (spoken / BREATH))) {
                Chimes.murmur(who);
            }
            if (isSaid()) {
                offer();
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        Skin.board(g, left, top, wide, tall);
        Component name = Lettering.TITLE.of(say.name().show());
        Skin.text(g, name, left + 14, top + 8, Skin.GOLD);
        Component role = Lettering.SMALL.of(say.title().show());
        if (!role.getString().equals(name.getString())) {
            Skin.text(g, role, left + 14 + Skin.width(name) + 7, top + 13, Skin.DIM);
        }
        Skin.rule(g, left + 10, top + 25, wide - 20, 0xFF8A6A34);
        int y = top + 32;
        int still = (int) spoken;
        for (FormattedCharSequence line : lines) {
            if (still <= 0) {
                break;
            }
            g.text(font, first(line, still), left + 14, y, Skin.PARCHMENT, true);
            still -= length(line);
            y += Lettering.BODY.line();
        }
        super.extractRenderState(g);
    }

    private static int length(FormattedCharSequence line) {
        int[] n = {0};
        line.accept((i, style, c) -> {
            n[0]++;
            return true;
        });
        return n[0];
    }

    private static FormattedCharSequence first(FormattedCharSequence line, int count) {
        return sink -> {
            int[] n = {0};
            return line.accept((i, style, c) -> n[0]++ >= count || sink.accept(i, style, c));
        };
    }
}
