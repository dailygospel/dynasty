package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.campaign.NewCampaignScreen;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import java.util.Comparator;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.jspecify.annotations.Nullable;

/** DYNASTY's main menu, replacing the vanilla title screen. The final backdrop and logo arrive with the M4 art pass. */
public final class DynastyTitleScreen extends Screen {
    private static final int BUTTON_W = 200;
    private static final int STEP = 24;

    private @Nullable LevelSummary latest;
    private boolean searched;

    /** Creates the screen. */
    public DynastyTitleScreen() {
        super(Component.translatable("dynasty.menu.title"));
    }

    @Override
    protected void init() {
        int y = height / 2 - 10;
        OakButton resume = button(y, "continue", this::resume);
        resume.active = latest != null;
        button(y + STEP, "new_campaign", () -> minecraft.gui.setScreen(new NewCampaignScreen(this)));
        button(y + 2 * STEP, "load_campaign", () -> minecraft.gui.setScreen(new SelectWorldScreen(this)));
        button(y + 3 * STEP, "settings", () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
        button(y + 4 * STEP, "quit", minecraft::stop);
        if (latest != null) {
            resume.setTooltip(Tooltip.create(Component.literal(latest.getLevelName())));
        }
        if (!searched) {
            searched = true;
            findLatest();
        }
    }

    private OakButton button(int y, String key, Runnable action) {
        return addRenderableWidget(new OakButton((width - BUTTON_W) / 2, y, BUTTON_W, Component.translatable("dynasty.menu." + key), action));
    }

    /** Looks up the campaign played last without holding up the menu. */
    private void findLatest() {
        LevelStorageSource saves = minecraft.getLevelSource();
        try {
            saves.loadLevelSummaries(saves.findLevelCandidates()).thenAcceptAsync(found -> {
                latest = found.stream().filter(s -> !s.isDisabled() && s.primaryActionActive())
                        .max(Comparator.comparingLong(LevelSummary::getLastPlayed)).orElse(null);
                if (latest != null) {
                    rebuildWidgets();
                }
            }, minecraft);
        } catch (LevelStorageException e) {
            DynastyMod.LOG.warn("Could not list saved campaigns", e);
        }
    }

    private void resume() {
        if (latest != null) {
            minecraft.createWorldOpenFlows().openWorld(latest.getLevelId(), () -> minecraft.gui.setScreen(new DynastyTitleScreen()));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Skin.backdrop(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int cy = height / 2 - 70;
        g.fill(width / 2 - 110, cy - 6, width / 2 + 110, cy - 5, Skin.GOLD);
        g.centeredText(font, title, width / 2, cy + 6, Skin.GOLD);
        g.centeredText(font, Component.translatable("dynasty.menu.subtitle"), width / 2, cy + 22, Skin.PARCHMENT);
        g.fill(width / 2 - 110, cy + 38, width / 2 + 110, cy + 39, Skin.GOLD);
        g.text(font, Component.translatable("dynasty.menu.prealpha"), 4, height - 12, 0xFF8C7A5B);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
