package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.campaign.NewCampaignScreen;
import dev.dynasty.mod.client.ui.Backdrop;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import java.util.Comparator;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.jspecify.annotations.Nullable;

/** DYNASTY's main menu, replacing the vanilla title screen. */
public final class DynastyTitleScreen extends Screen {
    private static final String VERSION = "DYNASTY " + FabricLoader.getInstance().getModContainer(DynastyMod.MOD_ID).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
    private static final int BUTTON_W = 160;
    private static final int STEP = 23;

    private @Nullable LevelSummary latest;
    private boolean searched;

    /** Creates the screen. */
    public DynastyTitleScreen() {
        super(Component.translatable("dynasty.menu.title"));
    }

    /** Whoever comes back from another screen may have deleted a campaign there, so it is looked up again. */
    @Override
    public void added() {
        super.added();
        searched = false;
    }

    @Override
    protected void init() {
        int y = Math.max(height / 2 - 14, 100);
        OakButton resume = button(y, "continue", this::resume);
        resume.active = latest != null;
        button(y + STEP, "new_campaign", () -> minecraft.gui.setScreen(new NewCampaignScreen(this)));
        button(y + 2 * STEP, "load_campaign", () -> minecraft.gui.setScreen(new LoadScreen(this)));
        button(y + 3 * STEP, "settings", () -> minecraft.gui.setScreen(new SettingsScreen(this)));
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
                LevelSummary before = latest;
                latest = found.stream().filter(s -> !s.isDisabled() && s.primaryActionActive())
                        .max(Comparator.comparingLong(LevelSummary::getLastPlayed)).orElse(null);
                if (latest != before) {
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
        Backdrop.draw(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int wide = Math.min(320, width - 40);
        int top = Math.max(4, height / 2 - 14 - wide / 4 - 24);
        Backdrop.logo(g, width / 2, top, wide);
        Skin.centred(g, Lettering.CAPTION.key("dynasty.menu.subtitle"), width / 2, top + wide / 4 + 1, Skin.PARCHMENT, true);
        super.extractRenderState(g);
        Skin.text(g, Lettering.SMALL.plain(VERSION), 6, height - 12, 0xFFB49A74);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
