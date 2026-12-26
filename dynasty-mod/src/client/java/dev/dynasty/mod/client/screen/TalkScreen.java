package dev.dynasty.mod.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.dynasty.mod.client.prefs.Pref;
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
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;

/** A conversation: the words appear as they are spoken, the answers once they are said. */
public final class TalkScreen extends Screen {
    /** Letters that appear in a tick, by how fast the player wants people to speak. */
    private static final float[] SPEED = {1.1F, 2.1F, 4.5F};
    /** Letters between one sound of a voice and the next. */
    private static final int BREATH = 70;
    private static final int ROW = 15;
    /** What a second line of an answer adds. */
    private static final int MORE = 11;

    private Topics.Say say;
    private List<FormattedCharSequence> lines = List.of();
    private List<List<FormattedCharSequence>> replies = List.of();
    private int letters;
    private float spoken;
    private float bars;
    private boolean answered;
    private int left;
    private int top;
    private int wide;
    private int tall;
    /** Room for the title on a line of its own, if it does not fit beside the name. */
    private int extra;

    /** Height of the black bars. */
    private static final int BAR = 18;
    /** What an oath adds to it; this covers the hotbar and all that stands above it. */
    private static final int KNEELING = 27;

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
            t.triggerImmediateNarration(false);
        } else {
            client.gui.setScreen(new TalkScreen(say));
        }
        Chimes.page();
    }

    /** @return what is being said */
    public String words() {
        return say.text().show().getString();
    }

    /** A narrator reads out who speaks and what they say. */
    @Override
    public Component getNarrationMessage() {
        return Component.empty().append(say.name().show()).append(": ").append(say.text().show());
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
        replies = say.answers().stream().map(a -> font.split(words(a), wide - 46)).toList();
        extra = isTitled() && 28 + Skin.width(name()) + 7 + Skin.width(role()) > wide ? 11 : 0;
        tall = 32 + extra + lines.size() * Lettering.BODY.line() + 8 + answersTall() + 8;
        left = (width - wide) / 2;
        top = Math.max(4, height - tall - 20);
        if (isSaid()) {
            offer();
        }
    }

    private Component name() {
        return Skin.fit(say.name().show(), wide - 28, Lettering.TITLE, Lettering.BOLD);
    }

    private Component role() {
        return Skin.fit(say.title().show(), wide - 28, Lettering.SMALL);
    }

    private boolean isTitled() {
        return !say.title().show().getString().equals(say.name().show().getString());
    }

    private static int tall(List<FormattedCharSequence> reply) {
        return ROW + (reply.size() - 1) * MORE;
    }

    private int answersTall() {
        return replies.stream().mapToInt(TalkScreen::tall).sum();
    }

    private boolean isSaid() {
        return spoken >= letters;
    }

    private void offer() {
        int y = top + tall - 8 - answersTall();
        for (int i = 0; i < say.answers().size(); i++) {
            Topics.Answer a = say.answers().get(i);
            int number = i + 1;
            List<FormattedCharSequence> reply = replies.get(i);
            Area area = new Area(left + 10, y, wide - 20, tall(reply), a.text().show(), (g, w, lit) -> answer(g, w, a, reply, number, lit), () -> choose(a));
            area.active = a.open();
            addRenderableWidget(area);
            y += tall(reply);
        }
    }

    private static void answer(GuiGraphicsExtractor g, Area w, Topics.Answer a, List<FormattedCharSequence> reply, int number, boolean lit) {
        int x = w.getX();
        int y = w.getY();
        if (lit) {
            g.fill(x, y, x + w.getWidth(), y + w.getHeight() - 1, 0x38D9B25F);
            g.fill(x, y, x + 2, y + w.getHeight() - 1, Skin.GOLD);
        }
        int colour = !a.open() ? 0xFF7C7064 : lit ? 0xFFFFF0C8 : Skin.PARCHMENT;
        Skin.text(g, Lettering.SMALL.plain(number + "."), x + 7, y + 3, a.open() ? Skin.GOLD : colour);
        for (int i = 0; i < reply.size(); i++) {
            g.text(Minecraft.getInstance().font, reply.get(i), x + 20, y + 2 + i * MORE, colour, true);
        }
    }

    /** The answer, and before it what it takes and what the chances are. */
    private static Component words(Topics.Answer a) {
        MutableComponent out = Component.empty();
        if (!a.needs().isEmpty()) {
            MutableComponent needs = Component.literal("[");
            for (String need : a.needs().split(",")) {
                needs.append(needs.getSiblings().isEmpty() ? Component.empty() : Component.literal(", ")).append(need(need));
            }
            out.append(Lettering.SMALL.of(needs.append("] ")).copy().withColor(a.open() ? Skin.fair() : Skin.foul()));
        }
        if (!a.way().isEmpty()) {
            Component way = a.odds() == 0 ? Component.translatable("dynasty.way." + a.way() + ".spent") : Component.translatable("dynasty.way." + a.way(), a.odds());
            int hue = a.odds() == 0 ? 0xFF7C7064 : a.odds() >= 60 ? Skin.fair() : a.odds() >= 35 ? 0xFFE3D6A8 : Skin.foul();
            out.append(Lettering.SMALL.of(Component.literal("[").append(way).append("] ")).copy().withColor(hue));
        }
        return out.append(Lettering.BODY.of(a.text().show()));
    }

    /** What an answer takes: a talent like {@code presence 5}, some standing, or money. */
    private static Component need(String need) {
        String[] p = need.split(" ");
        return p[0].equals("coin") ? Coins.of(Long.parseLong(p[1])) : Component.translatable("dynasty.talent." + p[0], p[1]);
    }

    private void choose(Topics.Answer a) {
        if (!answered && a.open()) {
            answered = true;
            clearWidgets();
            Known.wish(Wish.Kind.ANSWER, "", a.index());
        }
    }

    private void hurry() {
        if (Vow.isSilent()) {
            Vow.hurry();
        } else if (!isSaid()) {
            spoken = letters;
            offer();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int n = event.key() - InputConstants.KEY_1;
        if (event.key() == InputConstants.KEY_SPACE || event.key() == InputConstants.KEY_RETURN) {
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

    /** @return how far down the screen the middle of the free space above the words is, 0 to 1 */
    static float clearing(Minecraft client) {
        return client.gui.screen() instanceof TalkScreen t && t.height > 0 ? Vow.isSilent() ? 0.42F : (BAR + t.top) / 2F / t.height : 0.5F;
    }

    /** @return how much of the screen each of the two black bars takes, 0 to 1 */
    static float bar(Minecraft client) {
        return client.gui.screen() instanceof TalkScreen t && t.height > 0 ? BAR / (float) t.height : 0;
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
        return client.gui.screen() instanceof TalkScreen t && t.say.who() == who.getId() && !t.isSaid() && !Vow.isSilent() && Math.floorMod((int) (now / 2.2F) * 7919, 13) > 5;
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
        int bar = Math.round(BAR * bars * (2 - bars) + KNEELING * Vow.knee(minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar, width, height, 0xFF000000);
        g.fillGradient(0, height / 2, width, height - bar, 0x00000000, 0xA0000000);
        if (!isSaid() && !Vow.isSilent()) {
            float before = spoken;
            spoken += Pref.SPEECH.get() == 3 ? letters : SPEED[Pref.SPEECH.get()] * ticks;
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
        if (Vow.isSilent()) {
            return;
        }
        Skin.board(g, left, top, wide, tall);
        Component name = name();
        Skin.text(g, name, left + 14, top + 9, Skin.GOLD);
        if (isTitled()) {
            Skin.text(g, role(), extra > 0 ? left + 14 : left + 14 + Skin.width(name) + 7, top + 9 + extra, Skin.DIM);
        }
        Skin.rule(g, left + 10, top + 25 + extra, wide - 20, 0xFF8A6A34);
        int y = top + 32 + extra;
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
