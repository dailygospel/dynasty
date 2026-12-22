package dev.dynasty.mod.client.campaign;

import com.mojang.blaze3d.platform.NativeImage;
import dev.dynasty.content.GameContent;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.strategy.worldgen.CampaignSettings;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** Draws the map of the campaign being set up, off the render thread and only once the player stops changing things. */
final class MapPreview implements AutoCloseable {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, "dynamic/campaign_preview");
    private static final long SETTLE_MILLIS = 350;

    private final Minecraft client;
    private final ExecutorService painter = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DYNASTY map preview");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private @Nullable CampaignSettings wanted;
    private long wantedAt;
    private volatile @Nullable CampaignSettings started;
    private @Nullable RealmMap shown;
    private @Nullable TextureResources texture;
    private boolean failed;
    private boolean closed;

    MapPreview(Minecraft client) {
        this.client = client;
    }

    /** Asks for a map of these settings, replacing any earlier wish. */
    void want(CampaignSettings settings) {
        if (!settings.equals(wanted)) {
            wanted = settings;
            wantedAt = Util.getMillis();
            failed = false;
        }
    }

    /** Starts painting once the settings have been left alone for a moment. */
    void tick() {
        CampaignSettings next = wanted;
        if (next == null || next.equals(started) || Util.getMillis() - wantedAt < SETTLE_MILLIS) {
            return;
        }
        started = next;
        painter.execute(() -> {
            if (!next.equals(started)) {
                return;
            }
            try {
                RealmMap map = RealmMap.paint(next, GameContent.loadBundled());
                client.execute(() -> show(map));
            } catch (RuntimeException e) {
                DynastyMod.LOG.error("Could not draw a preview of {}", next, e);
                client.execute(() -> failed |= next.equals(wanted));
            }
        });
    }

    private void show(RealmMap map) {
        if (closed || !map.settings().equals(wanted)) {
            return;
        }
        release();
        try (NativeImage image = new NativeImage(RealmMap.SIZE, RealmMap.SIZE, false)) {
            for (int i = 0; i < map.pixels().length; i++) {
                image.setPixel(i % RealmMap.SIZE, i / RealmMap.SIZE, map.pixels()[i]);
            }
            texture = TextureResources.from2dImage(() -> "DYNASTY campaign preview", image);
        }
        client.getTextureManager().registerProvider(TEXTURE, new ExternalTextureProvider(texture));
        shown = map;
    }

    /** The last finished map, which may still be of earlier settings; null before the first. */
    @Nullable RealmMap shown() {
        return shown;
    }

    /** Whether the shown map matches the latest settings. */
    boolean current() {
        return shown != null && shown.settings().equals(wanted);
    }

    /** Whether the latest settings could not be drawn. */
    boolean failed() {
        return failed;
    }

    /** Texture of {@link #shown()}. */
    Identifier texture() {
        return TEXTURE;
    }

    private void release() {
        if (texture != null) {
            client.getTextureManager().release(TEXTURE);
            texture.close();
            texture = null;
        }
        shown = null;
    }

    @Override
    public void close() {
        closed = true;
        started = null;
        painter.shutdownNow();
        release();
    }
}
