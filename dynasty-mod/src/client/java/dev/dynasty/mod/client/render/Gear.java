package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.mod.client.fx.ShaderPacks;
import dev.dynasty.mod.client.mixin.ItemLayerAccessor;
import dev.dynasty.mod.client.mixin.ItemStackRenderStateAccessor;
import dev.dynasty.mod.client.prefs.Pace;
import java.io.InputStream;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * A weapon or shield in the hand of one of many. Item models are made of dozens of boxes stuck into each other, more than the
 * soldier who holds them. Here the sides that lie inside other boxes are gone for good, those turned away are left out as they are
 * drawn, and from a distance a few pictures of the whole thing do, on the {@link Sheet} of the people who are just as far away.
 */
final class Gear {
    /** Squared blocks beyond which pictures of the sides do. */
    private static final double FAR = 18 * 18;
    /** The same for a shadow, which shows no more than an outline. */
    private static final double FAR_SHADOW = 6 * 6;
    /** Texels for one unit of an item model, which is two blocks in a hand. */
    private static final float FINE = 64;
    /** How many points along each edge of a side are looked at to find out whether any of it shows. */
    private static final int LOOKS = 6;
    /** By what they are made of. The game makes all of it anew when it reads its resources again, so old ones are forgotten now and then. */
    private static final Map<ItemQuads, Gear> ALL = new IdentityHashMap<>();
    private static final int KEPT = 200;
    private static final Matrix4f[] STILL = new Matrix4f[Skeleton.BONES];

    static {
        Arrays.setAll(STILL, i -> new Matrix4f());
    }

    private final @Nullable PersonMesh whole;
    private final @Nullable RenderType type;
    private final @Nullable Identifier picture;
    private @Nullable Afar sides;
    private float fine = FINE;

    private Gear(List<BakedQuad> quads) {
        BakedQuad.MaterialInfo first = quads.getFirst().materialInfo();
        // Whatever is dyed, or made of more than one thing, is left to Minecraft.
        boolean plain = quads.stream().allMatch(q -> !q.materialInfo().isTinted() && q.materialInfo().sprite() == first.sprite() && !q.materialInfo().itemRenderType().hasBlending());
        if (!plain) {
            whole = null;
            type = null;
            picture = null;
            return;
        }
        type = first.itemRenderType();
        List<BakedQuad> shown = quads.stream().filter(q -> shows(q, quads)).toList();
        whole = mesh(shown, 1, null);
        picture = first.sprite().contents().name().withPath(p -> "textures/" + p + ".png");
        sides = Afar.gear(mesh(shown, fine, first.sprite()), Sheet.AFAR.tileHigh());
        while (sides.high() > Sheet.AFAR.tileHigh() && fine > 8) {
            fine *= 0.75F;
            sides = Afar.gear(mesh(shown, fine, first.sprite()), Sheet.AFAR.tileHigh());
        }
    }

    /**
     * Draws what somebody in the world holds.
     *
     * @param item the item, as Minecraft has prepared it
     * @param stack in the fist
     * @param out collector
     * @param distance squared distance to the eye
     * @param light packed light
     * @param outline colour of its outline; 0 for none
     */
    static void submit(ItemStackRenderState item, PoseStack stack, SubmitNodeCollector out, double distance, int light, int outline) {
        ItemStackRenderStateAccessor all = (ItemStackRenderStateAccessor) item;
        if (ALL.size() > KEPT) {
            ALL.clear();
        }
        for (int i = 0; i < all.dynasty$count(); i++) {
            ItemLayerAccessor layer = (ItemLayerAccessor) all.dynasty$layers()[i];
            Gear g = outline != 0 || layer.dynasty$quads().isEmpty() || layer.dynasty$foil() != ItemStackRenderState.FoilType.NONE ? null
                    : ALL.computeIfAbsent(layer.dynasty$quads(), q -> new Gear(q.all()));
            if (g == null || g.whole == null) {
                item.submit(stack, out, light, OverlayTexture.NO_OVERLAY, outline);
                return;
            }
        }
        for (int i = 0; i < all.dynasty$count(); i++) {
            ItemLayerAccessor layer = (ItemLayerAccessor) all.dynasty$layers()[i];
            stack.pushPose();
            layer.dynasty$transform(stack.last());
            ALL.get(layer.dynasty$quads()).submit(stack, out, distance, light);
            stack.popPose();
        }
    }

    private void submit(PoseStack stack, SubmitNodeCollector out, double distance, int light) {
        boolean shadow = ShaderPacks.inShadows();
        PersonMesh.View view = PersonMesh.View.now(distance > 0);
        if (distance > (shadow ? FAR_SHADOW : FAR) * Pace.sight()) {
            PersonMesh.Place place = Sheet.AFAR.place(this, Afar.WIDE, sides.high(), resources -> {
                try (InputStream in = resources.open(picture); NativeImage big = NativeImage.read(in)) {
                    return sides.paint(big);
                }
            });
            if (place != null) {
                float size = 1 / fine;
                out.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(Sheet.AFAR.id()), (pose, buffer) ->
                        sides.mesh().draw(STILL, new Matrix4f(pose.pose()).scale(size), PersonMesh.BODY, false, false, place, view, buffer, light, OverlayTexture.NO_OVERLAY));
                return;
            }
        }
        out.submitCustomGeometry(stack, type, (pose, buffer) ->
                whole.draw(STILL, pose.pose(), PersonMesh.BODY, false, false, PersonMesh.Place.ALL, view, buffer, light, OverlayTexture.NO_OVERLAY));
    }

    // ---- making it

    /**
     * @param quads sides
     * @param scale by how much it grows
     * @param sprite the picture whose corners count as 0 and 1; null for those of the atlas
     * @return a mesh of them
     */
    private static PersonMesh mesh(List<BakedQuad> quads, float scale, @Nullable TextureAtlasSprite sprite) {
        int n = quads.size();
        float[] at = new float[n * 12];
        byte[] bones = new byte[n * 12];
        Arrays.fill(bones, (byte) Bone.TORSO.ordinal());
        float[] weights = new float[n * 12];
        short[] face = new short[n * 4];
        float[] uv = new float[n * 8];
        for (int i = 0; i < n; i++) {
            BakedQuad q = quads.get(i);
            for (int k = 0; k < 4; k++) {
                // A mesh counts its corners the other way round.
                Vector3fc p = q.position(3 - k);
                int c = i * 12 + k * 3;
                at[c] = p.x() * scale;
                at[c + 1] = p.y() * scale;
                at[c + 2] = p.z() * scale;
                weights[c] = 1;
                face[i * 4 + k] = (short) (i * 4 + k);
                float u = UVPair.unpackU(q.packedUV(3 - k));
                float v = UVPair.unpackV(q.packedUV(3 - k));
                uv[i * 8 + k * 2] = sprite == null ? u : (u - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
                uv[i * 8 + k * 2 + 1] = sprite == null ? v : (v - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
            }
        }
        return new PersonMesh(0, at, bones, weights, face, uv);
    }

    /** Whether any of a side can be seen, or all of it lies inside other boxes. */
    private static boolean shows(BakedQuad q, List<BakedQuad> all) {
        Vector3f a = new Vector3f(q.position0());
        Vector3f right = new Vector3f(q.position1()).sub(a);
        Vector3f up = new Vector3f(q.position3()).sub(a);
        Vector3f out = right.cross(up, new Vector3f());
        if (out.lengthSquared() < 1e-14F) {
            return false;
        }
        out.normalize(5e-4F);
        for (int i = 0; i < LOOKS; i++) {
            for (int k = 0; k < LOOKS; k++) {
                float s = 0.004F + 0.992F * i / (LOOKS - 1);
                float t = 0.004F + 0.992F * k / (LOOKS - 1);
                Vector3f p = new Vector3f(a).fma(s, right).fma(t, up).add(out);
                if (!inside(p, all)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whoever leaves more boxes than they enter on their way out was in one. */
    private static boolean inside(Vector3f p, List<BakedQuad> all) {
        // Any way out does, as long as it runs along no edge.
        Vector3f way = new Vector3f(0.3517F, 0.7411F, 0.5719F);
        int left = 0;
        for (BakedQuad q : all) {
            Vector3f right = new Vector3f(q.position1()).sub(q.position0());
            Vector3f up = new Vector3f(q.position3()).sub(q.position0());
            Vector3f out = right.cross(up, new Vector3f());
            float along = out.dot(way);
            if (Math.abs(along) < 1e-12F) {
                continue;
            }
            Vector3f from = new Vector3f(q.position0()).sub(p);
            float t = from.dot(out) / along;
            if (t <= 0) {
                continue;
            }
            Vector3f hit = new Vector3f(way).mul(t).sub(from);
            float s = hit.dot(right) / right.lengthSquared();
            float r = hit.dot(up) / up.lengthSquared();
            if (s >= 0 && s < 1 && r >= 0 && r < 1) {
                left += along > 0 ? 1 : -1;
            }
        }
        return left > 0;
    }
}
