package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.dynasty.mod.DynastyMod;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * One large picture with the pictures of many people on it, a tile for each. Whatever shares a picture is drawn in one go, and a
 * hundred soldiers are then no more work for the graphics driver than one. Whoever has not been seen for a while makes room for others.
 */
final class Sheet extends TextureProvider2d {
    /** People face to face. */
    static final Sheet NEAR = new Sheet("near", 4096, 2304, 256, 288);
    /** People across a square. */
    static final Sheet FAR = new Sheet("far", 2048, 1920, 128, 160);
    /** People across a battlefield, and what they hold. */
    static final Sheet AFAR = new Sheet("afar", 2048, 2048, 64, 128);
    /** Milliseconds out of sight after which somebody loses their tile when others need it. */
    private static final long GONE = 3000;

    /** Paints a tile. */
    interface Painter {
        /** @return the picture; whoever asked closes it */
        NativeImage paint(ResourceManager resources) throws IOException;
    }

    private static final class Tile {
        private final int number;
        private int painted = -1;
        private long seen;

        Tile(int number) {
            this.number = number;
        }
    }

    private final Identifier id;
    private final int wide;
    private final int high;
    private final int tileWide;
    private final int tileHigh;
    private final Map<Object, Tile> tiles = new LinkedHashMap<>(64, 0.75F, true);
    private final ArrayDeque<Integer> free = new ArrayDeque<>();
    private @Nullable TextureResources texture;
    /** Counts how often the sheet was made anew, empty, because the game read its resources again. */
    private int edition;
    private boolean known;

    private Sheet(String name, int wide, int high, int tileWide, int tileHigh) {
        id = DynastyMod.id("dressed/sheet_" + name);
        this.wide = wide;
        this.high = high;
        this.tileWide = tileWide;
        this.tileHigh = tileHigh;
        for (int i = 0; i < wide / tileWide * (high / tileHigh); i++) {
            free.add(i);
        }
    }

    /** @return name of the large picture */
    Identifier id() {
        return id;
    }

    /** @return rows of a tile */
    int tileHigh() {
        return tileHigh;
    }

    /**
     * Finds the picture of somebody, and paints it if it is not there yet. Only for the render thread.
     *
     * @param owner whose picture
     * @param w its width
     * @param h its height
     * @param painter paints it
     * @return where it is; null if it is too large or no tile is free
     */
    PersonMesh.@Nullable Place place(Object owner, int w, int h, Painter painter) {
        if (w > tileWide || h > tileHigh) {
            return null;
        }
        if (!known) {
            known = true;
            Minecraft.getInstance().getTextureManager().registerProvider(id, this);
        }
        // Reads the sheet if it has to be made first.
        Minecraft.getInstance().getTextureManager().getTexture(id);
        Tile t = tiles.get(owner);
        long now = Util.getMillis();
        if (t == null) {
            Integer number = free.isEmpty() ? steal(now) : free.poll();
            if (number == null) {
                return null;
            }
            t = new Tile(number);
            tiles.put(owner, t);
        }
        t.seen = now;
        int x = t.number % (wide / tileWide) * tileWide;
        int y = t.number / (wide / tileWide) * tileHigh;
        if (t.painted != edition) {
            t.painted = edition;
            try (NativeImage picture = painter.paint(Minecraft.getInstance().getResourceManager())) {
                RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture.textureView().texture(), picture.getPixelBytes(), 0, 0, x, y, picture.getWidth(), picture.getHeight());
            } catch (IOException e) {
                DynastyMod.LOG.error("Nobody could paint {}", owner, e);
            }
        }
        return new PersonMesh.Place(x / (float) wide, y / (float) high, w / (float) wide, h / (float) high);
    }

    /** @param owner somebody whose picture is no longer needed */
    void forget(Object owner) {
        Tile t = tiles.remove(owner);
        if (t != null) {
            free.add(t.number);
        }
    }

    private @Nullable Integer steal(long now) {
        Iterator<Tile> eldest = tiles.values().iterator();
        Tile t = eldest.next();
        if (now - t.seen < GONE) {
            return null;
        }
        eldest.remove();
        return t.number;
    }

    @Override
    public TextureContents prepareState(ResourceManager resources, Identifier at) {
        return new TextureContents(new NativeImage(wide, high, true), null);
    }

    @Override
    public TextureResources createTexture(TextureContents contents, Identifier at) {
        edition++;
        texture = super.createTexture(contents, at);
        return texture;
    }
}
