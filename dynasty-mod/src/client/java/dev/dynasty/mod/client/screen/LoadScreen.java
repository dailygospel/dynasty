package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import java.io.IOException;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.jspecify.annotations.Nullable;

/** Campaigns to go on with. */
public final class LoadScreen extends Screen {
    private static final int ROW = 30;

    private final Screen parent;
    private @Nullable List<LevelSummary> found;
    private String chosen = "";
    private int first;
    private boolean sure;
    private int left;
    private int top;
    private int wide;
    private int tall;

    /** @param parent screen to go back to */
    public LoadScreen(Screen parent) {
        super(Component.translatable("dynasty.menu.load_campaign"));
        this.parent = parent;
    }

    private int rows() {
        return Math.max(1, (tall - 74) / ROW);
    }

    @Override
    protected void init() {
        wide = Math.min(360, width - 20);
        tall = Math.min(240, height - 16);
        left = (width - wide) / 2;
        top = (height - tall) / 2;
        if (found == null) {
            look();
        } else {
            // After one is deleted or the window has grown, fewer may be left below than fit.
            first = Math.clamp(first, 0, Math.max(0, found.size() - rows()));
            for (int i = first; i < Math.min(found.size(), first + rows()); i++) {
                LevelSummary s = found.get(i);
                addRenderableWidget(new Area(left + 14, top + 36 + (i - first) * ROW, wide - 28, ROW - 3, Component.literal(s.getLevelName()), (g, a, lit) -> line(g, a, s, lit), () -> {
                    if (chosen.equals(s.getLevelId())) {
                        load();
                    }
                    chosen = s.getLevelId();
                    sure = false;
                    rebuildWidgets();
                }));
            }
        }
        int w = (wide - 36) / 3;
        int y = top + tall - 32;
        addRenderableWidget(new OakButton(left + 14, y, w, Component.translatable("gui.back"), this::onClose));
        addRenderableWidget(new OakButton(left + 18 + w, y, w, Component.translatable(sure ? "dynasty.load.sure" : "dynasty.load.delete"), this::delete)).active = !chosen.isEmpty();
        addRenderableWidget(new OakButton(left + 22 + 2 * w, y, w, Component.translatable("dynasty.load.load"), this::load)).active = !chosen.isEmpty();
    }

    private void look() {
        LevelStorageSource saves = minecraft.getLevelSource();
        try {
            saves.loadLevelSummaries(saves.findLevelCandidates()).thenAcceptAsync(all -> {
                found = all.stream().filter(s -> !s.isDisabled()).sorted((a, b) -> Long.compare(b.getLastPlayed(), a.getLastPlayed())).toList();
                chosen = found.isEmpty() ? "" : found.getFirst().getLevelId();
                rebuildWidgets();
            }, minecraft);
        } catch (LevelStorageException e) {
            DynastyMod.LOG.warn("Could not list saved campaigns", e);
            found = List.of();
        }
    }

    private void load() {
        minecraft.createWorldOpenFlows().openWorld(chosen, () -> minecraft.gui.setScreen(this));
    }

    /** Asks once more, on the button itself, because this cannot be undone. */
    private void delete() {
        if (!sure) {
            sure = true;
            rebuildWidgets();
            return;
        }
        sure = false;
        try (LevelStorageSource.LevelStorageAccess save = minecraft.getLevelSource().createAccess(chosen)) {
            save.deleteLevel();
        } catch (IOException e) {
            DynastyMod.LOG.error("Could not delete campaign {}", chosen, e);
        }
        found = null;
        chosen = "";
        rebuildWidgets();
    }

    private void line(GuiGraphicsExtractor g, Area a, LevelSummary s, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), s.getLevelId().equals(chosen), lit);
        Skin.emblem(g, "castle", a.getX() + 4, a.getY() + 4, 19);
        Skin.ink(g, Lettering.BOLD.plain(s.getLevelName()), a.getX() + 29, a.getY() + 4, Skin.INK);
        Skin.ink(g, Lettering.SMALL.plain(DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(new Date(s.getLastPlayed()))), a.getX() + 29, a.getY() + 15, Skin.FADED);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (found != null && found.size() > rows()) {
            first = Math.clamp(first - (int) Math.signum(dy), 0, found.size() - rows());
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Skin.backdrop(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        Skin.parchment(g, left, top, wide, tall);
        Skin.centred(g, Lettering.TITLE.of(title), left + wide / 2, top + 10, Skin.WAX, false);
        Skin.rule(g, left + 30, top + 27, wide - 60, 0xFFA8752A);
        if (found != null && found.isEmpty()) {
            Skin.centred(g, Lettering.ITALIC.key("dynasty.load.none"), left + wide / 2, top + 60, Skin.FADED, false);
        }
        super.extractRenderState(g);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
