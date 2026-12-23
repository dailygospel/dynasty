package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import dev.dynasty.mod.DynastyMod;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
    /** How closely somebody is looked at. */
    enum Sight {
        /** Face to face. */
        NEAR,
        /** Across a square. */
        FAR,
        /** Across a battlefield, see {@link Afar}. */
        AFAR
    }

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
    private final Sewn afar;

    private Dress(String name) {
        String[] parts = name.split("/");
        String who = parts[0];
        this.who = name;
        int cut = who.lastIndexOf('_');
        outfit = Wardrobe.get().dress(who.substring(0, cut), Integer.parseInt(who.substring(cut + 1)), parts.length > 1 ? parts[1] : "", parts.length > 2);
        near = new Sewn(Sight.NEAR);
        far = new Sewn(Sight.FAR);
        afar = new Sewn(Sight.AFAR);
    }

    /**
     * @param role a role
     * @param look a number
     * @param arms whose colours they wear; empty for what they usually wear
     * @param signed whether they have bound that colour around themselves too
     * @return name of the look
     */
    static String name(String role, int look, String arms, boolean signed) {
        return role + "_" + look + (arms.isEmpty() ? "" : "/" + arms + (signed ? "/signed" : ""));
    }

    /**
     * Only for the render thread.
     *
     * @param who name of a look, see {@link #name}
     * @return how they are dressed
     */
    static Dress of(String who) {
        return ALL.computeIfAbsent(who, Dress::new);
    }

    /**
     * @param sight how closely they are looked at
     * @return the body; empty if nobody has drawn it
     */
    Optional<PersonMesh> mesh(Sight sight) {
        if (outfit.isEmpty()) {
            return PersonMesh.of(plain()).map(p -> sight == Sight.NEAR ? p.near() : p.far());
        }
        return Optional.of(sewn(sight).mesh());
    }

    /**
     * @param sight how closely they are looked at
     * @return where its picture is
     */
    Identifier picture(Sight sight) {
        return outfit.isEmpty() ? DynastyMod.id("textures/entity/" + plain() + (sight == Sight.NEAR ? ".png" : "_far.png")) : sewn(sight).picture();
    }

    /**
     * To be asked before {@link #picture}, because it decides whether they share one with others.
     *
     * @param sight how closely they are looked at
     * @return where on that picture they are
     */
    PersonMesh.Place place(Sight sight) {
        return outfit.isEmpty() ? PersonMesh.Place.ALL : sewn(sight).place();
    }

    /**
     * @param sight how closely they are looked at
     * @return where the picture of all that shines about it is
     */
    Identifier glow(Sight sight) {
        return DynastyMod.id("textures/entity/" + plain() + (sight == Sight.NEAR ? "_glow.png" : "_far_glow.png"));
    }

    /** Those who were drawn as they are look the same under all colours. */
    private String plain() {
        int cut = who.indexOf('/');
        return cut < 0 ? who : who.substring(0, cut);
    }

    private Sewn sewn(Sight sight) {
        return switch (sight) {
            case NEAR -> near;
            case FAR -> far;
            case AFAR -> afar;
        };
    }

    private void discard() {
        if (outfit.isPresent()) {
            near.discard();
            far.discard();
            afar.discard();
        }
    }

    /** One of the three sizes. */
    private final class Sewn extends TextureProvider2d {
        private final Sight sight;
        private final Sheet sheet;
        /** Name of a picture of its own, for whoever finds no room on the sheet. */
        private final Identifier id;
        private boolean alone;
        private boolean known;
        private PersonMesh mesh;
        private Afar blocks;

        Sewn(Sight sight) {
            this.sight = sight;
            sheet = switch (sight) {
                case NEAR -> Sheet.NEAR;
                case FAR -> Sheet.FAR;
                case AFAR -> Sheet.AFAR;
            };
            id = DynastyMod.id("dressed/" + who + (sight == Sight.NEAR ? "" : "_" + sight.name().toLowerCase(Locale.ROOT)));
        }

        PersonMesh mesh() {
            if (mesh == null) {
                List<PersonMesh> all = new ArrayList<>();
                List<Wardrobe.Worn> worn = outfit.orElseThrow().pieces();
                for (Wardrobe.Worn w : worn) {
                    PersonMesh.Pair pair = PersonMesh.of("wardrobe/" + w.name()).orElseThrow(() -> new IllegalStateException("Nobody has made " + w.name()));
                    all.add(sight == Sight.NEAR ? pair.near() : pair.far());
                }
                mesh = PersonMesh.join(all, outfit.orElseThrow().crushed() ? PersonMesh.CROWN : 0);
                if (sight == Sight.AFAR) {
                    blocks = new Afar(mesh);
                    mesh = blocks.mesh();
                }
            }
            return mesh;
        }

        PersonMesh.Place place() {
            // Every piece is as wide as all others, and a tile was made to hold that.
            PersonMesh.Place on = sheet.place(this, sight == Sight.NEAR ? 256 : sight == Sight.FAR ? 128 : Afar.WIDE, blocks != null ? blocks.high() : mesh().high, this::paint);
            alone = on == null;
            if (alone && !known) {
                known = true;
                Minecraft.getInstance().getTextureManager().registerProvider(id, this);
            }
            return alone ? PersonMesh.Place.ALL : on;
        }

        Identifier picture() {
            return alone ? id : sheet.id();
        }

        void discard() {
            sheet.forget(this);
            if (known) {
                Minecraft.getInstance().getTextureManager().release(id);
            }
        }

        @Override
        public TextureContents prepareState(ResourceManager resources, Identifier at) throws IOException {
            return new TextureContents(paint(resources), null);
        }

        private NativeImage paint(ResourceManager resources) throws IOException {
            List<NativeImage> pictures = new ArrayList<>();
            try {
                int high = 0;
                for (Wardrobe.Worn w : outfit.orElseThrow().pieces()) {
                    try (InputStream in = resources.open(DynastyMod.id("textures/entity/wardrobe/" + w.picture() + (sight == Sight.NEAR ? ".png" : "_far.png")))) {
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
                if (blocks != null) {
                    try (NativeImage whole = out) {
                        out = blocks.paint(whole);
                    }
                }
                return out;
            } finally {
                pictures.forEach(NativeImage::close);
            }
        }
    }
}
