package dev.dynasty.mod.client.campaign;

import com.mojang.blaze3d.platform.NativeImage;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.strategy.worldgen.ContinentMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** The ley beneath a continent, as light to be laid over its painting. */
final class LeyLayer implements AutoCloseable {
    static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, "dynamic/ley");
    private static final int SIZE = RealmMap.SIZE;
    /** Ley that is drawn at all, and from which on it is drawn at its brightest. */
    private static final double FAINT = 0.1;
    private static final double FULL = 0.8;

    private final Minecraft client;
    private final TextureResources texture;

    LeyLayer(Minecraft client, ContinentMap map) {
        this.client = client;
        double blocks = map.settings().size() / (double) SIZE;
        try (NativeImage image = new NativeImage(SIZE, SIZE, false)) {
            for (int z = 0; z < SIZE; z++) {
                for (int x = 0; x < SIZE; x++) {
                    double ley = map.leyAt((int) ((x + 0.5 - SIZE / 2.0) * blocks), (int) ((z + 0.5 - SIZE / 2.0) * blocks));
                    image.setPixel(x, z, light(Math.clamp((ley - FAINT) / (FULL - FAINT), 0, 1)));
                }
            }
            texture = TextureResources.from2dImage(() -> "DYNASTY ley lines", image);
        }
        client.getTextureManager().registerProvider(TEXTURE, new ExternalTextureProvider(texture));
    }

    /** Deep blue at the edge of a line, nearly white in the middle of it. */
    private static int light(double much) {
        int r = (int) (20 + 200 * much * much);
        int g = (int) (90 + 155 * much);
        int b = (int) (190 + 65 * much);
        return (int) (225 * Math.sqrt(much)) << 24 | r << 16 | g << 8 | b;
    }

    @Override
    public void close() {
        client.getTextureManager().release(TEXTURE);
        texture.close();
    }
}
