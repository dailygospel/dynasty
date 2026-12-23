package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.dynasty.mod.DynastyMod;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The body and the picture that belong to the name of a look. Those who are somebody, like {@code odo_0}, were drawn as they are;
 * everybody else, like {@code commoner_4711}, is sewn together from the {@link Wardrobe} when they first come into view, into one
 * mesh with one picture, so that a crowd costs no more to draw than if each had been drawn by hand.
 */
final class Dress {
    /** More than ever stand in view at once. */
    private static final int KEPT = 400;
    private static final Map<String, Dress> ALL = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Dress> eldest) {
            if (size() <= KEPT) {
                return false;
            }
            eldest.getValue().discard();
            return true;
        }
    };

    private final String who;
    private final Optional<Wardrobe.Outfit> outfit;
    private final Sewn near;
    private final Sewn far;

    private Dress(String who) {
        this.who = who;
        int cut = who.lastIndexOf('_');
        outfit = Wardrobe.get().dress(who.substring(0, cut), Integer.parseInt(who.substring(cut + 1)));
        near = new Sewn(false);
        far = new Sewn(true);
    }

    /**
     * Only for the render thread.
     *
     * @param who name of a look: a role and a number
     * @return how they are dressed
     */
    static Dress of(String who) {
        return ALL.computeIfAbsent(who, Dress::new);
    }

    /**
     * @param distant whether they are far away
     * @return the body; empty if nobody has drawn it
     */
    Optional<PersonMesh> mesh(boolean distant) {
        if (outfit.isEmpty()) {
            return PersonMesh.of(who).map(p -> distant ? p.far() : p.near());
        }
        return Optional.of((distant ? far : near).mesh());
    }

    /**
     * @param distant whether they are far away
     * @return where its picture is
     */
    Identifier picture(boolean distant) {
        return outfit.isEmpty() ? DynastyMod.id("textures/entity/" + who + (distant ? "_far.png" : ".png")) : (distant ? far : near).id;
    }

    /**
     * @param distant whether they are far away
     * @return where the picture of all that shines about it is
     */
    Identifier glow(boolean distant) {
        return DynastyMod.id("textures/entity/" + who + (distant ? "_far_glow.png" : "_glow.png"));
    }

    private void discard() {
        if (outfit.isPresent()) {
            Minecraft.getInstance().getTextureManager().release(near.id);
            Minecraft.getInstance().getTextureManager().release(far.id);
        }
    }

    /** One of the two sizes. */
    private final class Sewn extends TextureProvider2d {
        private final boolean distant;
        private final Identifier id;
        private PersonMesh mesh;

        Sewn(boolean distant) {
            this.distant = distant;
            id = DynastyMod.id("dressed/" + who + (distant ? "_far" : ""));
        }

        PersonMesh mesh() {
            if (mesh == null) {
                List<PersonMesh> all = new ArrayList<>();
                List<Wardrobe.Worn> worn = outfit.orElseThrow().pieces();
                for (Wardrobe.Worn w : worn) {
                    PersonMesh.Pair pair = PersonMesh.of("wardrobe/" + w.name()).orElseThrow(() -> new IllegalStateException("Nobody has made " + w.name()));
                    all.add(distant ? pair.far() : pair.near());
                }
                mesh = PersonMesh.join(all, outfit.orElseThrow().crushed() ? PersonMesh.CROWN : 0);
                Minecraft.getInstance().getTextureManager().registerProvider(id, this);
            }
            return mesh;
        }

        @Override
        public TextureContents prepareState(ResourceManager resources, Identifier at) throws IOException {
            List<NativeImage> pictures = new ArrayList<>();
            try {
                int high = 0;
                for (Wardrobe.Worn w : outfit.orElseThrow().pieces()) {
                    try (InputStream in = resources.open(DynastyMod.id("textures/entity/wardrobe/" + w.name() + (distant ? "_far.png" : ".png")))) {
                        pictures.add(NativeImage.read(in));
                    }
                    high += pictures.getLast().getHeight();
                }
                NativeImage out = new NativeImage(pictures.getFirst().getWidth() / 2, high, false);
                int top = 0;
                for (int i = 0; i < pictures.size(); i++) {
                    Dyes.paint(pictures.get(i), outfit.orElseThrow().pieces().get(i).dyes(), out, top);
                    top += pictures.get(i).getHeight();
                }
                return new TextureContents(out, null);
            } finally {
                pictures.forEach(NativeImage::close);
            }
        }
    }
}
